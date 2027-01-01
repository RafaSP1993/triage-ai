package com.triageai.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/** One invented Ollama for the shared context. Unless a test says otherwise, it cannot classify. */
@TestConfiguration(proxyBeanMethods = false)
public class LocalModels {

  @Bean
  FakeOllama fakeOllama() {
    return new FakeOllama();
  }

  @Bean
  DynamicPropertyRegistrar localModelProperties(FakeOllama ollama) {
    return properties -> {
      properties.add("spring.ai.ollama.base-url", ollama::url);
      properties.add("triage.classification.retry-delays", () -> "1ms,1ms");
      properties.add("triage.similarity.retry-delays", () -> "1ms,1ms");
      properties.add("triage.suggestion.retry-delays", () -> "1ms");
    };
  }
}
