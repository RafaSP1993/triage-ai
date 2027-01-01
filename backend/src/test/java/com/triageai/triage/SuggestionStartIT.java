package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.TriageAiApplication;
import com.triageai.support.FakeOllama;
import com.triageai.support.Incidents;
import com.triageai.support.PostgresContainer;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Starts the whole application with its own database. */
class SuggestionStartIT {

  @Test
  @DisplayName("AC-006-06: what was being generated when the application stopped ends as failed")
  void endsWhatWasLeftHalfway() {
    String url = PostgresContainer.createEmptyDatabase();
    var database =
        new DriverManagerDataSource(
            url, PostgresContainer.username(), PostgresContainer.password());
    Flyway.configure().dataSource(database).load().migrate();
    JdbcClient jdbc = JdbcClient.create(database);
    UUID id = new Incidents(jdbc).imported("Title", Instant.EPOCH);
    var suggestions = new SuggestionRepository(jdbc);
    suggestions.start(id, SuggestionStatus.GENERATING, Instant.EPOCH);

    try (var ollama = new FakeOllama();
        var application =
            new SpringApplicationBuilder(TriageAiApplication.class)
                .run(
                    "--server.port=0",
                    "--spring.datasource.url=" + url,
                    "--spring.datasource.username=" + PostgresContainer.username(),
                    "--spring.datasource.password=" + PostgresContainer.password(),
                    "--spring.ai.ollama.base-url=" + ollama.url())) {
      assertThat(application.isRunning()).isTrue();
      assertThat(suggestions.status(id)).isEqualTo(SuggestionStatus.FAILED);
      assertThat(ollama.paths()).doesNotContain("/api/chat");
    }
  }
}
