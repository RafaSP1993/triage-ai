package com.triageai.triage.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The model that classifies and suggests solutions.
 *
 * @param provider {@code ollama}, {@code anthropic}, {@code openai}, {@code deepseek} or {@code
 *     mistral}, from {@code CHAT_PROVIDER}. Ollama by default.
 * @param models name of the model of each provider, from {@code OLLAMA_CHAT_MODEL}, {@code
 *     ANTHROPIC_CHAT_MODEL} and so on
 * @param ollamaTimeout longest wait for an answer of Ollama, 180 seconds by default. The first one
 *     also loads the model, and Ollama answers one request at a time.
 * @param deepseek how to reach DeepSeek
 * @param mistral how to reach Mistral
 */
@Validated
@ConfigurationProperties("triage.chat")
record ChatProperties(
    @NotBlank String provider,
    @NotNull Map<String, @NotBlank String> models,
    @NotNull Duration ollamaTimeout,
    @NotNull @Valid Connection deepseek,
    @NotNull @Valid Connection mistral) {

  static final String OLLAMA = "ollama";
  static final String ANTHROPIC = "anthropic";
  static final String OPENAI = "openai";
  static final String DEEPSEEK = "deepseek";
  static final String MISTRAL = "mistral";

  /** The model of the active provider. */
  String model() {
    return models.get(provider);
  }

  /**
   * How to reach a provider whose Spring AI module we configure ourselves.
   *
   * @param apiKey key of the owner. Empty if they chose another provider.
   * @param timeout longest wait for an answer
   */
  record Connection(@NotBlank String baseUrl, String apiKey, @NotNull Duration timeout) {}
}
