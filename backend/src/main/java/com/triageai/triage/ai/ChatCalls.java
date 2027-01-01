package com.triageai.triage.ai;

import com.anthropic.errors.AnthropicInvalidDataException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicRetryableException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.OutputConfig;
import com.openai.errors.OpenAIInvalidDataException;
import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIRetryableException;
import com.openai.errors.OpenAIServiceException;
import com.triageai.triage.ModelFailureException;
import com.triageai.triage.ModelFailureException.Kind;
import com.triageai.triage.Profiles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.ResponseFormat;
import org.springframework.ai.model.tool.StructuredOutputChatOptions;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks the chat model of the active provider for JSON, the same way with all of them.
 *
 * <p>Every provider gets a schema of the answer. DeepSeek accepts none apart, so it goes at the end
 * of the instructions. No provider can be trusted to follow it: the caller checks the values.
 */
@Component
@Profile(Profiles.CLASSIFIES)
class ChatCalls {

  private static final int REQUEST_TIMEOUT = 408;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int SERVER_ERROR = 500;

  private static final JsonMapper JSON =
      JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

  private final ChatModel chatModel;
  private final ObjectProvider<LocalModel> localModel;
  private final ChatProperties properties;

  ChatCalls(ChatModel chatModel, ObjectProvider<LocalModel> localModel, ChatProperties properties) {
    this.chatModel = chatModel;
    this.localModel = localModel;
    this.properties = properties;
  }

  String provider() {
    return properties.provider();
  }

  String model() {
    return properties.model();
  }

  /** Downloads the model if it is local and missing. */
  void prepareModel() {
    localModel.ifAvailable(LocalModel::prepare);
  }

  /**
   * Asks once, without repeating a failed call.
   *
   * @param instructions the rules, which never include text of an incident
   * @param data the text of the incidents, between marks
   * @throws ModelFailureException if there is no answer or it is not JSON
   */
  JsonNode ask(String instructions, Map<String, Object> schema, String data) {
    ChatOptions defaults = chatModel.getOptions();
    String schemaText = JSON.writeValueAsString(schema);
    var prompt =
        new Prompt(
            List.of(
                new SystemMessage(withRules(instructions, defaults, schemaText)),
                new UserMessage(data)),
            withSchema(defaults, schemaText));
    ChatResponse response;
    try {
      response = chatModel.call(prompt);
    } catch (RuntimeException e) {
      throw new ModelFailureException(kindOf(e));
    }
    return read(response);
  }

  /** Reads the instructions of a file in {@code prompts}. */
  static String readPrompt(String name) {
    try {
      return new ClassPathResource("prompts/" + name + ".txt")
          .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Removes the marks that a text could use to pretend that it ends. Repeats, because removing one
   * can leave another, as in {@code <inci<incident>dent>}.
   */
  static String withoutMarks(Pattern mark, String text) {
    String before;
    String after = text;
    do {
      before = after;
      after = mark.matcher(before).replaceAll("");
    } while (!after.equals(before));
    return after;
  }

  private static JsonNode read(ChatResponse response) {
    if (response.getResult() == null || response.getResult().getOutput().getText() == null) {
      throw new ModelFailureException(Kind.INVALID_ANSWER);
    }
    try {
      return JSON.readTree(response.getResult().getOutput().getText());
    } catch (JacksonException e) {
      throw new ModelFailureException(Kind.INVALID_ANSWER);
    }
  }

  /** The tasks are simple, so Claude reasons as little as it can. The others do not at all. */
  private static ChatOptions withSchema(ChatOptions defaults, String schema) {
    if (defaults instanceof AnthropicChatOptions anthropic) {
      return anthropic.mutate().effort(OutputConfig.Effort.LOW).outputSchema(schema).build();
    }
    if (defaults instanceof DeepSeekChatOptions deepSeek) {
      return deepSeek
          .mutate()
          .responseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build())
          .build();
    }
    return ((StructuredOutputChatOptions) defaults).mutate().outputSchema(schema).build();
  }

  private static String withRules(String instructions, ChatOptions options, String schema) {
    if (options instanceof DeepSeekChatOptions) {
      return instructions
          + "\nAnswer only with a JSON object that follows this JSON schema:\n"
          + schema;
    }
    return instructions;
  }

  private static Kind kindOf(RuntimeException failure) {
    return switch (failure) {
      case ResourceAccessException e -> Kind.UNAVAILABLE;
      case TransientAiException e -> Kind.UNAVAILABLE;
      // Without a client of the provider, Spring AI only gives the status in the message.
      case NonTransientAiException e when startsWith(e, TOO_MANY_REQUESTS) -> Kind.UNAVAILABLE;
      case AnthropicIoException e -> Kind.UNAVAILABLE;
      case AnthropicRetryableException e -> Kind.UNAVAILABLE;
      case AnthropicServiceException e -> kindOf(e.statusCode());
      case AnthropicInvalidDataException e -> Kind.INVALID_ANSWER;
      case OpenAIIoException e -> Kind.UNAVAILABLE;
      case OpenAIRetryableException e -> Kind.UNAVAILABLE;
      case OpenAIServiceException e -> kindOf(e.statusCode());
      case OpenAIInvalidDataException e -> Kind.INVALID_ANSWER;
      default -> Kind.REJECTED;
    };
  }

  private static boolean startsWith(RuntimeException failure, int status) {
    return failure.getMessage() != null && failure.getMessage().startsWith(status + " ");
  }

  private static Kind kindOf(int status) {
    boolean temporary =
        status == REQUEST_TIMEOUT || status == TOO_MANY_REQUESTS || status >= SERVER_ERROR;
    return temporary ? Kind.UNAVAILABLE : Kind.REJECTED;
  }
}
