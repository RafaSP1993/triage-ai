package com.triageai.triage;

import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentSource;
import com.triageai.incident.ResolvedIncident;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A resolved incident that looks like the current one, and how it was solved. */
public record SimilarIncidentResponse(
    UUID id,
    String title,
    IncidentSource source,
    @Schema(nullable = true) @Nullable IncidentComponent component,
    @Schema(description = "From 0 to 1, where 1 is the same text") double similarity,
    String resolution,
    @Schema(nullable = true, description = "Only if it was imported") @Nullable String jiraKey,
    @Schema(nullable = true, description = "Only if it was imported") @Nullable String jiraUrl) {

  static SimilarIncidentResponse from(ResolvedIncident incident, double similarity) {
    return new SimilarIncidentResponse(
        incident.id(),
        incident.title(),
        incident.source(),
        incident.component(),
        similarity,
        incident.resolution(),
        incident.jiraKey(),
        incident.jiraUrl());
  }

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "SimilarIncidentResponse[id=" + id + "]";
  }
}
