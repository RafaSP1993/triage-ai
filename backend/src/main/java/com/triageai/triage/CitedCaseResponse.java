package com.triageai.triage;

import java.util.UUID;

/** An incident that supports a statement, whatever its status is now. */
public record CitedCaseResponse(UUID id, String title) {

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "CitedCaseResponse[id=" + id + "]";
  }
}
