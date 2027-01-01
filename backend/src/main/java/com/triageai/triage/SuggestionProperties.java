package com.triageai.triage;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The suggested solutions.
 *
 * @param minCases fewest similar cases needed to ask the model, from {@code SUGGESTION_MIN_CASES}.
 *     1 by default.
 * @param retryDelays the wait before each new attempt when the model does not answer, 2 seconds by
 *     default. There are as many new attempts as waits.
 */
@Validated
@ConfigurationProperties("triage.suggestion")
record SuggestionProperties(
    @Min(1) @Max(SimilarIncidentService.LIMIT) int minCases,
    @NotNull List<@NotNull Duration> retryDelays) {}
