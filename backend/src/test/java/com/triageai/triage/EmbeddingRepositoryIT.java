package com.triageai.triage;

import static com.triageai.support.Vectors.TARGET;
import static com.triageai.support.Vectors.similar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.triageai.support.Incidents;
import com.triageai.support.PostgresContainer;
import com.triageai.triage.EmbeddingRepository.Neighbour;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresContainer.class, EmbeddingRepository.class})
class EmbeddingRepositoryIT {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
  private static final String MODEL = "model";
  private static final String HASH = "a".repeat(64);

  @Autowired private EmbeddingRepository embeddings;
  @Autowired private JdbcClient jdbc;

  private Incidents rows;

  @BeforeEach
  void startEmpty() {
    // Rolled back after each test, so the incidents of other tests are safe.
    jdbc.sql("delete from incident").update();
    rows = new Incidents(jdbc);
  }

  @Test
  @DisplayName("AC-005-01, AC-005-02: the nearest first, up to the limit and without itself")
  void theNearestFirst() {
    UUID target = imported(TARGET);
    imported(similar(0.2));
    UUID second = imported(similar(0.8));
    UUID first = imported(similar(0.9));
    UUID third = imported(similar(0.7));

    List<Neighbour> nearest = embeddings.nearest(target, MODEL, 3);

    assertThat(nearest).extracting(Neighbour::incidentId).containsExactly(first, second, third);
    assertThat(nearest.getFirst().similarity()).isCloseTo(0.9, within(1e-6));
  }

  @Test
  void equalSimilaritiesHaveAFixedOrder() {
    UUID target = imported(TARGET);
    imported(similar(0.8));
    imported(similar(0.8));
    imported(similar(0.8));

    assertThat(embeddings.nearest(target, MODEL, 3))
        .extracting(neighbour -> neighbour.incidentId().toString())
        .isSorted();
  }

  @ParameterizedTest
  @ValueSource(strings = {"OPEN", "IN_PROGRESS"})
  @DisplayName("AC-005-03: only resolved incidents appear")
  void onlyResolvedOnesAppear(String status) {
    UUID target = imported(TARGET);
    UUID other = imported(similar(0.9));
    jdbc.sql("update incident set status = :status, resolved_at = null where id = :id")
        .param("status", status)
        .param("id", other)
        .update();

    assertThat(embeddings.nearest(target, MODEL, 5)).isEmpty();
  }

  @Test
  @DisplayName("AC-005-08: vectors of another model are ignored")
  void vectorsOfAnotherModelAreIgnored() {
    UUID target = imported(TARGET);
    UUID other = rows.imported("Other", NOW);
    embeddings.save(other, "another model", HASH, TARGET, NOW);

    assertThat(embeddings.nearest(target, MODEL, 5)).isEmpty();
    assertThat(embeddings.nearest(other, MODEL, 5)).isEmpty();
    assertThat(embeddings.hash(other, MODEL)).isEmpty();
    assertThat(embeddings.hash(target, MODEL)).contains(HASH);
  }

  @Test
  @DisplayName("AC-005-09: the evaluation searches only among the imported ones")
  void theEvaluationSearchesAmongTheImportedOnes() {
    UUID target = imported(TARGET);
    UUID other = imported(similar(0.6));
    UUID own = ofTheApplication();
    jdbc.sql(
            "update incident set status = 'RESOLVED', resolution = 'x', resolved_at = now()"
                + " where id = :id")
        .param("id", own)
        .update();
    embeddings.save(own, MODEL, HASH, similar(0.9), NOW);

    assertThat(ids(embeddings.nearest(target, MODEL, 5))).containsExactly(own, other);
    assertThat(ids(embeddings.nearestImported(target, MODEL, 5))).containsExactly(other);
    assertThat(ids(embeddings.nearestImported(TARGET, MODEL, 5))).containsExactly(target, other);
  }

  @Test
  @DisplayName("only the incidents of the application without a vector of the model are missing")
  void findsTheMissingOnes() {
    rows.imported("Imported", NOW);
    UUID without = ofTheApplication();
    UUID old = ofTheApplication();
    UUID ready = ofTheApplication();
    embeddings.save(old, "another model", HASH, TARGET, NOW);
    embeddings.save(ready, MODEL, HASH, TARGET, NOW);

    assertThat(embeddings.missing(MODEL)).containsExactlyInAnyOrder(without, old);
  }

  private UUID imported(float[] vector) {
    UUID id = rows.imported("Imported", NOW);
    embeddings.save(id, MODEL, HASH, vector, NOW);
    return id;
  }

  private UUID ofTheApplication() {
    UUID account = UUID.randomUUID();
    UUID id = UUID.randomUUID();
    jdbc.sql(
            """
            insert into app_user (id, email, password_hash, role, created_at, updated_at, version)
            values (:account, :email, 'x', 'USER', now(), now(), 0)
            """)
        .param("account", account)
        .param("email", account + "@example.com")
        .update();
    jdbc.sql(
            """
            insert into incident
              (id, source, reporter_id, title, description, status, created_at, updated_at, version)
            values (:id, 'APPLICATION', :account, 'Own', 'Text', 'OPEN', now(), now(), 0)
            """)
        .param("id", id)
        .param("account", account)
        .update();
    return id;
  }

  private static List<UUID> ids(List<Neighbour> neighbours) {
    return neighbours.stream().map(Neighbour::incidentId).toList();
  }
}
