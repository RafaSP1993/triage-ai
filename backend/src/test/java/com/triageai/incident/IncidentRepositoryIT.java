package com.triageai.incident;

import static com.triageai.incident.IncidentSpecifications.matching;
import static com.triageai.incident.IncidentSpecifications.reportedBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.triageai.support.Incidents;
import com.triageai.support.PostgresContainer;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.simple.JdbcClient;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresContainer.class)
class IncidentRepositoryIT {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  @Autowired private IncidentRepository incidents;
  @Autowired private JdbcClient jdbc;

  private Incidents rows;
  private UUID reporter;

  @BeforeEach
  void startEmpty() {
    // Rolled back after each test, so the incidents of other tests are safe.
    jdbc.sql("delete from incident").update();
    rows = new Incidents(jdbc);
    reporter = account();
  }

  @Test
  @DisplayName("AC-002-04: each filter accepts any of its values")
  void eachFilterAcceptsAnyOfItsValues() {
    UUID bug = classified("BUG", "STREAMS", "MAJOR");
    UUID task = classified("TASK", "TOOLS", "MINOR");
    UUID unclassified = save("Unclassified", "Text");
    UUID imported = rows.imported("Imported", NOW);
    rows.classify(imported, "IMPROVEMENT", "OTHER", "TRIVIAL");

    assertThat(find(filter().type(IncidentType.BUG))).containsExactly(bug);
    assertThat(find(filter().type(IncidentType.BUG, IncidentType.TASK)))
        .containsExactlyInAnyOrder(bug, task);
    assertThat(find(filter().component(IncidentComponent.TOOLS))).containsExactly(task);
    assertThat(find(filter().priority(IncidentPriority.MINOR))).containsExactly(task);
    assertThat(find(filter().source(IncidentSource.KAFKA_JIRA))).containsExactly(imported);
    assertThat(find(filter().status(IncidentStatus.OPEN, IncidentStatus.IN_PROGRESS)))
        .containsExactlyInAnyOrder(bug, task, unclassified);
  }

  @Test
  @DisplayName("AC-002-04: every result meets all the filters")
  void everyResultMeetsAllTheFilters() {
    UUID match = classified("BUG", "STREAMS", "MAJOR");
    classified("TASK", "STREAMS", "MAJOR");
    classified("BUG", "TOOLS", "MAJOR");
    classified("BUG", "STREAMS", "MINOR");
    rows.imported("Classified incident", NOW);

    var filter =
        filter()
            .status(IncidentStatus.OPEN)
            .type(IncidentType.BUG)
            .component(IncidentComponent.STREAMS)
            .priority(IncidentPriority.MAJOR)
            .source(IncidentSource.APPLICATION)
            .text("classified");

    assertThat(find(filter)).containsExactly(match);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "NullPointer",
        "nullpointerEXCEPTION",
        "rebalance",
        "kafka.clients",
        "exception rebalance",
        "  rebalance \t null ",
        "ÁRBOL"
      })
  @DisplayName("AC-002-04: every word appears in the title or the description")
  void findsWordsInTheTitleOrTheDescription(String text) {
    UUID match =
        save("NullPointerException", "After a rebalance in org.apache.kafka.clients, árbol");
    save("Null", "Something else");

    assertThat(find(filter().text(text))).containsExactly(match);
  }

  @Test
  void doesNotFindAnIncidentThatLacksOneOfTheWords() {
    save("NullPointerException", "After a rebalance");

    assertThat(find(filter().text("rebalance timeout"))).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({"100%, 100% full, 1000 full", "a_b, a_b, acb", "c:\\logs, c:\\logs, c:logs"})
  void wildcardsMatchThemselves(String text, String matching, String other) {
    UUID match = save(matching, "Text");
    save(other, "Text");

    assertThat(find(filter().text(text))).containsExactly(match);
  }

  @Test
  void findsTheIncidentsOfOneReporter() {
    UUID own = save("Own", "Text");
    incidents.saveAndFlush(new IncidentEntity(account(), "Other", "Text", NOW));
    rows.imported("Imported", NOW);

    assertThat(ids(reportedBy(reporter))).containsExactly(own);
  }

  @ParameterizedTest
  @EnumSource(IncidentComponent.class)
  void theDatabaseAcceptsEveryComponent(IncidentComponent component) {
    UUID id = classified("BUG", component.name(), "MAJOR");

    assertThat(find(filter().component(component))).containsExactly(id);
  }

  @ParameterizedTest
  @CsvSource({
    "'source = ''EMAIL'', reporter_id = null', ck_incident_source",
    "reporter_id = null, ck_incident_reporter",
    "status = 'CLOSED', ck_incident_status",
    "type = 'EPIC', ck_incident_type",
    "component = 'CORE', ck_incident_component",
    "priority = 'HIGH', ck_incident_priority",
    "'status = ''RESOLVED'', resolved_at = now()', ck_incident_resolution",
    "'status = ''RESOLVED'', resolution = ''Fixed''', ck_incident_resolved_at",
    "resolved_at = now(), ck_incident_resolved_at",
    "'description = repeat(''a'', 32768)', ck_incident_description_length",
    "'resolution = repeat(''a'', 32768)', ck_incident_resolution_length",
    "reporter_id = gen_random_uuid(), fk_incident_reporter"
  })
  void theDatabaseRejectsValuesTheApplicationNeverWrites(String change, String constraint) {
    UUID id = save("Title", "Text");
    var update = jdbc.sql("update incident set " + change + " where id = :id").param("id", id);

    assertThatThrownBy(update::update)
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining(constraint + "\"");
  }

  private UUID classified(String type, String component, String priority) {
    UUID id = save("Classified incident", "Text");
    rows.classify(id, type, component, priority);
    return id;
  }

  private UUID save(String title, String description) {
    return incidents.saveAndFlush(new IncidentEntity(reporter, title, description, NOW)).getId();
  }

  private UUID account() {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            """
            insert into app_user (id, email, password_hash, role, created_at, updated_at, version)
            values (:id, :email, 'hash', 'USER', now(), now(), 0)
            """)
        .param("id", id)
        .param("email", id + "@example.com")
        .update();
    return id;
  }

  private List<UUID> find(FilterBuilder filter) {
    return ids(matching(filter.build()));
  }

  private List<UUID> ids(Specification<IncidentEntity> specification) {
    return incidents.findAll(specification).stream().map(IncidentEntity::getId).toList();
  }

  private static FilterBuilder filter() {
    return new FilterBuilder();
  }

  /** Names each filter, so a test only mentions the ones it uses. */
  private static class FilterBuilder {

    private List<IncidentStatus> status = List.of();
    private List<IncidentType> type = List.of();
    private List<IncidentComponent> component = List.of();
    private List<IncidentPriority> priority = List.of();
    private List<IncidentSource> source = List.of();
    private String text = "";

    FilterBuilder status(IncidentStatus... values) {
      status = List.of(values);
      return this;
    }

    FilterBuilder type(IncidentType... values) {
      type = List.of(values);
      return this;
    }

    FilterBuilder component(IncidentComponent... values) {
      component = List.of(values);
      return this;
    }

    FilterBuilder priority(IncidentPriority... values) {
      priority = List.of(values);
      return this;
    }

    FilterBuilder source(IncidentSource... values) {
      source = List.of(values);
      return this;
    }

    FilterBuilder text(String words) {
      text = words;
      return this;
    }

    IncidentFilter build() {
      return new IncidentFilter(status, type, component, priority, source, text);
    }
  }
}
