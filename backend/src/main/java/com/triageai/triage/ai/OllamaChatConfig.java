package com.triageai.triage.ai;

import java.time.Duration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * The local chat model, instead of the one of Spring AI: that one waits for an answer without a
 * limit and repeats a failed call up to 10 times. Embeddings keep their own connection.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = ChatProperties.OLLAMA)
class OllamaChatConfig {

  /** The instructions, a shortened incident and the answer fit with room to spare. */
  private static final int CONTEXT_TOKENS = 4_096;

  @Bean
  OllamaChatModel ollamaChatModel(OllamaConnectionDetails connection, ChatProperties properties) {
    return OllamaChatModel.builder()
        .ollamaApi(ollamaApi(connection, properties.ollamaTimeout()))
        .options(
            OllamaChatOptions.builder()
                .model(properties.model())
                .temperature(0.0)
                .numCtx(CONTEXT_TOKENS)
                .disableThinking()
                .build())
        .retryTemplate(new RetryTemplate(RetryPolicy.withMaxRetries(0)))
        .build();
  }

  @Bean
  LocalModel localChatModel(OllamaConnectionDetails connection, ChatProperties properties) {
    return new LocalModel(ollamaApi(connection, properties.ollamaTimeout()), properties.model());
  }

  private static OllamaApi ollamaApi(OllamaConnectionDetails connection, Duration timeout) {
    var requests = new JdkClientHttpRequestFactory();
    requests.setReadTimeout(timeout);
    return OllamaApi.builder()
        .baseUrl(connection.getBaseUrl())
        .restClientBuilder(RestClient.builder().requestFactory(requests))
        .build();
  }
}
