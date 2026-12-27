package com.triageai.triage;

import com.triageai.incident.IncidentText;
import com.triageai.triage.ModelFailureException.Kind;
import java.time.Duration;
import java.util.Iterator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Asks the model, and insists if the failure looks temporary. Always the same provider. */
@Component
@Profile("!" + KafkaImportCommand.PROFILE)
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
    Iterator<Duration> delays = properties.retryDelays().iterator();
    while (true) {
      try {
        model.prepareModel();
        return new Proposal(
            model.classify(incident), model.provider(), model.model(), model.promptVersion());
      } catch (ModelFailureException e) {
        if (e.kind() != Kind.UNAVAILABLE || !delays.hasNext()) {
          throw e;
        }
        pause(delays.next());
      }
    }
  }

  private static void pause(Duration delay) {
    try {
      Thread.sleep(delay);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ModelFailureException(Kind.INTERRUPTED);
    }
  }
}
