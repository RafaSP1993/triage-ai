package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.triageai.incident.Caller;
import com.triageai.incident.IncidentResponse;
import com.triageai.incident.IncidentService;
import com.triageai.incident.IncidentSource;
import com.triageai.incident.IncidentStatus;
import com.triageai.incident.IncidentText;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** The minimum of cases is 2 here, and 1 in the configuration of the other tests. */
class SuggestionServiceTest {

  private static final UUID ID = UUID.randomUUID();

  private final SuggestionRepository suggestions = mock();
  private final SuggestionWorker worker = mock();
  private final SimilarIncidentService similarIncidentService = mock();
  private final IncidentService incidentService = mock();
  private final Caller caller = mock();
  private final SuggestionService service =
      new SuggestionService(
          suggestions,
          worker,
          similarIncidentService,
          incidentService,
          new SuggestionProperties(2, List.of(Duration.ZERO)),
          Clock.fixed(Instant.EPOCH, ZoneOffset.UTC));

  @BeforeEach
  void anOpenIncident() {
    IncidentResponse incident = mock();
    given(incident.status()).willReturn(IncidentStatus.OPEN);
    given(incidentService.getIncident(caller, ID)).willReturn(incident);
    given(incidentService.text(any()))
        .willAnswer(call -> new IncidentText(call.getArgument(0), "Title", "Text"));
    given(suggestions.start(any(), any(), any())).willReturn(true);
  }

  @Test
  @DisplayName("AC-006-03: one case fewer than the minimum is not enough")
  void oneCaseFewerIsNotEnough() {
    givenSimilar(UUID.randomUUID());

    service.request(caller, ID);

    verify(suggestions).start(ID, SuggestionStatus.NOT_ENOUGH_EVIDENCE, Instant.EPOCH);
    verifyNoInteractions(worker);
  }

  @Test
  @DisplayName("AC-006-01: exactly the minimum of cases goes to the model")
  void theMinimumIsEnough() {
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    givenSimilar(first, second);

    service.request(caller, ID);

    verify(suggestions).start(eq(ID), eq(SuggestionStatus.GENERATING), any());
    var request = ArgumentCaptor.forClass(SuggestionRequest.class);
    verify(worker).enqueue(request.capture());
    assertThat(request.getValue().cases())
        .extracting(solved -> solved.incident().id())
        .containsExactly(first, second);
  }

  private void givenSimilar(UUID... ids) {
    given(similarIncidentService.findSimilar(ID))
        .willReturn(
            new SimilarIncidentsResponse(
                SimilarStatus.READY,
                false,
                Stream.of(ids)
                    .map(id ->
                        new SimilarIncidentResponse(
                            id, "Case", IncidentSource.KAFKA_JIRA, null, 0.9, "Fixed", null, null))
                    .toList()));
  }
}
