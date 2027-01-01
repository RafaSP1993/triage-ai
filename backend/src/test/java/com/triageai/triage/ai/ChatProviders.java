package com.triageai.triage.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.support.FakeOllama;
import com.triageai.support.FakeServer;
import com.triageai.support.FakeServer.Answer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.anthropic.autoconfigure.AnthropicChatAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaApiAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaChatAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The real configuration of every provider, against a local server that imitates them. */
final class ChatProviders {

  private static final JsonMapper JSON = JsonMapper.shared();

  static final ApplicationContextRunner APPLICATION =
      new ApplicationContextRunner()
          .withInitializer(new ConfigDataApplicationContextInitializer())
          .withConfiguration(
              AutoConfigurations.of(
                  ToolCallingAutoConfiguration.class,
                  OllamaApiAutoConfiguration.class,
                  OllamaChatAutoConfiguration.class,
                  AnthropicChatAutoConfiguration.class,
                  OpenAiChatAutoConfiguration.class))
          .withUserConfiguration(Adapters.class);

  private ChatProviders() {}

  /** Runs the application with a provider and returns the bodies that it received. */
  static <T> List<JsonNode> ask(
      String provider, Answer answer, Class<T> port, Consumer<T> conversation) {
    List<JsonNode> bodies = new ArrayList<>();
    try (var server = new FakeServer(request -> answer)) {
      withProvider(provider, server.url())
          .run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(ChatModel.class);
            conversation.accept(context.getBean(port));
          });
      server.requests().forEach(request -> bodies.add(JSON.readTree(request.body())));
    }
    return bodies;
  }

  static ApplicationContextRunner withProvider(String provider, String url) {
    return APPLICATION.withPropertyValues(
        "CHAT_PROVIDER=" + provider,
        "ANTHROPIC_API_KEY=anthropic-key",
        "OPENAI_API_KEY=openai-key",
        "DEEPSEEK_API_KEY=deepseek-key",
        "MISTRAL_API_KEY=mistral-key",
        addressOf(provider) + "=" + url);
  }

  private static String addressOf(String provider) {
    return switch (provider) {
      case "deepseek", "mistral" -> "triage.chat." + provider + ".base-url";
      default -> "spring.ai." + provider + ".base-url";
    };
  }

  static JsonNode schemaInTheInstructions(JsonNode body) {
    String instructions = body.at("/messages/0/content").asString();
    return JSON.readTree(instructions.substring(instructions.indexOf('{')));
  }

  static Answer says(String provider, String text) {
    return switch (provider) {
      case "ollama" -> FakeOllama.says(text);
      case "anthropic" ->
          Answer.ok(
              JSON.writeValueAsString(
                  Map.of(
                      "id", "msg_1",
                      "type", "message",
                      "role", "assistant",
                      "model", "claude-haiku-5-5",
                      "content", List.of(Map.of("type", "text", "text", text)),
                      "stop_reason", "end_turn",
                      "usage", Map.of("input_tokens", 1, "output_tokens", 1))));
      default ->
          Answer.ok(
              JSON.writeValueAsString(
                  Map.of(
                      "id",
                      "chatcmpl-1",
                      "object",
                      "chat.completion",
                      "created",
                      1,
                      "model",
                      "any",
                      "usage",
                      Map.of("prompt_tokens", 1, "completion_tokens", 1, "total_tokens", 2),
                      "choices",
                      List.of(
                          Map.of(
                              "index",
                              0,
                              "finish_reason",
                              "stop",
                              "message",
                              Map.of("role", "assistant", "content", text))))));
    };
  }

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(ChatProperties.class)
  @Import({
    ChatProviderCheck.class,
    OllamaChatConfig.class,
    HostedChatConfig.class,
    ChatCalls.class,
    ChatClassificationAdapter.class,
    ChatSuggestionAdapter.class
  })
  static class Adapters {}
}
