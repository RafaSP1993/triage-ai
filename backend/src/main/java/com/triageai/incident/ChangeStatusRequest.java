package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@ResolutionFitsStatus
record ChangeStatusRequest(
    @NotNull(message = IncidentLimits.REQUIRED) IncidentStatus status,
    @Schema(description = "Required to change to RESOLVED, and not accepted otherwise")
        @Size(max = IncidentLimits.MAX_LONG_TEXT, message = IncidentLimits.TOO_LONG)
        @Pattern(regexp = IncidentLimits.STORABLE, message = IncidentLimits.NOT_STORABLE)
        String resolution,
    @NotNull(message = IncidentLimits.REQUIRED) Long version) {

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "ChangeStatusRequest[status=" + status + ", version=" + version + "]";
  }
}
