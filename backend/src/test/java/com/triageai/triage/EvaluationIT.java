package com.triageai.triage;

import static com.triageai.support.FakeOllama.classifies;
import static com.triageai.support.FakeOllama.says;
import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.TriageAiApplication;
import com.triageai.support.FakeOllama;
import com.triageai.support.FakeServer;
import com.triageai.support.FakeServer.Answer;
import com.triageai.support.Incidents;
import com.triageai.support.PostgresContainer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

/** Runs the real command against its own database and an invented model. */
@ExtendWith(OutputCaptureExtension.class)
class EvaluationIT {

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
  @DisplayName("AC-004-11: reports the accuracy beside that of the most common value")
  void reportsTheAccuracy(CapturedOutput output) {
    importIncidents(104);
    // The imported ones are BUG, STREAMS and MAJOR.
    ollama.onChat(incident -> classifies("BUG", "TOOLS", "MAJOR"));
    var before = rows();

    assertThat(evaluate()).isZero();

    assertThat(output)
        .contains("Sending 4 incidents to ollama, model granite4.2:3b, instructions v1.")
        .contains("Incidents: 4")
        .contains("Type: 100.0% right. Always answering BUG: 100.0%")
        .contains("Component: 0.0% right. Always answering STREAMS: 100.0%")
        .contains("Answers that were not valid: 0")
        .doesNotContain("Imported description");
    assertThat(rows()).isEqualTo(before);
  }

  @Test
  @DisplayName("AC-004-11: the sample is always the same and leaves out the first 100")
  void theSampleIsAlwaysTheSame() {
    importIncidents(110);
    ollama.onChat(incident -> classifies("BUG", "TOOLS", "MAJOR"));

    evaluate("--triage.evaluation.limit=5");
    List<String> first = questions();
    evaluate("--triage.evaluation.limit=5");

    assertThat(first).hasSize(5);
    assertThat(questions()).hasSize(10).endsWith(first.toArray(String[]::new));
    List<String> reserved =
        jdbc.sql("select title from incident order by md5(jira_key) limit 100")
            .query(String.class)
            .list();
    assertThat(first)
        .allSatisfy(
            question -> assertThat(reserved).noneMatch(title -> question.contains(title + "\\n")));
  }

  @Test
  void anInvalidAnswerCountsAndDoesNotStop(CapturedOutput output) {
    importIncidents(102);
    ollama.onChat(incident -> says("It is a bug"));

    assertThat(evaluate()).isZero();

    assertThat(output).contains("Type: 0.0% right", "Answers that were not valid: 2");
  }

  @Test
  void stopsIfTheModelCannotBeUsed(CapturedOutput output) {
    importIncidents(102);
    ollama.onChat(incident -> Answer.status(401));

    assertThat(evaluate()).isEqualTo(1);

    assertThat(output)
        .contains("The evaluation stopped: the provider rejected the request.")
        .doesNotContain("% right");
    assertThat(questions()).hasSize(1);
  }

  @Test
  void needsImportedIncidents(CapturedOutput output) {
    importIncidents(100);

    assertThat(evaluate()).isEqualTo(1);

    assertThat(output).contains("There are not enough imported incidents. Run the import first.");
  }

  private void importIncidents(int count) {
    var incidents = new Incidents(jdbc);
    for (int i = 0; i < count; i++) {
      incidents.imported("Incident " + UUID.randomUUID(), Instant.EPOCH);
    }
  }

  private List<Map<String, Object>> rows() {
    return jdbc.sql("select * from incident order by id").query().listOfRows();
  }

  private List<String> questions() {
    return ollama.requests().stream()
        .filter(request -> request.path().equals("/api/chat"))
        .map(FakeServer.Request::body)
        .toList();
  }

  /** Returns the exit code. */
  private int evaluate(String... arguments) {
    List<String> all = new ArrayList<>(List.of(arguments));
    all.add("--spring.datasource.url=" + databaseUrl);
    all.add("--spring.datasource.username=" + PostgresContainer.username());
    all.add("--spring.datasource.password=" + PostgresContainer.password());
    all.add("--spring.ai.ollama.base-url=" + ollama.url());
    return SpringApplication.exit(
        new SpringApplicationBuilder(TriageAiApplication.class)
            .profiles(EvaluationCommand.PROFILE)
            .run(all.toArray(String[]::new)));
  }
}
