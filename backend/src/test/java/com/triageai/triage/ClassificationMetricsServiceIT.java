package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.incident.IncidentSource;
import com.triageai.incident.MetricsScope;
import com.triageai.support.Incidents;
import com.triageai.support.PostgresContainer;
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
@Import({
  PostgresContainer.class,
  ClassificationMetricsRepository.class,
  ClassificationMetricsService.class
})
class ClassificationMetricsServiceIT {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
  private static final MetricsScope APPLICATION =
      new MetricsScope(Set.of(IncidentSource.APPLICATION), null);

  @Autowired private ClassificationMetricsService service;
  @Autowired private JdbcClient jdbc;

  private Incidents rows;

  @BeforeEach
  void startEmpty() {
    // Rolled back after each test, so the incidents of other tests are safe.
    jdbc.sql("delete from incident").update();
    rows = new Incidents(jdbc);
  }

  @Test
  @DisplayName("AC-007-05: of 10 proposals, agents changed the priority of 2")
  void countsTheCorrectionsOfEachField() {
    for (int i = 0; i < 7; i++) {
      proposed("COMPLETED", "MAJOR", NOW);
    }
    proposed("CORRECTED", "MINOR", NOW);
    proposed("CORRECTED", "TRIVIAL", NOW);
    // The agent saved the same values.
    proposed("CORRECTED", "MAJOR", NOW);

    assertThat(service.measure(APPLICATION))
        .contains(new ClassificationMetricsResponse(0, 0, 10, 0, 0, 2));
  }

  @Test
  @DisplayName("AC-007-05: each field is compared with its own proposal")
  void comparesEachField() {
    UUID type = proposed("CORRECTED", "MAJOR", NOW);
    rows.classify(type, "TASK", "STREAMS", "MAJOR");
    UUID component = proposed("CORRECTED", "MAJOR", NOW);
    rows.classify(component, "TASK", "OTHER", "MAJOR");

    assertThat(service.measure(APPLICATION))
        .contains(new ClassificationMetricsResponse(0, 0, 2, 2, 1, 0));
  }

  @Test
  @DisplayName("pending, failed and filled in by hand are not proposals")
  void onlyFinishedProposalsCount() {
    withoutProposal("PENDING");
    // Its text changed, so the old proposal is no longer valid.
    proposed("PENDING", "MINOR", NOW);
    withoutProposal("FAILED");
    rows.classify(withoutProposal("CORRECTED"), "BUG", "STREAMS", "MAJOR");

    assertThat(service.measure(APPLICATION))
        .contains(new ClassificationMetricsResponse(2, 1, 0, 0, 0, 0));
  }

  @Test
  @DisplayName("AC-007-03: only the incidents created in the range count")
  void onlyIncidentsCreatedInTheRangeCount() {
    proposed("COMPLETED", "MAJOR", NOW);
    proposed("CORRECTED", "MINOR", NOW.minusMillis(1));

    assertThat(service.measure(new MetricsScope(Set.of(IncidentSource.APPLICATION), NOW)))
        .contains(new ClassificationMetricsResponse(0, 0, 1, 0, 0, 0));
  }

  @Test
  @DisplayName("AC-007-02: imported incidents have no classification to measure")
  void importedIncidentsHaveNone() {
    rows.imported("Imported", NOW);
    proposed("COMPLETED", "MAJOR", NOW);

    assertThat(service.measure(new MetricsScope(Set.of(IncidentSource.KAFKA_JIRA), null)))
        .isEmpty();
    assertThat(service.measure(new MetricsScope(Set.of(IncidentSource.values()), null)))
        .contains(new ClassificationMetricsResponse(0, 0, 1, 0, 0, 0));
  }

  /** The model proposed BUG, STREAMS and MAJOR. Only the current priority can be another one. */
  private UUID proposed(String status, String priority, Instant createdAt) {
    UUID id = rows.reported(createdAt);
    rows.classify(id, "BUG", "STREAMS", priority);
    jdbc.sql(
            """
            insert into incident_classification
              (incident_id, status, request, proposed_type, proposed_component, proposed_priority,
               provider, model, prompt_version, proposed_at, updated_at, version)
            values (:id, :status, 1, 'BUG', 'STREAMS', 'MAJOR', 'ollama', 'model', 'v1', now(),
              now(), 0)
            """)
        .param("id", id)
        .param("status", status)
        .update();
    return id;
  }

  private UUID withoutProposal(String status) {
    UUID id = rows.reported(NOW);
    jdbc.sql(
            """
            insert into incident_classification (incident_id, status, request, updated_at, version)
            values (:id, :status, 1, now(), 0)
            """)
        .param("id", id)
        .param("status", status)
        .update();
    return id;
  }
}
