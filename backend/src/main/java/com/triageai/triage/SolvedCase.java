package com.triageai.triage;

import com.triageai.incident.IncidentText;

/** A similar incident and how it was solved, as the model reads it. */
public record SolvedCase(IncidentText incident, String resolution) {

  /** Returns the start of the solution, without cutting a character in two. */
  public String startOfResolution(int limit) {
    return IncidentText.startOf(resolution, limit);
  }

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "SolvedCase[id=" + incident.id() + "]";
  }
}
