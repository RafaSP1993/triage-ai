package com.triageai.triage.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The local model for similarity search.
 *
 * @param model name in Ollama, from {@code EMBEDDING_MODEL}. Its vectors must have 1,024
 *     dimensions. After a change, the import command prepares every incident again.
 * @param timeout longest wait for the vectors of a group of texts, 60 seconds by default. The first
 *     one also loads the model.
 */
@Validated
@ConfigurationProperties("triage.embedding")
record EmbeddingProperties(@NotBlank String model, @NotNull Duration timeout) {}
