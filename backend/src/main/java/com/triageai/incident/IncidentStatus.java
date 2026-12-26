package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;

/** How far the work on an incident has got. */
@Schema(enumAsRef = true)
public enum IncidentStatus {
  OPEN,
  IN_PROGRESS,
  RESOLVED;

  boolean canChangeTo(IncidentStatus next) {
    return switch (this) {
      case OPEN -> next == IN_PROGRESS || next == RESOLVED;
      case IN_PROGRESS -> next == RESOLVED;
      case RESOLVED -> next == IN_PROGRESS;
    };
  }
}
