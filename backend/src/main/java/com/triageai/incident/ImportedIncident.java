package com.triageai.incident;

import java.time.Instant;

/** A resolved incident of Kafka, already cleaned of personal data. */
public record ImportedIncident(
    String jiraKey,
    String title,
    String description,
    IncidentType type,
    IncidentComponent component,
    IncidentPriority priority,
    String resolution,
    Instant createdAt,
    Instant updatedAt,
    Instant resolvedAt) {

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "ImportedIncident[jiraKey=" + jiraKey + "]";
  }
}
