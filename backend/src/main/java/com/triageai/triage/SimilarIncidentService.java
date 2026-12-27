package com.triageai.triage;

import com.triageai.incident.IncidentNotFoundException;
import com.triageai.incident.IncidentService;
import com.triageai.incident.ResolvedIncident;
import com.triageai.triage.EmbeddingRepository.Neighbour;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds how similar incidents were solved. Only for AGENT and ADMIN, because the results show
 * incidents of other people: the caller of this service checks the role.
 */
@Service
@Profile(Profiles.SERVES)
public class SimilarIncidentService {

  /** How many incidents a search returns at most. */
  static final int LIMIT = 5;

  private final EmbeddingService embeddingService;
  private final EmbeddingRepository embeddings;
  private final EmbeddingWorker worker;
  private final EmbeddingPort model;
  private final IncidentService incidentService;
  private final SimilarityProperties properties;

  SimilarIncidentService(
      EmbeddingService embeddingService,
      EmbeddingRepository embeddings,
      EmbeddingWorker worker,
      EmbeddingPort model,
      IncidentService incidentService,
      SimilarityProperties properties) {
    this.embeddingService = embeddingService;
    this.embeddings = embeddings;
    this.worker = worker;
    this.model = model;
    this.incidentService = incidentService;
    this.properties = properties;
  }

  /**
   * Returns the resolved incidents whose similarity reaches the threshold, at most five and the
   * most similar first. Compares only vectors of the active model. If the text of the incident is
   * not prepared, the status says so and the list is empty.
   *
   * @throws IncidentNotFoundException if the incident does not exist
   */
  // One snapshot, so an incident reopened meanwhile does not leave a gap.
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public SimilarIncidentsResponse findSimilar(UUID incidentId) {
    // Before the vector: if it arrives in between, the incident is ready and not forgotten.
    boolean preparing = worker.isPreparing(incidentId);
    if (!embeddingService.isReady(incidentId)) {
      return SimilarIncidentsResponse.notReady(
          preparing ? SimilarStatus.PREPARING : SimilarStatus.NOT_PREPARED);
    }
    List<Neighbour> nearest = embeddings.nearest(incidentId, model.model(), LIMIT);
    List<Neighbour> similar =
        nearest.stream()
            .filter(neighbour -> neighbour.similarity() >= properties.threshold())
            .toList();
    return new SimilarIncidentsResponse(
        SimilarStatus.READY, nearest.isEmpty(), withDetails(similar));
  }

  /**
   * Prepares the text of the incident again, in the background. Does nothing if it is ready or
   * already waiting, so repeating the call is harmless.
   *
   * @throws IncidentNotFoundException if the incident does not exist
   */
  public void retry(UUID incidentId) {
    if (!embeddingService.isReady(incidentId)) {
      worker.requestOnce(incidentId);
    }
  }

  private List<SimilarIncidentResponse> withDetails(List<Neighbour> similar) {
    Map<UUID, ResolvedIncident> resolved =
        incidentService.resolvedIncidents(similar.stream().map(Neighbour::incidentId).toList());
    return similar.stream()
        .filter(neighbour -> resolved.containsKey(neighbour.incidentId()))
        .map(neighbour ->
            SimilarIncidentResponse.from(
                resolved.get(neighbour.incidentId()), neighbour.similarity()))
        .toList();
  }
}
