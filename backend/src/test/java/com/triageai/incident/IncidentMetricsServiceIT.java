package com.triageai.incident;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.support.Incidents;
import com.triageai.support.PostgresContainer;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresContainer.class, IncidentMetricsRepository.class, IncidentMetricsService.class})
class IncidentMetricsServiceIT {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
  private static final MetricsScope APPLICATION =
      new MetricsScope(Set.of(IncidentSource.APPLICATION), null);

  @Autowired private IncidentMetricsService service;
  @Autowired private JdbcClient jdbc;

  private Incidents rows;

  @BeforeEach
  void startEmpty() {
    // Rolled back after each test, so the incidents of other tests are safe.
    jdbc.sql("delete from incident").update();
    rows = new Incidents(jdbc);
  }

  @Test
  @DisplayName("AC-007-01: every count matches the incidents, and each list adds up")
  void everyCountMatches() {
    unresolved("OPEN", "STREAMS", "MAJOR");
    unresolved("IN_PROGRESS", "STREAMS", "MINOR");
    unresolved("IN_PROGRESS", "OTHER", "MAJOR");
    rows.reported(NOW);
    UUID resolved = unresolved("OPEN", "STREAMS", "MAJOR");
    rows.changeStatus(resolved, "RESOLVED", NOW);

    IncidentMetrics metrics = service.measure(APPLICATION);

    assertThat(metrics.byStatus())
        .containsExactly(
            new StatusCountResponse(IncidentStatus.OPEN, 2),
            new StatusCountResponse(IncidentStatus.IN_PROGRESS, 2),
            new StatusCountResponse(IncidentStatus.RESOLVED, 1));
    assertThat(metrics.unresolvedByPriority())
        .containsExactly(
            new PriorityCountResponse(IncidentPriority.BLOCKER, 0),
            new PriorityCountResponse(IncidentPriority.CRITICAL, 0),
            new PriorityCountResponse(IncidentPriority.MAJOR, 2),
            new PriorityCountResponse(IncidentPriority.MINOR, 1),
            new PriorityCountResponse(IncidentPriority.TRIVIAL, 0),
            new PriorityCountResponse(null, 1));
    assertThat(metrics.unresolvedByComponent())
        .hasSize(IncidentComponent.values().length + 1)
        .contains(
            new ComponentCountResponse(IncidentComponent.STREAMS, 2),
            new ComponentCountResponse(IncidentComponent.OTHER, 1),
            new ComponentCountResponse(IncidentComponent.KRAFT, 0))
        .endsWith(new ComponentCountResponse(null, 1));
  }

  @Test
  @DisplayName("AC-007-02: only the sources of the scope count")
  void onlyTheSourcesOfTheScopeCount() {
    rows.reported(NOW);
    rows.imported("Imported", NOW);
    rows.imported("Imported", NOW);

    assertThat(total(APPLICATION)).isEqualTo(1);
    assertThat(total(new MetricsScope(Set.of(IncidentSource.KAFKA_JIRA), null))).isEqualTo(2);
    assertThat(total(new MetricsScope(Set.of(IncidentSource.values()), null))).isEqualTo(3);
  }

  @Test
  @DisplayName("AC-007-03: an incident of the first moment counts and an earlier one does not")
  void onlyIncidentsCreatedInTheRangeCount() {
    resolvedAfter(Duration.ofHours(1), NOW);
    resolvedAfter(Duration.ofHours(9), NOW.minusMillis(1));
    var scope = new MetricsScope(Set.of(IncidentSource.APPLICATION), NOW);

    assertThat(total(scope)).isEqualTo(1);
    assertThat(service.measure(scope).medianResolutionSeconds()).isEqualTo(3600);
  }

  @Test
  @DisplayName("AC-007-04: the median of an odd and of an even number of resolved incidents")
  void median() {
    resolvedAfter(Duration.ofSeconds(50), NOW);
    resolvedAfter(Duration.ofSeconds(10), NOW);
    resolvedAfter(Duration.ofSeconds(20), NOW);
    assertThat(medianOfAll()).isEqualTo(20);

    resolvedAfter(Duration.ofSeconds(40), NOW);
    assertThat(medianOfAll()).isEqualTo(30);
  }

  @Test
  @DisplayName("AC-007-04: a reopened incident leaves the median until it is resolved again")
  void aReopenedIncidentLeavesTheMedian() {
    UUID id = resolvedAfter(Duration.ofSeconds(10), NOW);
    rows.changeStatus(id, "IN_PROGRESS", null);
    assertThat(medianOfAll()).isNull();

    rows.changeStatus(id, "RESOLVED", NOW.plusSeconds(90));
    assertThat(medianOfAll()).isEqualTo(90);
  }

  @Test
  @DisplayName("without incidents there are zeros and no median")
  void withoutIncidents() {
    IncidentMetrics metrics = service.measure(APPLICATION);

    assertThat(metrics.byStatus()).hasSize(3).allMatch(item -> item.count() == 0);
    assertThat(metrics.unresolvedByPriority()).hasSize(6).allMatch(item -> item.count() == 0);
    assertThat(metrics.unresolvedByComponent()).hasSize(11).allMatch(item -> item.count() == 0);
    assertThat(metrics.medianResolutionSeconds()).isNull();
  }

  private UUID unresolved(String status, String component, String priority) {
    UUID id = rows.reported(NOW);
    rows.changeStatus(id, status, null);
    rows.classify(id, "BUG", component, priority);
    return id;
  }

  private UUID resolvedAfter(Duration time, Instant createdAt) {
    UUID id = rows.reported(createdAt);
    rows.changeStatus(id, "RESOLVED", createdAt.plus(time));
    return id;
  }

  private Long medianOfAll() {
    return service.measure(APPLICATION).medianResolutionSeconds();
  }

  private long total(MetricsScope scope) {
    return service.measure(scope).byStatus().stream().mapToLong(StatusCountResponse::count).sum();
  }
}
