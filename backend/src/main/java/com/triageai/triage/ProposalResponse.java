package com.triageai.triage;

import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentType;
import java.time.Instant;

/** What the model proposed, even if a person corrected it later. */
public record ProposalResponse(
    IncidentType type,
    IncidentComponent component,
    IncidentPriority priority,
    String provider,
    String model,
    String promptVersion,
    Instant createdAt) {

  static ProposalResponse from(ClassificationEntity classification) {
    IncidentClassification values = classification.getProposedValues();
    return new ProposalResponse(
        values.type(),
        values.component(),
        values.priority(),
        classification.getProvider(),
        classification.getModel(),
        classification.getPromptVersion(),
        classification.getProposedAt());
  }
}
