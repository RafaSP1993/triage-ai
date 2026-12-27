package com.triageai.triage;

import com.triageai.incident.Caller;
import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentNotFoundException;
import com.triageai.incident.IncidentService;
import com.triageai.incident.IncidentStatus;
import com.triageai.incident.IncidentTextChanged;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the state of each classification, and decides which answers of the model are still valid.
 * Never calls the model.
 *
 * <p>Every change locks the incident before it reads the classification. That puts edits,
 * corrections and answers of the model in line, always in the same order.
 */
@Service
public class ClassificationService {

  private final ClassificationRepository classifications;
  private final IncidentService incidentService;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  ClassificationService(
      ClassificationRepository classifications,
      IncidentService incidentService,
      ApplicationEventPublisher events,
      Clock clock) {
    this.classifications = classifications;
    this.incidentService = incidentService;
    this.events = events;
    this.clock = clock;
  }

  /**
   * Returns the classification of an incident. Only AGENT and ADMIN get the proposal of the model.
   *
   * @throws IncidentNotFoundException if the incident does not exist or the caller may not see it
   * @throws ClassificationNotFoundException if the incident was imported
   */
  // One snapshot for both tables, so the status never contradicts the values.
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public ClassificationResponse getClassification(Caller caller, UUID incidentId) {
    return responseFor(caller, incidentId);
  }

  /**
   * Replaces the three values, whatever the status is. From then on no model changes them. The
   * proposal is kept. Only for AGENT and ADMIN: the caller of this method checks the role.
   *
   * @param version the version that the correction is based on
   * @throws IncidentNotFoundException if the incident does not exist
   * @throws ClassificationNotFoundException if the incident was imported
   * @throws OptimisticLockingFailureException if it changed after that version, for example because
   *     the model answered
   */
  @Transactional
  public ClassificationResponse correct(
      Caller caller, UUID incidentId, IncidentClassification values, long version) {
    ClassificationEntity classification = lockedClassification(incidentId);
    if (classification.getVersion() != version) {
      throw new OptimisticLockingFailureException("The classification has a newer version");
    }
    classification.correct(clock.instant());
    incidentService.classify(incidentId, values);
    return responseFor(caller, incidentId);
  }

  /**
   * Asks the model again after a failure. Of two calls at once, only the first works. Only for
   * AGENT and ADMIN: the caller of this method checks the role.
   *
   * @throws IncidentNotFoundException if the incident does not exist
   * @throws ClassificationNotFoundException if the incident was imported
   * @throws ClassificationNotFailedException if the last classification did not fail
   */
  @Transactional
  public ClassificationResponse retry(Caller caller, UUID incidentId) {
    ClassificationEntity classification = lockedClassification(incidentId);
    if (classification.getStatus() != ClassificationStatus.FAILED) {
      throw new ClassificationNotFailedException();
    }
    request(classification);
    return responseFor(caller, incidentId);
  }

  /**
   * Leaves the incident pending of a classification of its new text, in the transaction that saves
   * the text. Does nothing if a person corrected it. A resolved incident is only classified again
   * if it was still pending, because that answer would belong to the old text.
   */
  @EventListener
  @Transactional(propagation = Propagation.MANDATORY)
  void textChanged(IncidentTextChanged change) {
    ClassificationEntity classification =
        classifications
            .findById(change.incidentId())
            .orElseGet(() -> new ClassificationEntity(change.incidentId()));
    ClassificationStatus status = classification.getStatus();
    boolean settled =
        change.status() == IncidentStatus.RESOLVED && status != ClassificationStatus.PENDING;
    if (status == ClassificationStatus.CORRECTED || settled) {
      return;
    }
    request(classification);
    if (status == ClassificationStatus.COMPLETED) {
      incidentService.clearClassification(change.incidentId());
    }
  }

  /** Returns the incidents that wait for the model, the oldest first. */
  @Transactional(readOnly = true)
  List<UUID> pendingIncidents() {
    return classifications.findPending();
  }

  /**
   * Returns the number of the request that waits for an answer, or empty if none does. Read it
   * before the text: if the text changes in between, the number is old and the answer is discarded.
   */
  @Transactional(readOnly = true)
  Optional<Integer> pendingRequest(UUID incidentId) {
    return classifications
        .findById(incidentId)
        .filter(classification -> classification.getStatus() == ClassificationStatus.PENDING)
        .map(ClassificationEntity::getRequest);
  }

  /**
   * Stores the answer of the model, unless a person corrected the incident or its text changed
   * after the request.
   *
   * @return whether it was stored
   */
  @Transactional
  boolean complete(UUID incidentId, int request, Proposal proposal) {
    ClassificationEntity classification = lockedClassification(incidentId);
    if (!classification.isWaitingFor(request)) {
      return false;
    }
    classification.complete(proposal, clock.instant());
    incidentService.classify(incidentId, proposal.values());
    return true;
  }

  /**
   * Notes that the model gave no valid answer, unless that no longer matters.
   *
   * @return whether it was stored
   */
  @Transactional
  boolean fail(UUID incidentId, int request) {
    ClassificationEntity classification = lockedClassification(incidentId);
    if (!classification.isWaitingFor(request)) {
      return false;
    }
    classification.fail(clock.instant());
    return true;
  }

  private void request(ClassificationEntity classification) {
    classification.request(clock.instant());
    classifications.save(classification);
    events.publishEvent(new ClassificationRequested(classification.getIncidentId()));
  }

  private ClassificationEntity lockedClassification(UUID incidentId) {
    incidentService.lock(incidentId);
    return classification(incidentId);
  }

  private ClassificationEntity classification(UUID incidentId) {
    return classifications.findById(incidentId).orElseThrow(ClassificationNotFoundException::new);
  }

  private ClassificationResponse responseFor(Caller caller, UUID incidentId) {
    // The version of the answer is the one that the database is going to have.
    classifications.flush();
    return ClassificationResponse.from(
        classification(incidentId),
        incidentService.getIncident(caller, incidentId),
        caller.handlesEveryIncident());
  }
}
