package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One incident in full. */
public record IncidentResponse(
    UUID id,
    String title,
    String description,
    IncidentStatus status,
    @Schema(nullable = true) @Nullable IncidentType type,
    @Schema(nullable = true) @Nullable IncidentComponent component,
    @Schema(nullable = true) @Nullable IncidentPriority priority,
    IncidentSource source,
    @Schema(nullable = true, description = "Only for AGENT and ADMIN, and never if imported")
        @Nullable String reporterEmail,
    @Schema(nullable = true, description = "Kept when the incident is reopened")
        @Nullable String resolution,
    Instant createdAt,
    Instant updatedAt,
    @Schema(nullable = true, description = "Only while the incident is RESOLVED")
        @Nullable Instant resolvedAt,
    @Schema(nullable = true, description = "Only if imported") @Nullable String jiraKey,
    @Schema(nullable = true, description = "The original incident. Only if imported")
        @Nullable String jiraUrl,
    @Schema(description = "Send it back with a change, to detect that someone else saved first")
        long version) {

  private static final String JIRA_ISSUES = "https://issues.apache.org/jira/browse/";

  static IncidentResponse from(IncidentEntity incident, @Nullable String reporterEmail) {
    return new IncidentResponse(
        incident.getId(),
        incident.getTitle(),
        incident.getDescription(),
        incident.getStatus(),
        incident.getType(),
        incident.getComponent(),
        incident.getPriority(),
        incident.getSource(),
        reporterEmail,
        incident.getResolution(),
        incident.getCreatedAt(),
        incident.getUpdatedAt(),
        incident.getResolvedAt(),
        incident.getJiraKey(),
        jiraUrl(incident.getJiraKey()),
        incident.getVersion());
  }

  /** Built from the key, so no address from an imported text is ever used. */
  private static @Nullable String jiraUrl(@Nullable String jiraKey) {
    return jiraKey == null ? null : JIRA_ISSUES + jiraKey;
  }

  /** Keeps the text and the email out of logs. */
  @Override
  public String toString() {
    return "IncidentResponse[id=" + id + "]";
  }
}
