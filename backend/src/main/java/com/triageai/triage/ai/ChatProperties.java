package com.triageai.triage.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The model that classifies.
 *
 * @param provider {@code ollama}, {@code anthropic} or {@code openai}, from {@code CHAT_PROVIDER}.
 *     Ollama by default.
 * @param models name of the model of each provider, from {@code OLLAMA_CHAT_MODEL}, {@code
 *     ANTHROPIC_CHAT_MODEL} and {@code OPENAI_CHAT_MODEL}
 * @param ollamaTimeout longest wait for an answer of Ollama, 120 seconds by default. The first one
 *     also loads the model.
 */
@Validated
@ConfigurationProperties("triage.chat")
record ChatProperties(
    @NotBlank String provider,
    @NotNull Map<String, @NotBlank String> models,
    @NotNull Duration ollamaTimeout) {

  static final String OLLAMA = "ollama";
  static final String ANTHROPIC = "anthropic";
  static final String OPENAI = "openai";

  /** The model of the active provider. */
  String model() {
    return models.get(provider);
  }
}
