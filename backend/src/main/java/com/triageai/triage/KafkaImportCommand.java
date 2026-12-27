package com.triageai.triage;

import com.triageai.incident.kafka.ImportSummary;
import com.triageai.incident.kafka.KafkaImportService;
import com.triageai.incident.kafka.KafkaImportStoppedException;
import com.triageai.incident.kafka.SkipReason;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Imports the incidents of Kafka and prepares every incident for similarity search. Runs only with
 * the profile {@code import}, and then the application ends.
 */
@Component
@Profile(KafkaImportCommand.PROFILE)
public class KafkaImportCommand implements ApplicationRunner, ExitCodeGenerator {

  /** The Spring profile that turns the application into this command. */
  public static final String PROFILE = "import";

  private static final Logger log = LoggerFactory.getLogger(KafkaImportCommand.class);

  private final KafkaImportService importService;
  private final Embedder embedder;
  private final EmbeddingPort model;
  private int exitCode;

  KafkaImportCommand(KafkaImportService importService, Embedder embedder, EmbeddingPort model) {
    this.importService = importService;
    this.embedder = embedder;
    this.model = model;
  }

  @Override
  public void run(ApplicationArguments arguments) {
    exitCode = 1;
    try {
      ImportSummary summary = importService.importIncidents();
      logSummary(summary);
      log.info("Prepared for similarity search: {}", embedder.prepareAll());
      exitCode = 0;
    } catch (KafkaImportStoppedException e) {
      logStop(e.getMessage());
    } catch (ModelFailureException e) {
      logStop(explanation(e));
    }
  }

  /** Returns 0 if the import finished, even if it skipped incidents, and 1 if it had to stop. */
  @Override
  public int getExitCode() {
    return exitCode;
  }

  private String explanation(ModelFailureException failure) {
    return switch (failure.kind()) {
      case DOWNLOAD_FAILED -> "Ollama could not download the model " + model.model() + ".";
      case UNAVAILABLE -> "The model " + model.model() + " in Ollama does not answer.";
      default -> "The model " + model.model() + " failed: " + failure.getMessage() + ".";
    };
  }

  private static void logStop(String reason) {
    log.error(
        "The import stopped. {} What was saved stays: run the command again to continue.", reason);
  }

  private static void logSummary(ImportSummary summary) {
    log.info("Read: {}", summary.read());
    log.info("Created: {}", summary.created());
    log.info("Updated: {}", summary.updated());
    log.info("Unchanged: {}", summary.unchanged());
    for (SkipReason reason : SkipReason.values()) {
      log.info("Skipped, {}: {}", reason.text(), summary.skipped().getOrDefault(reason, 0));
    }
    log.info("Failed: {}", summary.failed());
  }
}
