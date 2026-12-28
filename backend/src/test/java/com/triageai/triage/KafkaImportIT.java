package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.TriageAiApplication;
import com.triageai.support.FakeOllama;
import com.triageai.support.FakeServer.Answer;
import com.triageai.support.KafkaSources;
import com.triageai.support.PostgresContainer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** The real command, from start to end, against invented servers and an empty database. */
@ExtendWith(OutputCaptureExtension.class)
class KafkaImportIT {

  private static final String ENOUGH = KafkaSources.ENOUGH;

  private final FakeOllama ollama = new FakeOllama();
  private KafkaSources kafka;
  private String databaseUrl;
  private JdbcClient jdbc;

  @BeforeEach
  void start(@TempDir Path folder) throws Exception {
    kafka = new KafkaSources(folder);
    databaseUrl = PostgresContainer.createEmptyDatabase();
    jdbc =
        JdbcClient.create(
            new DriverManagerDataSource(
                databaseUrl, PostgresContainer.username(), PostgresContainer.password()));
  }

  @AfterEach
  void stop() {
    kafka.close();
    ollama.close();
  }

  @Test
  @DisplayName("AC-003-01: imports resolved incidents with their key, up to the limit")
  void importsUpToTheLimit(CapturedOutput output) throws Exception {
    kafka.solvedIssue("KAFKA-1");
    kafka.issue("KAFKA-2"); // Skipped, so it does not count.
    kafka.solvedIssue("KAFKA-3");
    kafka.solvedIssue("KAFKA-4");
    ollama.forgetModels();

    assertThat(runImport("--triage.import.limit=2")).isZero();

    assertThat(incidents())
        .extracting(row -> row.get("jira_key"))
        .containsExactly("KAFKA-1", "KAFKA-3");
    assertThat(incidents().getFirst())
        .containsEntry("source", "KAFKA_JIRA")
        .containsEntry("status", "RESOLVED")
        .containsEntry("title", "Title of KAFKA-1")
        .containsEntry("resolution", "Solution of KAFKA-1 " + ENOUGH);
    assertThat(vectors()).hasSize(2);
    assertThat(ollama.paths()).contains("/api/pull");
    assertThat(output).contains("Read: 3", "Created: 2", "Prepared for similarity search: 2");
  }

  @Test
  @DisplayName("AC-003-02, AC-003-03: a second run only changes what changed in Jira")
  void aSecondRunOnlyChangesWhatChanged(CapturedOutput output) throws Exception {
    kafka.solvedIssue("KAFKA-1");
    kafka.solvedIssue("KAFKA-2");
    kafka.solvedIssue("KAFKA-3");
    runImport();
    var rows = incidents();
    var vectors = vectors();
    ollama.takeTexts();

    assertThat(runImport()).isZero();

    assertThat(output).contains("Unchanged: 3", "Prepared for similarity search: 0");
    assertThat(incidents()).isEqualTo(rows);
    assertThat(vectors()).isEqualTo(vectors);

    kafka.issue("KAFKA-1").put("summary", "New title");
    kafka.issue("KAFKA-2").put("priority", Map.of("name", "Minor"));
    runImport();

    assertThat(output).contains("Updated: 2", "Prepared for similarity search: 1");
    assertThat(incidents()).extracting(row -> row.get("title")).contains("New title").hasSize(3);
    assertThat(incidents().get(1)).containsEntry("priority", "MINOR");
    assertThat(incidents().get(2)).isEqualTo(rows.get(2));
    // Only the text decides what is prepared again.
    assertThat(ollama.takeTexts()).singleElement().asString().startsWith("New title\n");
    assertThat(vectors().get(1)).isEqualTo(vectors.get(1));
  }

  @Test
  @DisplayName("AC-003-04: after a failure of the model, the next run prepares only the rest")
  void continuesWhereItStopped(CapturedOutput output) throws Exception {
    for (int i = 1; i <= 20; i++) {
      kafka.solvedIssue("KAFKA-" + i);
    }
    ollama.failAfter(1);

    assertThat(runImport()).isEqualTo(1);

    assertThat(output)
        .contains("The import stopped. The model qwen3-embedding:0.6b in Ollama does not answer.")
        .contains("run the command again to continue");
    assertThat(incidents()).hasSize(20);
    List<String> prepared = new ArrayList<>(ollama.takeTexts());
    assertThat(prepared).hasSize(8);

    ollama.recover();
    assertThat(runImport()).isZero();

    List<String> rest = ollama.takeTexts();
    assertThat(rest).hasSize(12).doesNotContainAnyElementsOf(prepared);
    assertThat(vectors()).hasSize(20);
  }

  @Test
  void keepsWhatItSavedWhenJiraStops(CapturedOutput output) throws Exception {
    kafka.solvedIssue("KAFKA-1");
    kafka.solvedIssue("KAFKA-2");
    Answer busy = Answer.status(503);
    kafka.failNextAfter(1, busy, busy, busy, busy);

    assertThat(runImport("--triage.import.page-size=1")).isEqualTo(1);

    assertThat(output).contains("The Jira of Apache did not answer after 4 attempts.");
    assertThat(incidents()).hasSize(1);
  }

