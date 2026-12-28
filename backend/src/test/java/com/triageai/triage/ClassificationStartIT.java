package com.triageai.triage;

import static com.triageai.support.FakeOllama.classifies;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.triageai.TriageAiApplication;
import com.triageai.support.FakeOllama;
import com.triageai.support.PostgresContainer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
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
class ClassificationStartIT {

  private final FakeOllama ollama = new FakeOllama();
  private String databaseUrl;
  private JdbcClient jdbc;

  /** Leaves two incidents from the version before the classification existed. */
  @BeforeEach
  void createOldIncidents() {
    databaseUrl = PostgresContainer.createEmptyDatabase();
    var database =
        new DriverManagerDataSource(
            databaseUrl, PostgresContainer.username(), PostgresContainer.password());
    Flyway.configure().dataSource(database).target("4").load().migrate();
    jdbc = JdbcClient.create(database);
    jdbc.sql(
            """
            insert into app_user (id, email, password_hash, role, created_at, updated_at, version)
            values
              ('00000000-0000-0000-0000-000000000001', 'ana@example.com', 'x', 'USER', now(), now(), 0);
            insert into incident
              (id, source, reporter_id, title, description, status, created_at, updated_at, version)
            values
              (gen_random_uuid(), 'APPLICATION', '00000000-0000-0000-0000-000000000001',
               'First', 'Text', 'OPEN', now(), now(), 0),
              (gen_random_uuid(), 'APPLICATION', '00000000-0000-0000-0000-000000000001',
               'Second', 'Text', 'OPEN', now(), now(), 0);
            """)
        .update();
  }

  @AfterEach
  void close() {
    ollama.close();
  }

  @Test
  @DisplayName("AC-004-09: what was pending when the application stopped is classified later")
  void takesUpThePendingOnes() {
    var asked = new CountDownLatch(1);
    var stopped = new CountDownLatch(1);
    ollama.onChat(incident -> {
      asked.countDown();
      await().until(() -> stopped.getCount() == 0);
      return classifies("BUG", "STREAMS", "MAJOR");
    });
    try (var first = start()) {
      await().until(() -> asked.getCount() == 0);
    }
    stopped.countDown();
    assertThat(statuses()).containsExactly("PENDING", "PENDING");

    ollama.forgetModels();
    try (var second = start()) {
      await().until(() -> statuses().equals(List.of("COMPLETED", "COMPLETED")));
    }
    // The local model was missing, so it was downloaded first, and only once.
    assertThat(ollama.requests())
        .filteredOn(request -> request.path().equals("/api/pull"))
        .filteredOn(request -> request.body().contains(FakeOllama.CHAT_MODEL))
        .hasSize(1);
  }

  @Test
  void aFailedDownloadFailsEveryoneWhoWaited() {
    ollama.forgetModels();
    ollama.failDownloads();

    try (var application = start("--logging.level.org.springframework.ai=off")) {
      await()
          .atMost(Duration.ofSeconds(30))
          .until(() -> statuses().equals(List.of("FAILED", "FAILED")));
    }
  }

  private List<String> statuses() {
    return jdbc.sql("select status from incident_classification").query(String.class).list();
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
