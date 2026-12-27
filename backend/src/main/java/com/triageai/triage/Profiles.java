package com.triageai.triage;

/** When each part of this package runs. The commands use the same application without a model. */
public final class Profiles {

  /** Whatever classifies: the application and the evaluation of the classification. */
  public static final String CLASSIFIES =
      "!" + KafkaImportCommand.PROFILE + " & !" + SearchEvaluationCommand.PROFILE;

  /** Only the application, and none of the commands. */
  public static final String SERVES = CLASSIFIES + " & !" + EvaluationCommand.PROFILE;

  private Profiles() {}
}
