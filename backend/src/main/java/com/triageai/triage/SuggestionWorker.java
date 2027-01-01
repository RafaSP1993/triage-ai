package com.triageai.triage;

import com.triageai.triage.ModelFailureException.Kind;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Asks the model for suggestions in the background, one at a time. It has its own thread, so an
 * agent does not wait for every pending classification.
 *
 * <p>A request is only in memory. If the application stops, it ends as failed at the next start,
 * because nobody asks for a suggestion except an agent.
 */
@Component
@Profile(Profiles.SERVES)
class SuggestionWorker {

  private static final Logger log = LoggerFactory.getLogger(SuggestionWorker.class);

  private static final int SECONDS_TO_STOP = 5;

  private final SuggestionRepository suggestions;
  private final SuggestionPort model;
  private final SuggestionProperties properties;
  private final Clock clock;
  private final ExecutorService thread =
      Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("suggestion").factory());

  SuggestionWorker(
      SuggestionRepository suggestions,
      SuggestionPort model,
      SuggestionProperties properties,
      Clock clock) {
    this.suggestions = suggestions;
    this.model = model;
    this.properties = properties;
    this.clock = clock;
  }

  /** Before anyone can ask for a new one. */
  @PostConstruct
  void endUnfinished() {
    int unfinished = suggestions.failUnfinished();
    if (unfinished > 0) {
      log.info("{} suggestions were not finished when the application stopped.", unfinished);
    }
  }

  /** Generates the suggestion later. Its request is already stored. */
  void enqueue(SuggestionRequest request) {
    try {
      thread.execute(() -> process(request));
    } catch (RejectedExecutionException e) {
      log.info("The suggestion for incident {} ends at the next start.", request.incident().id());
    }
  }

  @PreDestroy
  void stop() throws InterruptedException {
    thread.shutdownNow();
    if (!thread.awaitTermination(SECONDS_TO_STOP, TimeUnit.SECONDS)) {
      log.warn("The model is still answering. Its suggestion is lost.");
    }
  }

  private void process(SuggestionRequest request) {
    UUID incidentId = request.incident().id();
    try {
      Optional<List<SuggestedStatement>> answer = ask(request);
      if (answer.isPresent()) {
        suggestions.complete(incidentId, request.textHash(), model, answer.get(), clock.instant());
      } else {
        suggestions.end(incidentId, SuggestionStatus.NOT_ENOUGH_EVIDENCE);
      }
    } catch (ModelFailureException e) {
      failed(incidentId, e);
    } catch (RuntimeException e) {
      // Only the type: the message could have the text.
      log.error("The suggestion for incident {} ended in {}.", incidentId, e.getClass().getName());
      suggestions.end(incidentId, SuggestionStatus.FAILED);
    }
  }

  private Optional<List<SuggestedStatement>> ask(SuggestionRequest request) {
    return Attempts.insist(
        properties.retryDelays(),
        () -> {
          model.prepareModel();
          return model.suggest(request.incident(), request.cases());
        });
  }

  private void failed(UUID incidentId, ModelFailureException failure) {
    if (thread.isShutdown()) {
      // Not a failure of the model. The next start ends it.
      return;
    }
    log.warn("No suggestion for incident {}: {}.", incidentId, failure.getMessage());
    suggestions.end(
        incidentId,
        failure.kind() == Kind.INVALID_ANSWER
            ? SuggestionStatus.NO_VALID_ANSWER
            : SuggestionStatus.FAILED);
  }
}
