package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;

/** How urgent an incident is, most urgent first. */
@Schema(enumAsRef = true)
public enum IncidentPriority {
  BLOCKER,
  CRITICAL,
  MAJOR,
  MINOR,
  TRIVIAL
}
