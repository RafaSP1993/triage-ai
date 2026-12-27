package com.triageai.triage;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * How the application insists when a model does not answer.
 *
 * @param retryDelays the wait before each new attempt, 2 and 10 seconds by default. There are as
 *     many new attempts as waits.
 */
@Validated
@ConfigurationProperties("triage.classification")
record ClassificationProperties(@NotNull List<@NotNull Duration> retryDelays) {}
