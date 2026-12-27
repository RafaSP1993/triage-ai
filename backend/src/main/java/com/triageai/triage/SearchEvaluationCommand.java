package com.triageai.triage;

import com.triageai.triage.SearchEvaluationReport.Row;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Prints how good the search of similar incidents is and which threshold fits it. Runs only with
 * the profile {@code evaluate-search}, and then the application ends.
 */
@Component
@Profile(SearchEvaluationCommand.PROFILE)
public class SearchEvaluationCommand implements ApplicationRunner, ExitCodeGenerator {

  /** The Spring profile that turns the application into this command. */
  public static final String PROFILE = "evaluate-search";

  private static final Logger log = LoggerFactory.getLogger(SearchEvaluationCommand.class);

  private final SearchEvaluationService evaluationService;
  private final SimilarityProperties properties;
  private int exitCode;

  SearchEvaluationCommand(
      SearchEvaluationService evaluationService, SimilarityProperties properties) {
    this.evaluationService = evaluationService;
    this.properties = properties;
  }

  @Override
  public void run(ApplicationArguments arguments) {
    exitCode = 1;
    try {
      Optional<SearchEvaluationReport> report = evaluationService.evaluate();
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

  /** Returns 0 if the evaluation finished, however good the search is, and 1 if it had to stop. */
  @Override
  public int getExitCode() {
    return exitCode;
  }

  private void logReport(SearchEvaluationReport report) {
    log.info("Incidents compared: {}", report.incidents());
    log.info(
        "Of them, linked to another one in Jira: {}. Links left out, not imported: {}",
        report.linkedIncidents(),
        report.linksLeftOut());
    log.info("recall@5 without a threshold: {}%", oneDecimal(report.recall()));
    for (Row row : report.rows()) {
      log.info(
          "Threshold {}: recall@5 {}%, unrelated texts with results {} of {}, incidents with one"
              + " case or more {}%, two {}%, three {}%",
          twoDecimals(row.threshold()),
          oneDecimal(row.recall()),
          row.unrelatedWithResults(),
          report.unrelatedTexts(),
          oneDecimal(row.withOneCase()),
          oneDecimal(row.withTwoCases()),
          oneDecimal(row.withThreeCases()));
    }
    logThreshold(report.chosenThreshold());
  }

  private void logThreshold(OptionalDouble chosen) {
    if (chosen.isEmpty()) {
      log.warn("No threshold leaves every unrelated text without results.");
      return;
    }
    log.info(
        "Lowest threshold that leaves every unrelated text without results: {}. Configured: {}",
        twoDecimals(chosen.getAsDouble()),
        properties.threshold());
  }

  private static String oneDecimal(double value) {
    return String.format(Locale.ROOT, "%.1f", value);
  }

  private static String twoDecimals(double value) {
    return String.format(Locale.ROOT, "%.2f", value);
  }
}