  @Test
  @DisplayName("AC-003-05: people are neither stored nor logged")
  void peopleAreNeitherStoredNorLogged(CapturedOutput output) throws Exception {
    var fields = kafka.issue("KAFKA-1");
    fields.put("reporter", Map.of("displayName", "Rita Reporter", "name", "rita"));
    fields.put("assignee", Map.of("displayName", "Aldo Assignee"));
    fields.put("description", "Seen by [~rita], write to rita@example.com. " + ENOUGH);
    kafka.commit(
        "KAFKA-1: Fix\n\n" + ENOUGH + "\n\nReviewers: Ana Pérez <ana@example.com>,\n Luis Gil");
    // Malformed, so it is mentioned in the log.
    kafka.solvedIssue("KAFKA-2").put("priority", Map.of("name", "Rita Reporter"));

    runImport("--logging.level.com.triageai=DEBUG");

    assertThat(incidents()).hasSize(1);
    for (String person : List.of("rita", "Rita", "Aldo", "Ana", "Luis", "Zoe", "example.com")) {
      assertThat(incidents().toString()).doesNotContain(person);
      assertThat(output).doesNotContain(person);
    }
    assertThat(output).contains("KAFKA-2 was not imported. The field priority is missing");
  }

  @Test
  @DisplayName("AC-003-08: skips and counts each reason, and a bad incident does not stop the rest")
  void skipsAndCounts(CapturedOutput output) throws Exception {
    String short99 = "x".repeat(99);
    kafka.issue("KAFKA-1");
    kafka.commit("Revert \"KAFKA-2: Fix\"\n\n" + ENOUGH);
    kafka.issue("KAFKA-2");
    kafka.solvedIssue("KAFKA-3").put("description", short99);
    kafka.commit("KAFKA-4: Fix\n\n" + short99);
    kafka.issue("KAFKA-4");
    kafka.commit("KAFKA-5: Fix\n\n" + ENOUGH);
    kafka.issue("KAFKA-5").put("description", ENOUGH);
    kafka.solvedIssue("KAFKA-6").put("created", "yesterday");
    kafka.solvedIssue("KAFKA-7").put("description", "\u0000" + ENOUGH);
    kafka.solvedIssue("KAFKA-8");

    assertThat(runImport()).isZero();

    assertThat(incidents())
        .extracting(row -> row.get("jira_key"))
        .containsExactly("KAFKA-5", "KAFKA-8");
    assertThat(output)
        .contains("Read: 8", "Created: 2", "Failed: 2")
        .contains("no commit names them: 2")
        .contains("description under 100 characters: 1")
        .contains("solution under 100 characters: 1");
  }

  @Test
  @DisplayName("AC-003-09: incidents of the application stay as they were")
  void incidentsOfTheApplicationStay() throws Exception {
    kafka.solvedIssue("KAFKA-1");
    runImport(); // Creates the tables.
    jdbc.sql(
            """
            insert into app_user (id, email, password_hash, role, created_at, updated_at, version)
            values
              ('00000000-0000-0000-0000-000000000001', 'ana@example.com', 'x', 'USER', now(), now(), 0);
            insert into incident
              (id, source, reporter_id, title, description, status, created_at, updated_at, version)
            values
              ('00000000-0000-0000-0000-000000000002', 'APPLICATION',
               '00000000-0000-0000-0000-000000000001', 'KAFKA-1', 'Text', 'OPEN', now(), now(), 0)
            """)
        .update();
    String own = "select * from incident where source = 'APPLICATION'";
    var before = jdbc.sql(own).query().singleRow();
    kafka.issue("KAFKA-1").put("summary", "Changed");

    runImport();

    assertThat(jdbc.sql(own).query().singleRow()).isEqualTo(before);
    // The command also prepares them, for example after a change of model.
    assertThat(ollama.takeTexts()).contains("KAFKA-1\nText");
    assertThat(vectors()).hasSize(2);
  }

  /** Returns the exit code. */
  private int runImport(String... arguments) {
    List<String> all = new ArrayList<>(List.of(arguments));
    all.add("--spring.datasource.url=" + databaseUrl);
    all.add("--spring.datasource.username=" + PostgresContainer.username());
    all.add("--spring.datasource.password=" + PostgresContainer.password());
    all.add("--spring.ai.ollama.base-url=" + ollama.url());
    all.add("--triage.import.jira-url=" + kafka.jiraUrl());
    all.add("--triage.import.git-url=" + kafka.gitUrl());
    all.add("--triage.import.retry-delay=1ms");
    all.add("--triage.similarity.retry-delays=1ms,1ms");
    return SpringApplication.exit(
        new SpringApplicationBuilder(TriageAiApplication.class)
            .profiles(KafkaImportCommand.PROFILE)
            .run(all.toArray(String[]::new)));
  }

  private List<Map<String, Object>> incidents() {
    return jdbc.sql("select * from incident where source = 'KAFKA_JIRA' order by jira_key")
        .query()
        .listOfRows();
  }

  private List<Map<String, Object>> vectors() {
    return jdbc.sql(
            """
            select i.jira_key, e.model, e.text_hash, e.embedding::text, e.created_at
            from incident_embedding e join incident i on i.id = e.incident_id
            order by i.jira_key
            """)
        .query()
        .listOfRows();
  }
}
