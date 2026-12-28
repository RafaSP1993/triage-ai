package com.triageai.triage;

import static com.triageai.support.Accounts.json;
import static com.triageai.support.Accounts.uniqueEmail;
import static com.triageai.support.Vectors.TARGET;
import static com.triageai.support.Vectors.similar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.awaitility.Awaitility.await;

import com.triageai.support.Accounts;
import com.triageai.support.ApiIntegrationTest;
import com.triageai.support.FakeOllama;
import com.triageai.support.Incidents;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;

@ApiIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class SimilarIncidentIT {

  private static final String INCIDENTS = "/api/v1/incidents";

  @Autowired private RestTestClient api;
  @Autowired private JdbcClient jdbc;
  @Autowired private FakeOllama ollama;
  @Autowired private EmbeddingRepository embeddings;
  @Autowired private EmbeddingWorker worker;

  private Accounts accounts;
  private String agent;

  @BeforeEach
  void startWithoutVectors() {
    jdbc.sql("delete from incident_embedding").update();
    accounts = new Accounts(api);
    String email = uniqueEmail();
    UUID id = accounts.signUp(email);
    jdbc.sql("update app_user set role = 'AGENT' where id = :id").param("id", id).update();
    agent = accounts.token(email);
    ollama.onEmbed(text -> TARGET);
  }

  @AfterEach
  void restore() {
    ollama.embedAnything();
  }

  @Test
  @DisplayName("AC-005-01, AC-005-02: at most five cases above the threshold, the best first")
  void showsTheBestFive() {
    for (int i = 0; i < 6; i++) {
      importedCase(0.7 + i / 100.0);
    }
    UUID best = importedCase(0.95);
    UUID id = create("Title");

    JsonNode found = awaitStatus(id, "READY");

    assertThat(found.get("incidents")).hasSize(5);
    JsonNode first = found.at("/incidents/0");
    assertThat(first.get("id").asString()).isEqualTo(best.toString());
    assertThat(first.get("similarity").asDouble()).isCloseTo(0.95, within(1e-6));
    assertThat(first.get("source").asString()).isEqualTo("KAFKA_JIRA");
    assertThat(first.get("component").asString()).isEqualTo("STREAMS");
    assertThat(first.get("resolution").asString()).isEqualTo("Imported resolution");
    assertThat(first.get("jiraUrl").asString())
        .isEqualTo("https://issues.apache.org/jira/browse/" + first.get("jiraKey").asString());
    assertThat(found.at("/incidents/4/similarity").asDouble()).isCloseTo(0.72, within(1e-6));
  }

  @Test
  @DisplayName("AC-005-04: a resolved incident appears until it is reopened")
  void aResolvedIncidentAppearsUntilItIsReopened() {
    UUID solved = create("Solved here");
    UUID current = create("Current");
    awaitStatus(solved, "READY");
    awaitStatus(current, "READY");
    assertThat(search(current).get("incidents")).isEmpty();

    changeStatus(solved, Map.of("status", "RESOLVED", "resolution", "Fixed", "version", 0));
    JsonNode found = search(current).get("incidents");
    assertThat(found).hasSize(1);
    assertThat(found.at("/0/id").asString()).isEqualTo(solved.toString());
    assertThat(found.at("/0/resolution").asString()).isEqualTo("Fixed");
    assertThat(found.at("/0/jiraUrl").isNull()).isTrue();
    // It does not find itself, and the current one is still open.
    assertThat(search(solved).get("incidents")).isEmpty();

    changeStatus(solved, Map.of("status", "IN_PROGRESS", "version", 1));
    assertThat(search(current).get("incidents")).isEmpty();
  }

  @Test
  @DisplayName("AC-005-05: nothing to compare with, and nothing above the threshold")
  void anEmptyListSaysWhy() {
    UUID id = create("Title");
    assertThat(awaitStatus(id, "READY").get("nothingToCompare").asBoolean()).isTrue();

    importedCase(0.64);

    JsonNode found = search(id);
    assertThat(found.get("status").asString()).isEqualTo("READY");
    assertThat(found.get("nothingToCompare").asBoolean()).isFalse();
    assertThat(found.get("incidents")).isEmpty();
  }

  @Test
  @DisplayName("AC-005-06, AC-000-08: a slow model stops nobody, and the search is not ready")
  void aSlowModelStopsNobody() {
    var released = new CountDownLatch(1);
    ollama.onEmbed(text -> {
      pause(released);
      return TARGET;
    });
    importedCase(0.9);

    UUID id = create("Title");

    assertThat(search(id).get("status").asString()).isEqualTo("PREPARING");
    assertThat(search(id).get("incidents")).isEmpty();
    // Asking again while it waits changes nothing.
    assertThat(json(retry(id)).get("status").asString()).isEqualTo("PREPARING");
    changeStatus(id, Map.of("status", "IN_PROGRESS", "version", 0));

    released.countDown();
    assertThat(awaitStatus(id, "READY").get("incidents")).hasSize(1);
  }

  @Test
  @DisplayName("AC-005-06: with the model down it is not prepared, and an AGENT tries again")
  void anAgentTriesAgain(CapturedOutput output) {
    ollama.failAfter(0);
    ollama.takeTexts();
    String title = "Private " + UUID.randomUUID();
    UUID id = create(title);
    awaitStatus(id, "NOT_PREPARED");
    assertThat(output)
        .contains("Incident " + id + " was not prepared for similarity search: the model did not")
        .doesNotContain(title);
    assertThat(ollama.requests())
        .filteredOn(request -> request.path().equals("/api/embed"))
        .filteredOn(request -> request.body().contains(title))
        .hasSize(3);

    ollama.recover();
    assertThat(retry(id).getStatus()).isEqualTo(HttpStatus.OK);
    awaitStatus(id, "READY");
    assertThat(retry(id).getStatus()).isEqualTo(HttpStatus.OK);

    assertThat(search(id).get("status").asString()).isEqualTo("READY");
    assertThat(ollama.takeTexts()).hasSize(1);
  }

  @Test
  @DisplayName("AC-005-07: after an edit the results are those of the new text")
  void theResultsFollowTheText() {
    UUID solved = importedCase(1);
    ollama.onEmbed(text -> similar(text.startsWith("Same") ? 1 : 0));
    UUID id = create("Same problem");
    assertThat(awaitStatus(id, "READY").at("/incidents/0/id").asString())
        .isEqualTo(solved.toString());
    ollama.takeTexts();

    edit(id, "Same problem", 0);
    assertThat(search(id).get("status").asString()).isEqualTo("READY");
    edit(id, "Another problem", 1);

    assertThat(awaitStatus(id, "READY").get("incidents")).isEmpty();
    // The edit without changes did not go to the model.
    assertThat(ollama.takeTexts()).containsExactly("Another problem\nPrivate text");
  }

  @Test
  @DisplayName("AC-005-07: the vector of an old text is discarded")
  void theVectorOfAnOldTextIsDiscarded() {
    importedCase(1);
    var asked = new CountDownLatch(1);
    var released = new CountDownLatch(1);
    ollama.onEmbed(text -> {
      if (text.startsWith("Old")) {
        asked.countDown();
        pause(released);
        return similar(1);
      }
      return similar(0);
    });
    UUID id = create("Old");
    pause(asked);

    edit(id, "New", 0);
    assertThat(embeddings.hash(id, FakeOllama.MODEL)).isEmpty();
    assertThat(search(id).get("status").asString()).isEqualTo("PREPARING");
    released.countDown();

    assertThat(awaitStatus(id, "READY").get("incidents")).isEmpty();
  }

  @Test
  @DisplayName("AC-005-08: with a vector of another model, the incident is not prepared")
  void aVectorOfAnotherModelDoesNotCount() {
    UUID id = new Incidents(jdbc).imported("Imported", Instant.EPOCH);
    embeddings.save(id, "another model", "hash", TARGET, Instant.EPOCH);
    assertThat(search(id).get("status").asString()).isEqualTo("NOT_PREPARED");

    // It also works from an imported incident, if the import did not finish.
    retry(id);
    awaitStatus(id, "READY");
  }

  @Test
  void twoRetriesAtOnceMakeOneCall() {
    UUID id = new Incidents(jdbc).imported("Imported", Instant.EPOCH);
    var released = new CountDownLatch(1);
    ollama.onEmbed(text -> {
      pause(released);
      return TARGET;
    });
    ollama.takeTexts();

    retry(id);
    retry(id);
    released.countDown();
    awaitStatus(id, "READY");
    await().until(() -> !worker.isPreparing(id));

    assertThat(ollama.takeTexts()).hasSize(1);
  }

  @Test
  void anUnknownIncidentIsNotFound() {
    UUID unknown = UUID.randomUUID();

    for (var answer : List.of(accounts.get(path(unknown), agent), retry(unknown))) {
      assertThat(answer.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
      assertThat(json(answer).get("code").asString()).isEqualTo("INCIDENT_NOT_FOUND");
    }
  }

  private UUID importedCase(double similarity) {
    UUID id = new Incidents(jdbc).imported("Imported", Instant.EPOCH);
    embeddings.save(id, FakeOllama.MODEL, "hash", similar(similarity), Instant.EPOCH);
    return id;
  }

  private static void pause(CountDownLatch latch) {
    await().until(() -> latch.getCount() == 0);
  }

  private JsonNode awaitStatus(UUID id, String status) {
    await().untilAsserted(() -> assertThat(search(id).get("status").asString()).isEqualTo(status));
    return search(id);
  }

  private JsonNode search(UUID id) {
    return json(accounts.get(path(id), agent));
  }

  private EntityExchangeResult<String> retry(UUID id) {
    return accounts.send(HttpMethod.POST, path(id) + "/retry", Map.of(), agent);
  }

  private UUID create(String title) {
    var body = Map.of("title", title, "description", "Private text");
    return UUID.fromString(
        json(accounts.send(HttpMethod.POST, INCIDENTS, body, agent)).get("id").asString());
  }

  private void edit(UUID id, String title, int version) {
    var body = Map.of("title", title, "description", "Private text", "version", version);
    assertThat(accounts.send(HttpMethod.PUT, INCIDENTS + "/" + id, body, agent).getStatus())
        .isEqualTo(HttpStatus.OK);
  }

  private void changeStatus(UUID id, Map<String, Object> body) {
    String path = INCIDENTS + "/" + id + "/status";
    assertThat(accounts.send(HttpMethod.PUT, path, body, agent).getStatus())
        .isEqualTo(HttpStatus.OK);
  }

  private static String path(UUID id) {
    return INCIDENTS + "/" + id + "/similar";
  }
}
