package com.triageai.triage;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Asks the embedding model for the vectors that are missing, and insists if it does not answer. */
@Component
class Embedder {

  private static final Logger log = LoggerFactory.getLogger(Embedder.class);

  private static final int GROUP = 8;
  private static final int GROUPS_BETWEEN_LOGS = 25;

  private final EmbeddingService embeddingService;
  private final EmbeddingPort model;
  private final SimilarityProperties properties;

  Embedder(
      EmbeddingService embeddingService, EmbeddingPort model, SimilarityProperties properties) {
    this.embeddingService = embeddingService;
    this.model = model;
    this.properties = properties;
  }

  /**
   * Prepares one incident, if it still needs it.
   *
   * @throws ModelFailureException if the model gives no answer after the last attempt
   */
  void prepare(UUID incidentId) {
    Optional<PreparedText> pending = embeddingService.pendingText(incidentId);
    if (pending.isEmpty()) {
      return;
    }
    float[] vector = vectors(List.of(pending.get().text())).getFirst();
    if (!embeddingService.store(pending.get(), vector)) {
      log.info("The text of incident {} changed meanwhile. Its vector was discarded.", incidentId);
    }
  }

  /**
   * Prepares every incident that is new, whose text changed or that another model prepared. Saves
   * them in small groups, so after a failure the next call continues where this one stopped.
   *
   * @return how many were prepared
   * @throws ModelFailureException if the model cannot be used
   */
  int prepareAll() {
    List<PreparedText> pending = embeddingService.pendingTexts();
    if (pending.isEmpty()) {
      return 0;
    }
    log.info("Getting the model {} ready. The first time, it is downloaded.", model.model());
    log.info("Preparing {} incidents for similarity search.", pending.size());
    for (int start = 0; start < pending.size(); start += GROUP) {
      int end = Math.min(start + GROUP, pending.size());
      prepareGroup(pending.subList(start, end));
      if (end % (GROUP * GROUPS_BETWEEN_LOGS) == 0) {
        log.info("{} of {} prepared.", end, pending.size());
      }
    }
    return pending.size();
  }

  /**
   * Returns one vector for each text, in the same order. Downloads the model if it is missing.
   *
   * @throws ModelFailureException if the model gives no answer after the last attempt
   */
  List<float[]> vectors(List<String> texts) {
    return Attempts.insist(
        properties.retryDelays(),
        () -> {
          model.prepareModel();
          return model.embed(texts);
        });
  }

  private void prepareGroup(List<PreparedText> group) {
    List<float[]> vectors = vectors(group.stream().map(PreparedText::text).toList());
    for (int i = 0; i < group.size(); i++) {
      embeddingService.store(group.get(i), vectors.get(i));
    }
  }
}
