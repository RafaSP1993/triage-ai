package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.triageai.TriageAiApplication;
import com.triageai.support.FakeOllama;
import com.triageai.support.Incidents;
import com.triageai.support.PostgresContainer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Starts and stops the whole application, each test with its own database and local model. */
class EmbeddingStartIT {

  private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000011");
  private static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000012");

  private final FakeOllama ollama = new FakeOllama();
  private String databaseUrl;
  private JdbcClient jdbc;

  /** Leaves two incidents without a vector, as from the version before the search existed. */
  @BeforeEach
  void createOldIncidents() {
    databaseUrl = PostgresContainer.createEmptyDatabase();
    var database =
        new DriverManagerDataSource(
            databaseUrl, PostgresContainer.username(), PostgresContainer.password());
    Flyway.configure().dataSource(database).load().migrate();
    jdbc = JdbcClient.create(database);
    jdbc.sql(
            """
            insert into app_user (id, email, password_hash, role, created_at, updated_at, version)
            values
              ('00000000-0000-0000-0000-000000000001', 'ana@example.com', 'x', 'USER', now(), now(), 0);
            insert into incident
              (id, source, reporter_id, title, description, status, created_at, updated_at, version)
            values
              ('00000000-0000-0000-0000-000000000011', 'APPLICATION',
               '00000000-0000-0000-0000-000000000001', 'First', 'Text', 'OPEN',
               '2026-01-01', now(), 0),
              ('00000000-0000-0000-0000-000000000012', 'APPLICATION',
               '00000000-0000-0000-0000-000000000001', 'Second', 'Text', 'OPEN',
               '2026-01-02', now(), 0);
            """)
        .update();
    // The import takes care of this one.
    new Incidents(jdbc).imported("Imported", Instant.EPOCH);
  }

  @AfterEach
  void close() {
    ollama.close();
  }

  @Test
  @DisplayName("AC-005-06: what was waiting when the application stopped is prepared later")
  void takesUpTheMissingOnes() {
    var asked = new CountDownLatch(1);
    var stopped = new CountDownLatch(1);
    ollama.onEmbed(text -> {
      asked.countDown();
      await().until(() -> stopped.getCount() == 0);
      return new float[] {1};
    });
    try (var application = start()) {
      await().until(() -> asked.getCount() == 0);
    }
    stopped.countDown();
    assertThat(prepared()).isEmpty();

    ollama.embedAnything();
    ollama.forgetModels();
    try (var application = start()) {
      await().until(() -> prepared().equals(List.of(FIRST, SECOND)));
    }
    // The local model was missing, so it was downloaded first, and only once.
    assertThat(downloads()).isEqualTo(1);
  }

  @Test
  @DisplayName("AC-005-06: a failed download is not repeated for everyone who waited")
  void aFailedDownloadIsNotRepeated() {
    ollama.forgetModels();
    ollama.failDownloads();

    try (var application = start("--logging.level.org.springframework.ai=off")) {
      var worker = application.getBean(EmbeddingWorker.class);
      await()
          .atMost(Duration.ofSeconds(30))
          .until(() -> !worker.isPreparing(FIRST) && !worker.isPreparing(SECOND));
      assertThat(prepared()).isEmpty();
    }
    // Spring AI tries one download twice. With one for each incident there would be four.
    assertThat(downloads()).isEqualTo(2);
  }

  private long downloads() {
    return ollama.requests().stream()
        .filter(request -> request.path().equals("/api/pull"))
        .filter(request -> request.body().contains(FakeOllama.MODEL))
        .count();
  }

  private List<UUID> prepared() {
    return jdbc.sql("select incident_id from incident_embedding order by incident_id")
        .query(UUID.class)
        .list();
  }

  private ConfigurableApplicationContext start(String... arguments) {
    var all = new ArrayList<>(List.of(arguments));
    all.add("--server.port=0");
    all.add("--spring.datasource.url=" + databaseUrl);
    all.add("--spring.datasource.username=" + PostgresContainer.username());
    all.add("--spring.datasource.password=" + PostgresContainer.password());
    all.add("--spring.ai.ollama.base-url=" + ollama.url());
    return new SpringApplicationBuilder(TriageAiApplication.class).run(all.toArray(String[]::new));
  }
}
