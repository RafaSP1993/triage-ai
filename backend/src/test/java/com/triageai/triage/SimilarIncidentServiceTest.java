package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentService;
import com.triageai.incident.IncidentSource;
import com.triageai.incident.ResolvedIncident;
import com.triageai.triage.EmbeddingRepository.Neighbour;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SimilarIncidentServiceTest {

  private static final UUID ID = UUID.randomUUID();
  private static final UUID CLOSE = UUID.randomUUID();
  private static final UUID LIMIT = UUID.randomUUID();
  private static final UUID FAR = UUID.randomUUID();

  @Mock private EmbeddingService embeddingService;
  @Mock private EmbeddingRepository embeddings;
  @Mock private EmbeddingWorker worker;
  @Mock private EmbeddingPort model;
  @Mock private IncidentService incidentService;

  private SimilarIncidentService service;

  @BeforeEach
  void setUp() {
    given(model.model()).willReturn("model");
    service =
        new SimilarIncidentService(
            embeddingService,
            embeddings,
            worker,
            model,
            incidentService,
            new SimilarityProperties(0.65, List.of()));
  }

  @Test
  @DisplayName("AC-005-01: a case on the threshold appears and one just under it does not")
  void appliesTheThreshold() {
    finds(new Neighbour(CLOSE, 0.9), new Neighbour(LIMIT, 0.65), new Neighbour(FAR, 0.6499999));
    given(incidentService.resolvedIncidents(List.of(CLOSE, LIMIT)))
        .willReturn(Map.of(LIMIT, resolved(LIMIT), CLOSE, resolved(CLOSE)));

    SimilarIncidentsResponse found = service.findSimilar(ID);

    assertThat(found.status()).isEqualTo(SimilarStatus.READY);
    assertThat(found.nothingToCompare()).isFalse();
    assertThat(found.incidents())
        .extracting(SimilarIncidentResponse::id)
        .containsExactly(CLOSE, LIMIT);
    assertThat(found.incidents().getFirst().similarity()).isEqualTo(0.9);
  }

  @Test
  @DisplayName("AC-005-05: nothing similar is not the same as nothing to compare with")
  void tellsApartTheTwoEmptyLists() {
    finds(new Neighbour(FAR, 0.3));
    assertThat(service.findSimilar(ID))
        .isEqualTo(new SimilarIncidentsResponse(SimilarStatus.READY, false, List.of()));

    finds();
    assertThat(service.findSimilar(ID))
        .isEqualTo(new SimilarIncidentsResponse(SimilarStatus.READY, true, List.of()));
  }

  @Test
  @DisplayName("a case that is no longer resolved leaves no gap")
  void aCaseThatIsNoLongerResolvedIsLeftOut() {
    finds(new Neighbour(CLOSE, 0.9), new Neighbour(LIMIT, 0.8));
    given(incidentService.resolvedIncidents(any())).willReturn(Map.of(LIMIT, resolved(LIMIT)));

    assertThat(service.findSimilar(ID).incidents())
        .extracting(SimilarIncidentResponse::id)
        .containsExactly(LIMIT);
  }

  @Test
  @DisplayName("AC-005-06: without a vector it does not search, and says why")
  void doesNotSearchWithoutAVector() {
    assertThat(service.findSimilar(ID).status()).isEqualTo(SimilarStatus.NOT_PREPARED);

    given(worker.isPreparing(ID)).willReturn(true);
    assertThat(service.findSimilar(ID).status()).isEqualTo(SimilarStatus.PREPARING);

    verifyNoInteractions(embeddings);
  }

  @Test
  @DisplayName("AC-005-06: a retry only asks for what is missing")
  void aRetryOnlyAsksForWhatIsMissing() {
    given(embeddingService.isReady(ID)).willReturn(true);
    service.retry(ID);
    verify(worker, never()).requestOnce(any());

    given(embeddingService.isReady(ID)).willReturn(false);
    service.retry(ID);
    verify(worker).requestOnce(ID);
  }

  private void finds(Neighbour... neighbours) {
    given(embeddingService.isReady(ID)).willReturn(true);
    given(embeddings.nearest(any(), any(), anyInt())).willReturn(List.of(neighbours));
  }

  private static ResolvedIncident resolved(UUID id) {
    return new ResolvedIncident(
        id,
        "Title",
        IncidentSource.APPLICATION,
        IncidentComponent.STREAMS,
        "Resolution",
        null,
        null);
  }
}
