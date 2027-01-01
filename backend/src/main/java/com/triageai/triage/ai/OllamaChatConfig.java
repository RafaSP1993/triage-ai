package com.triageai.triage.ai;

import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The local chat model, instead of the one of Spring AI: that one waits for an answer without a
 * limit and repeats a failed call up to 10 times.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = ChatProperties.OLLAMA)
class OllamaChatConfig {

  /**
   * The longest request, a suggestion with five cases, and its answer fit with room to spare. The
   * classification needs less, but with another size Ollama would load the model again.
   */
  private static final int CONTEXT_TOKENS = 8_192;

  /**
   * No answer needs more. Without a limit, a model that repeats itself only stops with the time.
   */
  private static final int ANSWER_TOKENS = 1_024;

  @Bean
  OllamaChatModel ollamaChatModel(OllamaConnectionDetails connection, ChatProperties properties) {
    return OllamaChatModel.builder()
        .ollamaApi(RestCalls.ollama(connection, properties.ollamaTimeout()))
        .options(
            OllamaChatOptions.builder()
                .model(properties.model())
                .temperature(0.0)
                .numCtx(CONTEXT_TOKENS)
                .numPredict(ANSWER_TOKENS)
                .disableThinking()
                .build())
        .retryTemplate(RestCalls.onlyOnce())
        .build();
  }

  @Bean
  LocalModel localChatModel(OllamaConnectionDetails connection, ChatProperties properties) {
    return new LocalModel(
        RestCalls.ollama(connection, properties.ollamaTimeout()), properties.model());
  }
}
