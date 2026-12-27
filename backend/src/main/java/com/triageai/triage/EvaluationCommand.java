package com.triageai.triage;

import com.triageai.triage.EvaluationReport.Accuracy;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Prints how often the active model classifies as Jira does. Runs only with the profile {@code
 * evaluate}, and then the application ends.
 */
@Component
@Profile(EvaluationCommand.PROFILE)
public class EvaluationCommand implements ApplicationRunner, ExitCodeGenerator {

  /** The Spring profile that turns the application into this command. */
  public static final String PROFILE = "evaluate";

  private static final Logger log = LoggerFactory.getLogger(EvaluationCommand.class);

  private static final double MILLIS = 1_000;

  private final EvaluationService evaluationService;
  private final EvaluationProperties properties;
  private int exitCode;

  EvaluationCommand(EvaluationService evaluationService, EvaluationProperties properties) {
    this.evaluationService = evaluationService;
    this.properties = properties;
  }

  @Override
  public void run(ApplicationArguments arguments) {
    exitCode = 1;
    try {
      Optional<EvaluationReport> report = evaluationService.evaluate(properties.limit());
      if (report.isEmpty()) {
        log.error("There are not enough imported incidents. Run the import first.");
        return;
      }
      logReport(report.get());
      exitCode = 0;
    } catch (ModelFailureException e) {
      log.error("The evaluation stopped: {}.", e.getMessage());
    }
  }

  /** Returns 0 if the evaluation finished, however good the model is, and 1 if it had to stop. */
  @Override
  public int getExitCode() {
    return exitCode;
  }

  private static void logReport(EvaluationReport report) {
    log.info("Incidents: {}", report.incidents());
    logAccuracy("Type", report.type());
    logAccuracy("Component", report.component());
    logAccuracy("Priority", report.priority());
    log.info("Answers that were not valid: {}", report.invalid());
    log.info("Time for each incident: {} s", oneDecimal(report.medianTime().toMillis() / MILLIS));
  }

  private static void logAccuracy(String field, Accuracy accuracy) {
    log.info(
        "{}: {}% right. Always answering {}: {}%",
        field,
        oneDecimal(accuracy.model()),
        accuracy.mostCommon(),
        oneDecimal(accuracy.baseline()));
  }

  private static String oneDecimal(double number) {
    return String.format(Locale.ROOT, "%.1f", number);
  }
}
