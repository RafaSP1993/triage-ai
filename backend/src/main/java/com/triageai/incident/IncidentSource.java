package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;

/** Where an incident comes from. Only those of the application can be changed. */
@Schema(enumAsRef = true)
public enum IncidentSource {
  APPLICATION,
  KAFKA_JIRA
}
