package com.triageai.triage;

import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentType;
import jakarta.validation.constraints.NotNull;

record CorrectClassificationRequest(
    @NotNull(message = REQUIRED) IncidentType type,
    @NotNull(message = REQUIRED) IncidentComponent component,
    @NotNull(message = REQUIRED) IncidentPriority priority,
    @NotNull(message = REQUIRED) Long version) {

  private static final String REQUIRED = "is required";

  IncidentClassification values() {
    return new IncidentClassification(type, component, priority);
  }
}
