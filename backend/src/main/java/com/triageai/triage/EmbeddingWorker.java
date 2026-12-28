package com.triageai.triage;

import com.triageai.incident.IncidentTextChanged;
import com.triageai.triage.ModelFailureException.Kind;
import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
 * Prepares incidents for similarity search in the background, one at a time. It has its own thread
 * because a classification takes much longer.
 *
 * <p>Only what is waiting now is in memory. After a restart, the missing vectors say what is left.
 */
@Component
@Profile(Profiles.SERVES)
class EmbeddingWorker {

  private static final Logger log = LoggerFactory.getLogger(EmbeddingWorker.class);

  private static final int SECONDS_TO_STOP = 5;

  private final EmbeddingService embeddingService;
  private final Embedder embedder;

  /** How many times each incident is waiting: an edit can come while its old text is prepared. */
  private final Map<UUID, Integer> waiting = new ConcurrentHashMap<>();

  private final ExecutorService thread =
      Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("embedding").factory());

  EmbeddingWorker(EmbeddingService embeddingService, Embedder embedder) {
    this.embeddingService = embeddingService;
    this.embedder = embedder;
  }

  @EventListener(ApplicationReadyEvent.class)
  void takeUpPending() {
    // All of them wait before the first one starts, so a failed download can stop the rest.
    List<UUID> missing =
        embeddingService.pendingIncidents().stream().filter(this::startWaiting).toList();
    missing.forEach(this::enqueue);
  }

  /** Runs after the commit, so the worker always finds what the request saved. */
  @TransactionalEventListener
  void textChanged(IncidentTextChanged change) {
    waiting.merge(change.incidentId(), 1, Integer::sum);
    enqueue(change.incidentId());
  }

  /** Prepares the incident, unless it is already waiting. */
  void requestOnce(UUID incidentId) {
    if (startWaiting(incidentId)) {
      enqueue(incidentId);
    }
  }

  /** Returns whether the incident is waiting or being prepared. */
  boolean isPreparing(UUID incidentId) {
    return waiting.containsKey(incidentId);
  }

  @PreDestroy
  void stop() throws InterruptedException {
    thread.shutdownNow();
    if (!thread.awaitTermination(SECONDS_TO_STOP, TimeUnit.SECONDS)) {
      log.warn("The model is still answering. Its incident is prepared at the next start.");
    }
  }

  /** Returns whether it was not waiting yet. */
  private boolean startWaiting(UUID incidentId) {
    return waiting.putIfAbsent(incidentId, 1) == null;
  }

  private void enqueue(UUID incidentId) {
    try {
      thread.execute(() -> process(incidentId));
    } catch (RejectedExecutionException e) {
      log.info("Incident {} is prepared for similarity search at the next start.", incidentId);
    }
  }

  private void process(UUID incidentId) {
    if (!isPreparing(incidentId)) {
      return;
    }
    try {
      embedder.prepare(incidentId);
    } catch (ModelFailureException e) {
      failed(incidentId, e);
    } catch (RuntimeException e) {
      // Only the type: the message could have the text.
      log.error("Incident {} was not prepared after {}.", incidentId, e.getClass().getName());
    } finally {
      waiting.computeIfPresent(incidentId, (id, times) -> times == 1 ? null : times - 1);
    }
  }

  private void failed(UUID incidentId, ModelFailureException failure) {
    if (failure.kind() == Kind.INTERRUPTED) {
      return;
    }
    log.warn(
        "Incident {} was not prepared for similarity search: {}.",
        incidentId,
        failure.getMessage());
    if (failure.kind() == Kind.DOWNLOAD_FAILED) {
      // Without this, each one would try the same long download.
      waiting.clear();
    }
  }
}
