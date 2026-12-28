package com.triageai.triage;

import java.util.List;

/** The model that turns texts into vectors, so that similar texts have close vectors. */
public interface EmbeddingPort {

  /** Returns the name of the active model. Vectors of different models cannot be compared. */
  String model();

  /**
   * Downloads the model if it is missing, which can take minutes.
   *
   * @throws ModelFailureException if the server of the model does not answer or cannot get it
   */
  void prepareModel();

  /**
   * Returns one vector for each text, in the same order. Slow: never call it in a transaction.
   *
   * @throws ModelFailureException if the model does not answer in time or rejects the texts
   */
  List<float[]> embed(List<String> texts);
}
