package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;

/** What kind of work an incident asks for. */
@Schema(enumAsRef = true)
public enum IncidentType {
  BUG,
  IMPROVEMENT,
  NEW_FEATURE,
  TASK
}
