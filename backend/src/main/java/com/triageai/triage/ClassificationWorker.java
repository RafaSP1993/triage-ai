package com.triageai.triage;

import com.triageai.incident.IncidentService;
import com.triageai.incident.IncidentText;
import com.triageai.triage.ModelFailureException.Kind;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Classifies the pending incidents in the background, one at a time: a local model does not answer
 * two sooner at once.
 *
 * <p>The table is the real queue. What is only in memory when the application stops is read again
 * at the next start.
 */
@Component
@Profile("!" + KafkaImportCommand.PROFILE + " & !" + EvaluationCommand.PROFILE)
class ClassificationWorker {

  private static final Logger log = LoggerFactory.getLogger(ClassificationWorker.class);

  private static final int SECONDS_TO_STOP = 5;

  private final ClassificationService classificationService;
  private final IncidentService incidentService;
  private final Classifier classifier;
  private final ExecutorService thread =
      Executors.newSingleThreadExecutor(
          Thread.ofPlatform().daemon().name("classification").factory());

  ClassificationWorker(
      ClassificationService classificationService,
      IncidentService incidentService,
      Classifier classifier) {
    this.classificationService = classificationService;
    this.incidentService = incidentService;
    this.classifier = classifier;
  }

  @EventListener(ApplicationReadyEvent.class)
  void takeUpPending() {
    classificationService.pendingIncidents().forEach(this::enqueue);
  }

  /** Runs after the commit, so the worker always finds what the request saved. */
  @TransactionalEventListener
  void requested(ClassificationRequested request) {
    enqueue(request.incidentId());
  }

  @PreDestroy
  void stop() throws InterruptedException {
    thread.shutdownNow();
    if (!thread.awaitTermination(SECONDS_TO_STOP, TimeUnit.SECONDS)) {
      log.warn("The model is still answering. Its incident is classified at the next start.");
    }
  }

  private void enqueue(UUID incidentId) {
    try {
      thread.execute(() -> process(incidentId));
    } catch (RejectedExecutionException e) {
      log.info("Incident {} is classified at the next start.", incidentId);
    }
  }

  private void process(UUID incidentId) {
    try {
      Optional<Integer> request = classificationService.pendingRequest(incidentId);
      if (request.isPresent()) {
        classify(incidentService.text(incidentId), request.get());
      }
    } catch (RuntimeException e) {
      // Only the type: the message could have the text. The row stays pending until the next start.
      log.error("Incident {} is still pending after {}.", incidentId, e.getClass().getName());
    }
  }

  private void classify(IncidentText incident, int request) {
    Proposal proposal;
    try {
      proposal = classifier.classify(incident);
    } catch (ModelFailureException e) {
      failed(incident.id(), request, e);
      return;
    }
    if (!classificationService.complete(incident.id(), request, proposal)) {
      log.info("The answer for incident {} came too late and was discarded.", incident.id());
    }
  }

  private void failed(UUID incidentId, int request, ModelFailureException failure) {
    if (thread.isShutdown()) {
      // Not a failure of the model. The incident stays pending for the next start.
      return;
    }
    log.warn("Incident {} was not classified: {}.", incidentId, failure.getMessage());
    classificationService.fail(incidentId, request);
    if (failure.kind() == Kind.DOWNLOAD_FAILED) {
      failWaiting();
    }
  }

  /** Without this, each one would try the same long download. */
  private void failWaiting() {
    for (UUID incidentId : classificationService.pendingIncidents()) {
      classificationService
          .pendingRequest(incidentId)
          .ifPresent(request -> classificationService.fail(incidentId, request));
    }
  }
}
