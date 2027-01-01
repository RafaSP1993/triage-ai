package com.triageai.triage;

import com.triageai.incident.IncidentText;
import java.util.List;

/** What the model gets. The cases are never searched again, so it can only cite these. */
record SuggestionRequest(IncidentText incident, List<SolvedCase> cases) {

  /** Of the whole text, also of what the model does not read. */
  String textHash() {
    return hashOf(incident);
  }

  static String hashOf(IncidentText incident) {
    return PreparedText.sha256(PreparedText.join(incident.title(), incident.description()));
  }
}
