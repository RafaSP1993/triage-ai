package com.triageai.triage;

import com.triageai.incident.ClassifiedText;
import com.triageai.incident.ImportedIncidentService;
import com.triageai.incident.IncidentClassification;
import com.triageai.triage.EvaluationReport.Result;
import com.triageai.triage.ModelFailureException.Kind;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Measures how well the active model classifies, with incidents whose values are known. */
@Service
@Profile(EvaluationCommand.PROFILE)
public class EvaluationService {

  private static final Logger log = LoggerFactory.getLogger(EvaluationService.class);

  /** For adjusting the instructions of the model. An evaluation with them would be too good. */
  private static final int RESERVED = 100;

  private static final int INCIDENTS_BETWEEN_LOGS = 20;

  private final ImportedIncidentService incidents;
  private final Classifier classifier;
  private final ClassificationPort model;

  EvaluationService(
      ImportedIncidentService incidents, Classifier classifier, ClassificationPort model) {
    this.incidents = incidents;
    this.classifier = classifier;
    this.model = model;
  }

  /**
   * Classifies imported incidents, always the same ones, and compares the answers with Jira. Stores
   * nothing.
   *
   * @param limit how many at most
   * @return the comparison, or empty if there are not enough imported incidents
   * @throws ModelFailureException if the model cannot be used. An answer that is not valid does not
   *     stop the evaluation.
   */
  public Optional<EvaluationReport> evaluate(int limit) {
    List<ClassifiedText> sample = incidents.sample(RESERVED, limit);
    if (sample.isEmpty()) {
      return Optional.empty();
    }
    log.info(
        "Sending {} incidents to {}, model {}, instructions {}.",
        sample.size(),
        model.provider(),
        model.model(),
        model.promptVersion());
    // Neither the download nor the start of the model count as time of an incident.
    classifier.prepare();
    List<Result> results = new ArrayList<>();
    for (ClassifiedText incident : sample) {
      results.add(ask(incident));
      if (results.size() % INCIDENTS_BETWEEN_LOGS == 0) {
        log.info("{} of {} classified.", results.size(), sample.size());
      }
    }
    return Optional.of(EvaluationReport.from(results));
  }

  private Result ask(ClassifiedText incident) {
    long start = System.nanoTime();
    Optional<IncidentClassification> proposed;
    try {
      proposed = Optional.of(classifier.classify(incident.text()).values());
    } catch (ModelFailureException e) {
      if (e.kind() != Kind.INVALID_ANSWER) {
        throw e;
      }
      proposed = Optional.empty();
    }
    return new Result(incident.values(), proposed, Duration.ofNanos(System.nanoTime() - start));
  }
}
