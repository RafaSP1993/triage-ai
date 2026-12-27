package com.triageai.triage;

import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentResponse;
import com.triageai.incident.IncidentType;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

/** The classification of one incident. Its three values are null while it is pending or failed. */
public record ClassificationResponse(
    ClassificationStatus status,
    @Schema(nullable = true) @Nullable IncidentType type,
    @Schema(nullable = true) @Nullable IncidentComponent component,
    @Schema(nullable = true) @Nullable IncidentPriority priority,
    @Schema(
            nullable = true,
            description = "Only for AGENT and ADMIN, and once the model has given a valid answer")
        @Nullable ProposalResponse proposal,
    @Schema(description = "Send it back with a correction, to detect a change made meanwhile")
        long version) {

  static ClassificationResponse from(
      ClassificationEntity classification, IncidentResponse incident, boolean withProposal) {
    return new ClassificationResponse(
        classification.getStatus(),
        incident.type(),
        incident.component(),
        incident.priority(),
        withProposal && classification.hasProposal() ? ProposalResponse.from(classification) : null,
        classification.getVersion());
  }
}
