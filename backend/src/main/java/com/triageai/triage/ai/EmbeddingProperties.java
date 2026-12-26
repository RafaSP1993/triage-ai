package com.triageai.triage.ai;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The local model for similarity search.
 *
 * @param model name in Ollama, from {@code EMBEDDING_MODEL}. Its vectors must have 1,024
 *     dimensions. After a change, the import command prepares every incident again.
 */
@Validated
@ConfigurationProperties("triage.embedding")
record EmbeddingProperties(@NotBlank String model) {}
