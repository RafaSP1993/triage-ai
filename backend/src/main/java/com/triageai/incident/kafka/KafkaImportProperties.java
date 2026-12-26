package com.triageai.incident.kafka;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Where the incidents of Kafka come from and how many to take.
 *
 * @param limit most incidents to import, from {@code IMPORT_LIMIT}. Skipped ones do not count.
 * @param jiraUrl address of Jira, without a final slash
 * @param gitUrl address of the Git repository
 * @param gitBranch branch whose commits are read
 * @param pageSize incidents in each request to Jira; its server accepts at most 1,000
 * @param retryDelay wait before the second attempt of a failed request. It doubles each time.
 * @param maxRetryDelay longest wait, also when the server asks for more
 */
@Validated
@ConfigurationProperties("triage.import")
record KafkaImportProperties(
    @Min(1) @DefaultValue("3000") int limit,
    @NotBlank @DefaultValue("https://issues.apache.org/jira") String jiraUrl,
    @NotBlank @DefaultValue("https://github.com/apache/kafka") String gitUrl,
    @NotBlank @DefaultValue("trunk") String gitBranch,
    @Min(1) @Max(1000) @DefaultValue("500") int pageSize,
    @NotNull @DefaultValue("2s") Duration retryDelay,
    @NotNull @DefaultValue("60s") Duration maxRetryDelay) {}
