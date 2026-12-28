package com.triageai.triage;

import static com.triageai.support.Vectors.similar;
import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.TriageAiApplication;
import com.triageai.support.FakeOllama;
import com.triageai.support.Incidents;
import com.triageai.support.PostgresContainer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Runs the real command, with its real list of links, against its own database. */
@ExtendWith(OutputCaptureExtension.class)
class SearchEvaluationIT {

  /** The first pair of the list. */
  private static final String FIRST = "KAFKA-3514";

  private static final String SECOND = "KAFKA-5144";

  private final FakeOllama ollama = new FakeOllama();
  private String databaseUrl;
  private JdbcClient jdbc;

  @BeforeEach
  void createDatabase() {
    databaseUrl = PostgresContainer.createEmptyDatabase();
    var database =
        new DriverManagerDataSource(
            databaseUrl, PostgresContainer.username(), PostgresContainer.password());
    Flyway.configure().dataSource(database).load().migrate();
    jdbc = JdbcClient.create(database);
  }

  @AfterEach
  void close() {
    ollama.close();
  }

  @Test
  @DisplayName("AC-005-09: reports recall@5 and the threshold, with no provider or key")
  void reportsRecallAndThreshold(CapturedOutput output) {
    prepared(FIRST, 1);
    prepared(SECOND, 0.9);
    prepared("KAFKA-1", 0.3);

    assertThat(evaluate("--triage.chat.provider=openai")).isZero();

    assertThat(output)
        .contains("Searching from 3 incidents, model qwen3-embedding:0.6b.")
        .contains("linked to another one in Jira: 2. Links left out, not imported: 135")
        .contains("recall@5 without a threshold: 100.0%")
        .contains("Threshold 0.65: recall@5 100.0%, unrelated texts with results 0 of 40")
        .contains("without results: 0.50. Configured: 0.65");
    assertThat(ollama.takeTexts()).hasSize(40);
    assertThat(ollama.paths()).doesNotContain("/api/chat");
  }

  @Test
  void stopsIfTheModelCannotBeUsed(CapturedOutput output) {
    prepared(FIRST, 1);
    prepared(SECOND, 0.9);
    ollama.failAfter(0);

    assertThat(evaluate()).isEqualTo(1);

    assertThat(output)
        .contains("The evaluation stopped: the model did not answer.")
        .doesNotContain("recall@5");
  }

  @Test
  void needsImportedIncidents(CapturedOutput output) {
    prepared(FIRST, 1);

    assertThat(evaluate()).isEqualTo(1);

    assertThat(output).contains("There are not enough imported incidents. Run the import first.");
  }

  private void prepared(String key, double similarity) {
    var id = new Incidents(jdbc).imported("Imported", Instant.EPOCH);
    jdbc.sql("update incident set jira_key = :key where id = :id")
        .param("key", key)
        .param("id", id)
        .update();
    new EmbeddingRepository(jdbc)
        .save(id, FakeOllama.MODEL, "hash", similar(similarity), Instant.EPOCH);
  }

  /** Returns the exit code. */
  private int evaluate(String... arguments) {
    var all = new ArrayList<>(List.of(arguments));
    all.add("--spring.datasource.url=" + databaseUrl);
    all.add("--spring.datasource.username=" + PostgresContainer.username());
    all.add("--spring.datasource.password=" + PostgresContainer.password());
    all.add("--spring.ai.ollama.base-url=" + ollama.url());
    all.add("--triage.similarity.retry-delays=1ms,1ms");
    return SpringApplication.exit(
        new SpringApplicationBuilder(TriageAiApplication.class)
            .profiles(SearchEvaluationCommand.PROFILE)
            .run(all.toArray(String[]::new)));
  }
}
