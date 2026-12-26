package com.triageai.incident.kafka;

/** Why an incident is not imported. If there are several reasons, the first one counts. */
public enum SkipReason {
  NO_COMMIT("no commit names them"),
  SHORT_DESCRIPTION("description under 100 characters"),
  SHORT_SOLUTION("solution under 100 characters");

  private final String text;

  SkipReason(String text) {
    this.text = text;
  }

  /** Returns the reason in words, for the summary. */
  public String text() {
    return text;
  }
}
