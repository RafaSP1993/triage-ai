package com.triageai.triage;

import com.triageai.incident.IncidentText;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Asks the model, and insists if the failure looks temporary. Always the same provider. */
@Component
@Profile(Profiles.CLASSIFIES)
class Classifier {

  private final ClassificationPort model;
  private final ClassificationProperties properties;

  Classifier(ClassificationPort model, ClassificationProperties properties) {
    this.model = model;
    this.properties = properties;
  }

  /**
   * Returns the proposal of the model.
   *
   * @throws ModelFailureException if there is no valid answer after the last attempt
   */
  Proposal classify(IncidentText incident) {
    return Attempts.insist(
        properties.retryDelays(),
        () -> {
          model.prepareModel();
          return new Proposal(
              model.classify(incident), model.provider(), model.model(), model.promptVersion());
        });
  }

  /**
   * Gets the model ready before the first incident, although each call also checks it.
   *
   * @throws ModelFailureException if it is not possible
   */
  void prepare() {
    Attempts.insist(
        properties.retryDelays(),
        () -> {
          model.prepareModel();
          return model;
        });
  }
}
