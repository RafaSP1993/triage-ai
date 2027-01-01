package com.triageai.triage;

import com.triageai.incident.IncidentText;
import java.util.List;
import java.util.Optional;

/** The model that suggests solutions, the same that classifies. */
public interface SuggestionPort {

  /** Returns the provider, for example {@code ollama}. */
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
   * Asks the model once, without repeating a failed call. The texts are sent as data, shortened if
   * they are long. Slow: never call it in a transaction.
   *
   * @param cases the only ones that the suggestion may cite, at least one
   * @return at least one statement, each with at least one of the cases, or empty if the model says
   *     that the cases do not answer the problem
   * @throws ModelFailureException if there is no valid answer
   */
  Optional<List<SuggestedStatement>> suggest(IncidentText incident, List<SolvedCase> cases);
}
