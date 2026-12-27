package com.triageai.triage;

import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentText;

/** The model that proposes type, component and priority. The configuration decides which one. */
public interface ClassificationPort {

  /** Returns the provider: {@code ollama}, {@code anthropic} or {@code openai}. */
  String provider();

  /** Returns the name of the model, as its provider knows it. */
  String model();

  /** Returns the version of the instructions that the model gets. */
  String promptVersion();

  /**
   * Downloads the model if it is local and missing, which can take minutes. Does nothing with the
   * other providers.
   *
   * @throws ModelFailureException if the server of the model does not answer or cannot get it
   */
  void prepareModel();

  /**
   * Asks the model once, without repeating a failed call. The text is sent as data, shortened if it
   * is long. Slow: never call it in a transaction.
   *
   * @return three values of the catalogue
   * @throws ModelFailureException if there is no valid answer
   */
  IncidentClassification classify(IncidentText incident);
}
