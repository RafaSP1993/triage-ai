package com.triageai.triage;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The search of similar incidents.
 *
 * @param threshold lowest similarity to show a case, from 0 to 1, from {@code
 *     SIMILARITY_THRESHOLD}. 0.65 by default. It belongs to one embedding model: another one needs
 *     a new evaluation.
 * @param retryDelays the wait before each new attempt when the embedding model does not answer, 2
 *     and 10 seconds by default. There are as many new attempts as waits.
 */
@Validated
@ConfigurationProperties("triage.similarity")
record SimilarityProperties(
    @DecimalMin("0") @DecimalMax("1") double threshold,
    @NotNull List<@NotNull Duration> retryDelays) {}
