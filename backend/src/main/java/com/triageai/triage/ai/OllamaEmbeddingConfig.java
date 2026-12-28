package com.triageai.triage.ai;

import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The local embedding model, instead of the one of Spring AI, which waits without a limit. */
@Configuration(proxyBeanMethods = false)
class OllamaEmbeddingConfig {

  @Bean
  OllamaEmbeddingModel ollamaEmbeddingModel(
      OllamaConnectionDetails connection, EmbeddingProperties properties) {
    return OllamaEmbeddingModel.builder()
        .ollamaApi(RestCalls.ollama(connection, properties.timeout()))
        .options(OllamaEmbeddingOptions.builder().model(properties.model()).build())
        .build();
  }
}
