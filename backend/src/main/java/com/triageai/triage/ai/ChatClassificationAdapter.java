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
import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentText;
import com.triageai.incident.IncidentType;
import com.triageai.triage.ClassificationPort;
import com.triageai.triage.KafkaImportCommand;
import com.triageai.triage.ModelFailureException;
import com.triageai.triage.ModelFailureException.Kind;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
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
 * Classifies with the chat model of the active provider.
 *
 * <p>The rules go in the system message and the incident, as data between marks, in the user
 * message. Every provider gets a schema with the allowed values, and the answer is checked again.
 * DeepSeek accepts no schema apart, so it goes at the end of the instructions.
 */
@Component
@Profile("!" + KafkaImportCommand.PROFILE)
class ChatClassificationAdapter implements ClassificationPort {

  /** A change in the text of the file needs a new version of it. */
  private static final String PROMPT_VERSION = "v1";

  /** The start of a description explains the problem. The rest is mostly logs. */
  private static final int MAX_DESCRIPTION = 2_000;

  private static final Pattern MARK =
      Pattern.compile("<\\s*/?\\s*incident\\s*/?\\s*>", Pattern.CASE_INSENSITIVE);

  private static final int REQUEST_TIMEOUT = 408;
  private static final int TOO_MANY_REQUESTS = 429;
  private static final int SERVER_ERROR = 500;

  private static final JsonMapper JSON =
      JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

  private final ChatModel chatModel;
  private final ObjectProvider<LocalModel> localModel;
  private final ChatProperties properties;
  private final SystemMessage instructions;
  private final ChatOptions options;

  ChatClassificationAdapter(
      ChatModel chatModel, ObjectProvider<LocalModel> localModel, ChatProperties properties) {
    this.chatModel = chatModel;
    this.localModel = localModel;
    this.properties = properties;
    this.instructions = new SystemMessage(instructionsFor(chatModel.getOptions()));
    this.options = withSchema(chatModel.getOptions());
  }

  @Override
  public String provider() {
    return properties.provider();
  }

  @Override
  public String model() {
    return properties.model();
  }

  @Override
  public String promptVersion() {
    return PROMPT_VERSION;
  }

  @Override
  public void prepareModel() {
    localModel.ifAvailable(LocalModel::prepare);
  }

  @Override
  public IncidentClassification classify(IncidentText incident) {
    var prompt = new Prompt(List.of(instructions, new UserMessage(asData(incident))), options);
    ChatResponse response;
    try {
      response = chatModel.call(prompt);
    } catch (RuntimeException e) {
      throw new ModelFailureException(kindOf(e));
    }
    return read(response);
  }

  private static String asData(IncidentText incident) {
    return "<incident>\nTitle: "
        + withoutMarks(incident.title())
        + "\n\nDescription:\n"
        + withoutMarks(start(incident.description()))
        + "\n</incident>";
  }

  private static String start(String description) {
    if (description.length() <= MAX_DESCRIPTION) {
      return description;
    }
    boolean splitsCharacter = Character.isHighSurrogate(description.charAt(MAX_DESCRIPTION - 1));
    return description.substring(0, splitsCharacter ? MAX_DESCRIPTION - 1 : MAX_DESCRIPTION);
  }

  /** Repeats, because removing one mark can leave another, as in {@code <inci<incident>dent>}. */
  private static String withoutMarks(String text) {
    String before;
    String after = text;
    do {
      before = after;
      after = MARK.matcher(before).replaceAll("");
    } while (!after.equals(before));
    return after;
  }

  private static IncidentClassification read(ChatResponse response) {
    if (response.getResult() == null || response.getResult().getOutput().getText() == null) {
      throw new ModelFailureException(Kind.INVALID_ANSWER);
    }
    try {
      JsonNode answer = JSON.readTree(response.getResult().getOutput().getText());
      return new IncidentClassification(
          value(answer, "type", IncidentType.class),
          value(answer, "component", IncidentComponent.class),
          value(answer, "priority", IncidentPriority.class));
    } catch (JacksonException e) {
      throw new ModelFailureException(Kind.INVALID_ANSWER);
    }
  }

  private static <E extends Enum<E>> E value(JsonNode answer, String field, Class<E> catalogue) {
    JsonNode value = answer.path(field);
    return Arrays.stream(catalogue.getEnumConstants())
        .filter(candidate -> value.isString() && candidate.name().equals(value.asString()))
        .findFirst()
        .orElseThrow(() -> new ModelFailureException(Kind.INVALID_ANSWER));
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

  /** The task is simple, so Claude reasons as little as it can. The others do not at all. */
  private static ChatOptions withSchema(ChatOptions defaults) {
    if (defaults instanceof AnthropicChatOptions anthropic) {
      return anthropic.mutate().effort(OutputConfig.Effort.LOW).outputSchema(schema()).build();
    }
    if (defaults instanceof DeepSeekChatOptions deepSeek) {
      return deepSeek
          .mutate()
          .responseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build())
          .build();
    }
    return ((StructuredOutputChatOptions) defaults).mutate().outputSchema(schema()).build();
  }

  private static String instructionsFor(ChatOptions options) {
    if (options instanceof DeepSeekChatOptions) {
      return readPrompt()
          + "\nAnswer only with a JSON object that follows this JSON schema:\n"
          + schema();
    }
    return readPrompt();
  }

  private static String schema() {
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("type", oneOf(IncidentType.values()));
    fields.put("component", oneOf(IncidentComponent.values()));
    fields.put("priority", oneOf(IncidentPriority.values()));
    return JSON.writeValueAsString(
        Map.of(
            "type",
            "object",
            "properties",
            fields,
            "required",
            fields.keySet(),
            "additionalProperties",
            false));
  }

  private static Map<String, Object> oneOf(Enum<?>[] catalogue) {
    return Map.of("type", "string", "enum", Arrays.stream(catalogue).map(Enum::name).toList());
  }

  private static String readPrompt() {
    try {
      return new ClassPathResource("prompts/classification-" + PROMPT_VERSION + ".txt")
          .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
