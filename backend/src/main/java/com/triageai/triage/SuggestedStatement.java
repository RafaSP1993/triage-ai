package com.triageai.triage;

import java.util.List;
import java.util.UUID;

/**
 * One step of a suggested solution.
 *
 * @param caseIds the incidents that it comes from, at least one and without repeating any
 */
public record SuggestedStatement(String text, List<UUID> caseIds) {

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "SuggestedStatement[caseIds=" + caseIds + "]";
  }
}
