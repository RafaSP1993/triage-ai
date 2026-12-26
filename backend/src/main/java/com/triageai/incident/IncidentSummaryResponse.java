package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What a list shows of an incident. */
public record IncidentSummaryResponse(
    UUID id,
    String title,
    IncidentStatus status,
    @Schema(nullable = true) @Nullable IncidentType type,
    @Schema(nullable = true) @Nullable IncidentComponent component,
    @Schema(nullable = true) @Nullable IncidentPriority priority,
    IncidentSource source,
    Instant createdAt) {

  static IncidentSummaryResponse from(IncidentEntity incident) {
    return new IncidentSummaryResponse(
        incident.getId(),
        incident.getTitle(),
        incident.getStatus(),
        incident.getType(),
        incident.getComponent(),
        incident.getPriority(),
        incident.getSource(),
        incident.getCreatedAt());
  }
}
