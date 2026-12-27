package com.triageai.triage;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The evaluation of the classification.
 *
 * @param limit how many imported incidents to classify, from {@code EVALUATION_LIMIT}. 200 by
 *     default. With a provider that charges, each one costs money.
 */
@Validated
@ConfigurationProperties("triage.evaluation")
record EvaluationProperties(@Min(1) @Max(10_000) int limit) {}
