package com.triageai.incident.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.triageai.support.FakeServer.Answer;
import com.triageai.support.KafkaSources;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JiraClientTest {

  private KafkaSources kafka;
  private JiraClient jira;

  @BeforeEach
  void start(@TempDir Path folder) throws Exception {
    kafka = new KafkaSources(folder);
    kafka.issue("KAFKA-1");
    kafka.issue("KAFKA-2");
    kafka.issue("KAFKA-3");
    jira = client(Duration.ofMillis(1), Duration.ofMillis(50));
  }

  @AfterEach
  void stop() {
    kafka.close();
  }

  @Test
  void readsPageByPage() {
    assertThat(jira.read(0)).extracting(JiraIssue::key).containsExactly("KAFKA-1", "KAFKA-2");
    assertThat(jira.read(2)).extracting(JiraIssue::key).containsExactly("KAFKA-3");
    assertThat(jira.read(3)).isEmpty();
  }

  @Test
  @DisplayName("AC-003-05: never asks Jira for people or comments")
  void neverAsksForPeople() {
    jira.read(0);

    assertThat(kafka.jiraRequests().getFirst().query())
        .contains("project = KAFKA AND resolution = Fixed")
        .contains("ORDER BY resolutiondate DESC")
        .contains(
            "fields=summary,description,issuetype,priority,components,created,updated,"
                + "resolutiondate&");
  }

  @ParameterizedTest
  @ValueSource(ints = {429, 500, 503})
  void triesAgainWhenTheServerIsBusy(int status) {
    kafka.failNext(Answer.status(status), Answer.status(status), Answer.status(status));

    assertThat(jira.read(0)).hasSize(2);
  }

  @Test
  void stopsWhenTheServerNeverRecovers() {
    kafka.failNext(Answer.status(503), Answer.status(503), Answer.status(503), Answer.status(503));

    assertThatThrownBy(() -> jira.read(0))
        .isInstanceOf(KafkaImportStoppedException.class)
        .hasMessage("The Jira of Apache did not answer after 4 attempts.");
    assertThat(kafka.jiraRequests()).hasSize(4);
  }

  @Test
  void stopsWhenNobodyListens() {
    kafka.close();

    assertThatThrownBy(() -> jira.read(0)).isInstanceOf(KafkaImportStoppedException.class);
  }

  @Test
  void waitsAsLongAsTheServerAsksUpToTheLimit() {
    // The normal wait would be an hour, so finishing proves that it was not used.
    jira = client(Duration.ofHours(1), Duration.ofMillis(50));
    kafka.failNext(
        new Answer(429, Map.of("Retry-After", "0"), ""),
        new Answer(429, Map.of("Retry-After", "3600"), ""));
    long start = System.nanoTime();

    assertThat(jira.read(0)).hasSize(2);

    assertThat(Duration.ofNanos(System.nanoTime() - start))
        .isBetween(Duration.ofMillis(50), Duration.ofSeconds(30));
  }

  @Test
  void doesNotInsistWhenTheRequestIsRejected() {
    kafka.failNext(Answer.status(400));

    assertThatThrownBy(() -> jira.read(0))
        .isInstanceOf(KafkaImportStoppedException.class)
        .hasMessage("The Jira of Apache rejected the request with status 400.");
    assertThat(kafka.jiraRequests()).hasSize(1);
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "not json", ""})
  void stopsWhenTheAnswerHasAnotherFormat(String body) {
    kafka.failNext(Answer.ok(body));

    assertThatThrownBy(() -> jira.read(0))
        .isInstanceOf(KafkaImportStoppedException.class)
        .hasMessage("The Jira of Apache sent an answer with another format.");
  }

  private JiraClient client(Duration retryDelay, Duration maxRetryDelay) {
    var properties =
        new KafkaImportProperties(
            10, kafka.jiraUrl(), "unused", "trunk", 2, retryDelay, maxRetryDelay);
    return new JiraClient(properties, new RemoteCalls(properties));
  }
}
