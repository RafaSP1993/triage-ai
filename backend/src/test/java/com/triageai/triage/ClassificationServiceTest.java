package com.triageai.triage;

import static com.triageai.triage.ClassificationStatus.COMPLETED;
import static com.triageai.triage.ClassificationStatus.CORRECTED;
import static com.triageai.triage.ClassificationStatus.FAILED;
import static com.triageai.triage.ClassificationStatus.PENDING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.triageai.incident.Caller;
import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentService;
import com.triageai.incident.IncidentStatus;
import com.triageai.incident.IncidentTextChanged;
import com.triageai.incident.IncidentType;
import com.triageai.user.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class ClassificationServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-02T10:00:00Z");
  private static final Instant EARLIER = NOW.minusSeconds(60);
  private static final UUID ID = UUID.randomUUID();
  private static final Caller AGENT = new Caller(UUID.randomUUID(), Role.AGENT);
  private static final Proposal PROPOSAL =
      new Proposal(
          new IncidentClassification(
              IncidentType.BUG, IncidentComponent.STREAMS, IncidentPriority.MAJOR),
          "ollama",
          "model",
          "v1");

  @Mock private ClassificationRepository classifications;
  @Mock private IncidentService incidentService;
  @Mock private ApplicationEventPublisher events;

  private ClassificationService service;

  @BeforeEach
  void setUp() {
    service =
        new ClassificationService(
            classifications, incidentService, events, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  @DisplayName("AC-004-01: a new incident is left pending and asks for its classification")
  void aNewIncidentIsPending() {
    given(classifications.findById(ID)).willReturn(Optional.empty());
    var saved = ArgumentCaptor.forClass(ClassificationEntity.class);

    service.textChanged(new IncidentTextChanged(ID, IncidentStatus.OPEN));

    verify(classifications).save(saved.capture());
    assertThat(saved.getValue().getStatus()).isEqualTo(PENDING);
    assertThat(saved.getValue().getRequest()).isEqualTo(1);
    verify(events).publishEvent(new ClassificationRequested(ID));
  }

  @ParameterizedTest
  @CsvSource({
    "OPEN, COMPLETED",
    "OPEN, FAILED",
    "IN_PROGRESS, PENDING",
    "IN_PROGRESS, COMPLETED",
    "RESOLVED, PENDING"
  })
  @DisplayName("AC-004-08: a new text needs a new answer")
  void aNewTextNeedsANewAnswer(IncidentStatus incident, ClassificationStatus status) {
    ClassificationEntity classification = stored(status);

    service.textChanged(new IncidentTextChanged(ID, incident));

    assertThat(classification.getStatus()).isEqualTo(PENDING);
    assertThat(classification.isWaitingFor(1)).isFalse();
    assertThat(classification.isWaitingFor(2)).isTrue();
    verify(events).publishEvent(new ClassificationRequested(ID));
  }

  @ParameterizedTest
  @CsvSource({"OPEN, CORRECTED", "RESOLVED, CORRECTED", "RESOLVED, COMPLETED", "RESOLVED, FAILED"})
  @DisplayName("AC-004-07: a corrected or resolved incident keeps its values after an edit")
  void someIncidentsKeepTheirValues(IncidentStatus incident, ClassificationStatus status) {
    ClassificationEntity classification = stored(status);

    service.textChanged(new IncidentTextChanged(ID, incident));

    assertThat(classification.getStatus()).isEqualTo(status);
    verifyNoInteractions(events, incidentService);
  }

  @ParameterizedTest
  @EnumSource(
      value = ClassificationStatus.class,
      names = {"COMPLETED", "FAILED", "CORRECTED"})
  @DisplayName("AC-004-07: an answer or a failure that nobody waits for is discarded")
  void discardsLateAnswers(ClassificationStatus status) {
    ClassificationEntity classification = stored(status);

    assertThat(service.complete(ID, 1, PROPOSAL)).isFalse();
    assertThat(service.fail(ID, 1)).isFalse();

    assertThat(classification.getStatus()).isEqualTo(status);
    verify(incidentService, never()).classify(any(), any());
  }

  @Test
  @DisplayName("AC-004-08: the answer to the old text is discarded")
  void discardsTheAnswerToTheOldText() {
    ClassificationEntity classification = stored(PENDING);
    classification.request(EARLIER);

    assertThat(service.complete(ID, 1, PROPOSAL)).isFalse();
    assertThat(service.fail(ID, 1)).isFalse();
    assertThat(service.complete(ID, 2, PROPOSAL)).isTrue();

    assertThat(classification.getStatus()).isEqualTo(COMPLETED);
    verify(incidentService).classify(ID, PROPOSAL.values());
  }

  @ParameterizedTest
  @EnumSource(
      value = ClassificationStatus.class,
      names = {"PENDING", "COMPLETED", "CORRECTED"})
  @DisplayName("AC-004-05: only a failed classification can be tried again")
  void onlyAFailedOneCanBeRetried(ClassificationStatus status) {
    stored(status);

    assertThatExceptionOfType(ClassificationNotFailedException.class)
        .isThrownBy(() -> service.retry(AGENT, ID));
    verifyNoInteractions(events);
  }

  @Test
  void onlyAPendingOneHasARequest() {
    stored(PENDING);
    assertThat(service.pendingRequest(ID)).contains(1);

    stored(FAILED);
    assertThat(service.pendingRequest(ID)).isEmpty();
  }

  private ClassificationEntity stored(ClassificationStatus status) {
    var classification = new ClassificationEntity(ID);
    classification.request(EARLIER);
    switch (status) {
      case PENDING -> {}
      case COMPLETED -> classification.complete(PROPOSAL, EARLIER);
      case FAILED -> classification.fail(EARLIER);
      case CORRECTED -> classification.correct(EARLIER);
    }
    given(classifications.findById(ID)).willReturn(Optional.of(classification));
    return classification;
  }
}
