package com.triageai.incident;

import static com.triageai.incident.IncidentStatus.IN_PROGRESS;
import static com.triageai.incident.IncidentStatus.OPEN;
import static com.triageai.incident.IncidentStatus.RESOLVED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.triageai.user.AccountResponse;
import com.triageai.user.Role;
import com.triageai.user.UserService;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class IncidentServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-02T10:00:00Z");
  private static final Instant EARLIER = NOW.minusSeconds(3600);
  private static final UUID ID = UUID.randomUUID();
  private static final Caller REPORTER = new Caller(UUID.randomUUID(), Role.USER);
  private static final Caller AGENT = new Caller(UUID.randomUUID(), Role.AGENT);
  private static final long VERSION = 4;

  @Mock private IncidentRepository incidents;
  @Mock private UserService userService;
  @Mock private ApplicationEventPublisher events;

  private IncidentService service;

  @BeforeEach
  void setUp() {
    service = new IncidentService(incidents, userService, events, Clock.fixed(NOW, ZoneOffset.UTC));
    lenient().when(incidents.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    lenient()
        .when(userService.getAccount(REPORTER.accountId()))
        .thenReturn(
            new AccountResponse(REPORTER.accountId(), "ana@example.com", Role.USER, EARLIER));
  }

  @ParameterizedTest
  @CsvSource({"OPEN, IN_PROGRESS", "RESOLVED, IN_PROGRESS"})
  @DisplayName("AC-002-10: starting or reopening leaves no resolution date and keeps the text")
  void startsOrReopens(IncidentStatus from, IncidentStatus to) {
    IncidentEntity incident = stored(from);
    String resolution = incident.getResolution();

    IncidentResponse changed = service.changeStatus(AGENT, ID, to, null, VERSION);

    assertThat(changed.status()).isEqualTo(IN_PROGRESS);
    assertThat(changed.resolvedAt()).isNull();
    assertThat(changed.resolution()).isEqualTo(resolution);
    assertThat(changed.updatedAt()).isEqualTo(NOW);
  }

  @ParameterizedTest
  @EnumSource(
      value = IncidentStatus.class,
      names = {"OPEN", "IN_PROGRESS"})
  @DisplayName("AC-002-08: resolving keeps the resolution and the date")
  void resolves(IncidentStatus from) {
    stored(from);

    IncidentResponse resolved = service.changeStatus(AGENT, ID, RESOLVED, "Fixed", VERSION);

    assertThat(resolved.status()).isEqualTo(RESOLVED);
    assertThat(resolved.resolution()).isEqualTo("Fixed");
    assertThat(resolved.resolvedAt()).isEqualTo(NOW);
  }

  @ParameterizedTest
  @CsvSource({
    "OPEN, OPEN",
    "IN_PROGRESS, IN_PROGRESS",
    "IN_PROGRESS, OPEN",
    "RESOLVED, OPEN",
    "RESOLVED, RESOLVED"
  })
  void rejectsEveryOtherStatusChange(IncidentStatus from, IncidentStatus to) {
    IncidentEntity incident = stored(from);

    assertThatExceptionOfType(InvalidStatusChangeException.class)
        .isThrownBy(() -> service.changeStatus(AGENT, ID, to, "Text", VERSION));
    assertUnchanged(incident, from);
  }

  @ParameterizedTest
  @EnumSource(
      value = IncidentStatus.class,
      names = {"IN_PROGRESS", "RESOLVED"})
  @DisplayName("AC-002-07: a USER only edits while the incident is OPEN")
  void aUserOnlyEditsWhileOpen(IncidentStatus status) {
    IncidentEntity incident = stored(status);

    assertThatExceptionOfType(IncidentNotOpenException.class)
        .isThrownBy(() -> service.update(REPORTER, ID, "New", "New", VERSION));
    assertUnchanged(incident, status);
  }

  @ParameterizedTest
  @EnumSource(IncidentStatus.class)
  void anAgentEditsInAnyStatus(IncidentStatus status) {
    stored(status);

    IncidentResponse updated = service.update(AGENT, ID, "New", "New text", VERSION);

    assertThat(updated.title()).isEqualTo("New");
    assertThat(updated.description()).isEqualTo("New text");
    assertThat(updated.status()).isEqualTo(status);
    assertThat(updated.updatedAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("AC-002-13: correcting a resolution keeps the status and the date")
  void correctsAResolution() {
    stored(RESOLVED);

    IncidentResponse corrected = service.correctResolution(AGENT, ID, "Better", VERSION);

    assertThat(corrected.resolution()).isEqualTo("Better");
    assertThat(corrected.status()).isEqualTo(RESOLVED);
    assertThat(corrected.resolvedAt()).isEqualTo(EARLIER);
  }

  @Test
  void correctsTheResolutionOfAReopenedIncident() {
    stored(RESOLVED).start(EARLIER);

    IncidentResponse corrected = service.correctResolution(AGENT, ID, "Better", VERSION);

    assertThat(corrected.resolution()).isEqualTo("Better");
    assertThat(corrected.status()).isEqualTo(IN_PROGRESS);
  }

  @Test
  void thereIsNothingToCorrectBeforeResolving() {
    stored(OPEN);

    assertThatExceptionOfType(NoResolutionException.class)
        .isThrownBy(() -> service.correctResolution(AGENT, ID, "Text", VERSION));
  }

  @Test
  @DisplayName("AC-002-11: every change must be based on the current version")
  void everyChangeMustBeBasedOnTheCurrentVersion() {
    IncidentEntity incident = stored(RESOLVED);
    long old = VERSION - 1;

    assertThatExceptionOfType(OptimisticLockingFailureException.class)
        .isThrownBy(() -> service.update(AGENT, ID, "New", "New", old));
    assertThatExceptionOfType(OptimisticLockingFailureException.class)
        .isThrownBy(() -> service.changeStatus(AGENT, ID, IN_PROGRESS, null, old));
    assertThatExceptionOfType(OptimisticLockingFailureException.class)
        .isThrownBy(() -> service.correctResolution(AGENT, ID, "New", old));
    assertUnchanged(incident, RESOLVED);
  }

  @Test
  @DisplayName("AC-002-14: only AGENT and ADMIN get the reporter's email")
  void onlyAgentsGetTheReportersEmail() {
    stored(OPEN);

    assertThat(service.getIncident(AGENT, ID).reporterEmail()).isEqualTo("ana@example.com");
    assertThat(service.getIncident(REPORTER, ID).reporterEmail()).isNull();
  }

  @Test
  @DisplayName("AC-002-03: a USER does not see the incident of another person")
  void aUserDoesNotSeeTheIncidentOfAnotherPerson() {
    stored(OPEN);
    var stranger = new Caller(UUID.randomUUID(), Role.USER);

    assertThatExceptionOfType(IncidentNotFoundException.class)
        .isThrownBy(() -> service.getIncident(stranger, ID));
    assertThatExceptionOfType(IncidentNotFoundException.class)
        .isThrownBy(() -> service.update(stranger, ID, "New", "New", VERSION));
  }

  @Test
  void aNewTextIsPublished() {
    stored(IN_PROGRESS);

    service.update(AGENT, ID, "Title", "New text", VERSION);

    verify(events).publishEvent(new IncidentTextChanged(ID, IN_PROGRESS));
  }

  @Test
  void theSameTextIsNotPublished() {
    stored(OPEN);

    service.update(AGENT, ID, "Title", "Text", VERSION);
    service.changeStatus(AGENT, ID, RESOLVED, "Fixed", VERSION);

    verifyNoInteractions(events);
  }

  private IncidentEntity stored(IncidentStatus status) {
    var incident = new IncidentEntity(REPORTER.accountId(), "Title", "Text", EARLIER);
    switch (status) {
      case OPEN -> {}
      case IN_PROGRESS -> incident.start(EARLIER);
      case RESOLVED -> incident.resolve("Old resolution", EARLIER);
    }
    // Only the database sets it.
    ReflectionTestUtils.setField(incident, "version", VERSION);
    given(incidents.findById(ID)).willReturn(Optional.of(incident));
    return incident;
  }

  private static void assertUnchanged(IncidentEntity incident, IncidentStatus status) {
    assertThat(incident.getTitle()).isEqualTo("Title");
    assertThat(incident.getStatus()).isEqualTo(status);
    assertThat(incident.getUpdatedAt()).isEqualTo(EARLIER);
  }
}
