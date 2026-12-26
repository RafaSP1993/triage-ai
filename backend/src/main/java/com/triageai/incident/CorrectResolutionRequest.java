package com.triageai.incident;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record CorrectResolutionRequest(
    @NotBlank(message = IncidentLimits.REQUIRED)
        @Size(max = IncidentLimits.MAX_LONG_TEXT, message = IncidentLimits.TOO_LONG)
        @Pattern(regexp = IncidentLimits.STORABLE, message = IncidentLimits.NOT_STORABLE)
        String resolution,
    @NotNull(message = IncidentLimits.REQUIRED) Long version) {

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "CorrectResolutionRequest[version=" + version + "]";
  }
}
