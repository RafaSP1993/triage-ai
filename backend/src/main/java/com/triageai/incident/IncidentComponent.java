package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;

/** The area of Kafka an incident belongs to. */
@Schema(enumAsRef = true)
public enum IncidentComponent {
  STREAMS,
  CLIENTS,
  BROKER,
  KRAFT,
  CONNECT,
  SECURITY,
  TOOLS,
  BUILD_AND_TESTS,
  DOCUMENTATION,
  OTHER
}
