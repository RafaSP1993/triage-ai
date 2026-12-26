package com.triageai.incident;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record CreateIncidentRequest(
    @NotBlank(message = IncidentLimits.REQUIRED)
        @Size(max = IncidentLimits.MAX_TITLE, message = IncidentLimits.TOO_LONG)
        @Pattern(regexp = IncidentLimits.STORABLE, message = IncidentLimits.NOT_STORABLE)
        String title,
    @NotBlank(message = IncidentLimits.REQUIRED)
        @Size(max = IncidentLimits.MAX_LONG_TEXT, message = IncidentLimits.TOO_LONG)
        @Pattern(regexp = IncidentLimits.STORABLE, message = IncidentLimits.NOT_STORABLE)
        String description) {

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "CreateIncidentRequest[hidden]";
  }
}
