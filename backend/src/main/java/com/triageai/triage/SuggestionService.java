package com.triageai.triage;

import com.triageai.incident.Caller;
import com.triageai.incident.IncidentNotFoundException;
import com.triageai.incident.IncidentService;
import com.triageai.incident.IncidentStatus;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Suggests how to solve an incident from the similar ones that were solved. Only for AGENT and
 * ADMIN, because it uses incidents of other people: the caller of this service checks the role.
 *
 * <p>Never calls the model and never changes an incident.
 */
@Service
@Profile(Profiles.SERVES)
public class SuggestionService {

  private final SuggestionRepository suggestions;
  private final SuggestionWorker worker;
  private final SimilarIncidentService similarIncidentService;
  private final IncidentService incidentService;
  private final SuggestionProperties properties;
  private final Clock clock;

  SuggestionService(
      SuggestionRepository suggestions,
      SuggestionWorker worker,
      SimilarIncidentService similarIncidentService,
      IncidentService incidentService,
      SuggestionProperties properties,
      Clock clock) {
    this.suggestions = suggestions;
    this.worker = worker;
    this.similarIncidentService = similarIncidentService;
    this.incidentService = incidentService;
    this.properties = properties;
    this.clock = clock;
  }

  /**
   * Returns the status of the last request and the last valid suggestion.
   *
   * @throws IncidentNotFoundException if the incident does not exist
   */
  // One snapshot, so the status never contradicts the suggestion.
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public SuggestionResponse getSuggestion(UUID incidentId) {
    String currentHash = SuggestionRequest.hashOf(incidentService.text(incidentId));
    return new SuggestionResponse(
        suggestions.status(incidentId),
        suggestions
            .suggestion(incidentId)
            .map(stored ->
                new SuggestedSolutionResponse(
                    stored.statements(),
                    stored.provider(),
                    stored.model(),
                    stored.createdAt(),
                    !stored.textHash().equals(currentHash)))
            .orElse(null));
  }

  /**
   * Asks for a suggestion from the similar cases that the agent sees. The model answers later. With
   * too few cases it is not called, and the status says so at once.
   *
   * @throws IncidentNotFoundException if the incident does not exist
   * @throws IncidentResolvedException if it is already solved
   * @throws SearchNotReadyException if its similar cases cannot be searched yet
   * @throws SuggestionInProgressException if another request is being generated
   */
  public void request(Caller caller, UUID incidentId) {
    if (incidentService.getIncident(caller, incidentId).status() == IncidentStatus.RESOLVED) {
      throw new IncidentResolvedException();
    }
    SimilarIncidentsResponse similar = similarIncidentService.findSimilar(incidentId);
    if (similar.status() != SimilarStatus.READY) {
      throw new SearchNotReadyException();
    }
    boolean isEnough = similar.incidents().size() >= properties.minCases();
    List<SolvedCase> cases =
        similar.incidents().stream()
            .map(found -> new SolvedCase(incidentService.text(found.id()), found.resolution()))
            .toList();
    var request = new SuggestionRequest(incidentService.text(incidentId), cases);
    SuggestionStatus status =
        isEnough ? SuggestionStatus.GENERATING : SuggestionStatus.NOT_ENOUGH_EVIDENCE;
    if (!suggestions.start(incidentId, status, clock.instant())) {
      throw new SuggestionInProgressException();
    }
    if (isEnough) {
      worker.enqueue(request);
    }
  }
}
