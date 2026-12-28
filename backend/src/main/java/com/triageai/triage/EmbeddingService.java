package com.triageai.triage;

import com.triageai.incident.IncidentNotFoundException;
import com.triageai.incident.IncidentService;
import com.triageai.incident.IncidentTextChanged;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the vectors of the incidents, and knows which ones are missing. Never calls the model.
 *
 * <p>An incident of the application never has the vector of an old text. An imported one can, from
 * the moment the import updates it until it prepares it again.
 */
@Service
public class EmbeddingService {

  private final EmbeddingRepository embeddings;
  private final IncidentService incidentService;
  private final EmbeddingPort model;
  private final Clock clock;

  EmbeddingService(
      EmbeddingRepository embeddings,
      IncidentService incidentService,
      EmbeddingPort model,
      Clock clock) {
    this.embeddings = embeddings;
    this.incidentService = incidentService;
    this.model = model;
    this.clock = clock;
  }

  /** Forgets the vector of the old text, in the transaction that saves the new one. */
  @EventListener
  @Transactional(propagation = Propagation.MANDATORY)
  void textChanged(IncidentTextChanged change) {
    embeddings.delete(change.incidentId());
  }

  /**
   * Returns whether the incident can be compared with others.
   *
   * @throws IncidentNotFoundException if it does not exist
   */
  @Transactional(readOnly = true)
  boolean isReady(UUID incidentId) {
    return pendingText(incidentId).isEmpty();
  }

  /**
   * Returns the text of the incident if the active model has to prepare it, or empty if its vector
   * is valid.
   *
   * @throws IncidentNotFoundException if it does not exist
   */
  @Transactional(readOnly = true)
  Optional<PreparedText> pendingText(UUID incidentId) {
    PreparedText text = PreparedText.from(incidentService.text(incidentId));
    Optional<String> prepared = embeddings.hash(incidentId, model.model());
    return prepared.filter(text.hash()::equals).isPresent() ? Optional.empty() : Optional.of(text);
  }

  /** Returns every text that the active model has to prepare, also of imported incidents. */
  @Transactional(readOnly = true)
  List<PreparedText> pendingTexts() {
    Map<UUID, String> prepared = embeddings.hashes(model.model());
    return incidentService.texts().stream()
        .map(PreparedText::from)
        .filter(text -> !text.hash().equals(prepared.get(text.incidentId())))
        .toList();
  }

  /** Returns the incidents of the application that wait for their vector, the oldest first. */
  @Transactional(readOnly = true)
  List<UUID> pendingIncidents() {
    return embeddings.missing(model.model());
  }

  /**
   * Stores the vector of a text, unless the incident has another one by now.
   *
   * @return whether it was stored
   */
  @Transactional
  boolean store(PreparedText text, float[] vector) {
    // An edit waits for this transaction, or this one sees the edit.
    incidentService.lock(text.incidentId());
    PreparedText current = PreparedText.from(incidentService.text(text.incidentId()));
    if (!current.hash().equals(text.hash())) {
      return false;
    }
    embeddings.save(text.incidentId(), model.model(), text.hash(), vector, clock.instant());
    return true;
  }
}
