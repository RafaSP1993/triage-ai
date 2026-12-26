package com.triageai.incident;

import java.util.UUID;

/** The text of an incident that describes its problem. */
public record IncidentText(UUID id, String title, String description) {

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "IncidentText[id=" + id + "]";
  }
}
