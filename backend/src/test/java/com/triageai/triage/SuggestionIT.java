package com.triageai.triage;

import static com.triageai.support.Accounts.json;
import static com.triageai.support.Accounts.uniqueEmail;
import static com.triageai.support.Vectors.TARGET;
import static com.triageai.support.Vectors.similar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.triageai.support.Accounts;
import com.triageai.support.ApiIntegrationTest;
import com.triageai.support.FakeOllama;
import com.triageai.support.FakeServer.Answer;
import com.triageai.support.Incidents;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;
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
class SuggestionIT {

  private static final String INCIDENTS = "/api/v1/incidents";
  private static final Answer REFUSAL =
      FakeOllama.says("{\"casesAnswerTheProblem\": false, \"statements\": []}");

  @Autowired private RestTestClient api;
  @Autowired private JdbcClient jdbc;
  @Autowired private FakeOllama ollama;
  @Autowired private EmbeddingRepository embeddings;
  @Autowired private SuggestionRepository suggestions;

  /** Different in each test, because all of them share the model. */
  private final String marker = " " + UUID.randomUUID();

  private Accounts accounts;
  private String agent;

  @BeforeEach
  void startWithoutVectors() {
    jdbc.sql("delete from incident_embedding").update();
    accounts = new Accounts(api);
    agent = newAgent();
    ollama.onEmbed(text -> TARGET);
  }

  @AfterEach
  void restore() {
    ollama.embedAnything();
    ollama.onChat(text -> Answer.status(400));
  }

  @Test
  @DisplayName("AC-006-01, AC-006-02, AC-006-08, AC-006-10: another AGENT sees it with its cases")
  void suggestsFromTheSimilarCases() {
    UUID best = solvedCase("Best", 0.9);
    UUID second = solvedCase("Second", 0.7);
    solvedCase("Too far", 0.6);
    answer(() -> says("Check the timeout.", 1, 2));
    UUID id = create("Title");
    assertThat(read(id).get("status").asString()).isEqualTo("NONE");
    assertThat(read(id).get("suggestion").isNull()).isTrue();
    awaitReady(id);
    JsonNode before = incident(id);

    assertThat(request(id).getStatus()).isEqualTo(HttpStatus.OK);
    awaitStatus(id, "COMPLETED");

    agent = newAgent();
    JsonNode found = read(id).get("suggestion");
    assertThat(found.get("provider").asString()).isEqualTo("ollama");
    assertThat(found.get("model").asString()).isEqualTo(FakeOllama.CHAT_MODEL);
    assertThat(Instant.parse(found.get("createdAt").asString())).isNotNull();
    assertThat(found.get("outdated").asBoolean()).isFalse();
    assertThat(found.at("/statements/0/text").asString()).isEqualTo("Check the timeout.");
    assertThat(citedIn(found)).containsExactly(best.toString(), second.toString());
    assertThat(found.at("/statements/0/cases/0/title").asString()).isEqualTo("Best");
    assertThat(questionsAbout("Title")).singleElement().asString().doesNotContain("Too far");
    JsonNode after = incident(id);
    for (String field : List.of("status", "resolution", "version", "updatedAt")) {
      assertThat(after.get(field)).isEqualTo(before.get(field));
    }
  }

  @Test
  @DisplayName("AC-006-03: without cases above the threshold the model is not called")
  void withoutCasesTheModelIsNotCalled() {
    solvedCase("Too far", 0.64);
    answer(() -> says("Invented", 1));
    UUID id = create("Lonely");
    awaitReady(id);

    assertThat(json(request(id)).get("status").asString()).isEqualTo("NOT_ENOUGH_EVIDENCE");

    assertThat(read(id).get("suggestion").isNull()).isTrue();
    assertThat(questionsAbout("Lonely")).isEmpty();
  }

  @Test
  @DisplayName("AC-006-04, AC-006-05, AC-006-06: any other outcome keeps the earlier suggestion")
  void otherOutcomesKeepTheEarlierOne(CapturedOutput output) {
    solvedCase("Case", 0.9);
    answer(() -> says("The first one", 1));
    UUID id = create("Private title");
    requestAndAwait(id, "COMPLETED");

    answer(() -> says("Another case", 2));
    requestAndAwait(id, "NO_VALID_ANSWER");
    answer(() -> REFUSAL);
    requestAndAwait(id, "NOT_ENOUGH_EVIDENCE");
    int calls = questionsAbout("Private title").size();
    answer(() -> Answer.status(503));
    requestAndAwait(id, "FAILED");
    assertThat(questionsAbout("Private title")).hasSize(calls + 2);
    answer(() -> Answer.status(401));
    requestAndAwait(id, "FAILED");
    assertThat(questionsAbout("Private title")).hasSize(calls + 3);

    assertThat(read(id).at("/suggestion/statements/0/text").asString()).isEqualTo("The first one");
    assertThat(output)
        .contains("No suggestion for incident " + id + ": the model did not answer.")
        .doesNotContain("Private title");

    answer(() -> says("The last one", 1));
    requestAndAwait(id, "COMPLETED");
    JsonNode statements = read(id).at("/suggestion/statements");
    assertThat(statements).hasSize(1);
    assertThat(statements.at("/0/text").asString()).isEqualTo("The last one");
  }

  @Test
  @DisplayName("AC-006-09: a new text makes it out of date, and the old one brings it back")
  void anEditMakesItOutOfDate() {
    solvedCase("Case", 0.9);
    answer(() -> says("Check it", 1));
    String start = "d".repeat(3000);
    UUID id = create("Title", start);
    awaitReady(id);
    requestAndAwait(id, "COMPLETED");

    changeStatus(id, Map.of("status", "IN_PROGRESS", "version", 0));
    assertThat(isOutdated(id)).isFalse();
    // Beyond what the model reads.
    edit(id, start + "!", 1);
    assertThat(isOutdated(id)).isTrue();
    edit(id, start, 2);
    assertThat(isOutdated(id)).isFalse();
  }

  @Test
  @DisplayName("AC-000-08, AC-006-09: with a slow model, the incident can be edited and resolved")
  void aSlowModelStopsNobody() {
    solvedCase("Case", 0.9);
    var released = new CountDownLatch(1);
    answer(() -> {
      await().until(() -> released.getCount() == 0);
      return says("Check it", 1);
    });
    UUID id = create("Title");
    awaitReady(id);

    assertThat(json(request(id)).get("status").asString()).isEqualTo("GENERATING");
    assertConflict(request(id), "SUGGESTION_IN_PROGRESS");
    edit(id, "Another text", 0);
    changeStatus(id, Map.of("status", "RESOLVED", "resolution", "By hand", "version", 1));
    released.countDown();

    awaitStatus(id, "COMPLETED");
    assertThat(isOutdated(id)).isTrue();
    assertThat(incident(id).get("resolution").asString()).isEqualTo("By hand");
    assertThat(questionsAbout("Title")).hasSize(1);
  }

  @Test
  @DisplayName("AC-006-02: a cited case that is reopened keeps its citation")
  void aReopenedCaseKeepsItsCitation() {
    UUID solved = create("Solved here");
    awaitReady(solved);
    changeStatus(solved, Map.of("status", "RESOLVED", "resolution", "Fixed", "version", 0));
    answer(() -> says("Check it", 1));
    UUID id = create("Title");
    requestAndAwait(id, "COMPLETED");

    changeStatus(solved, Map.of("status", "IN_PROGRESS", "version", 1));

    assertThat(citedIn(read(id).get("suggestion"))).containsExactly(solved.toString());
  }

  @Test
  void aResolvedOrImportedIncidentGetsNone() {
    UUID imported = solvedCase("Case", 0.9);
    UUID id = create("Title");
    changeStatus(id, Map.of("status", "RESOLVED", "resolution", "Fixed", "version", 0));

    assertConflict(request(imported), "INCIDENT_RESOLVED");
    assertConflict(request(id), "INCIDENT_RESOLVED");
    assertThat(read(id).get("status").asString()).isEqualTo("NONE");
  }

  @Test
  void theSearchHasToBeReady() {
    ollama.failAfter(0);
    UUID id = create("Title");

    assertConflict(request(id), "SEARCH_NOT_READY");

    assertThat(read(id).get("status").asString()).isEqualTo("NONE");
  }

  @Test
  void anUnknownIncidentIsNotFound() {
    UUID unknown = UUID.randomUUID();

    for (var answer : List.of(accounts.get(path(unknown), agent), request(unknown))) {
      assertThat(answer.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
      assertThat(json(answer).get("code").asString()).isEqualTo("INCIDENT_NOT_FOUND");
    }
  }

  @Test
  @DisplayName("AC-006-06: what was being generated when the application stopped has failed")
  void whatWasLeftHalfwayHasFailed() {
    UUID id = create("Title");
    assertThat(suggestions.start(id, SuggestionStatus.GENERATING, Instant.EPOCH)).isTrue();
    assertThat(suggestions.start(id, SuggestionStatus.GENERATING, Instant.EPOCH)).isFalse();

    assertThat(suggestions.failUnfinished()).isEqualTo(1);

    assertThat(read(id).get("status").asString()).isEqualTo("FAILED");
    assertThat(suggestions.start(id, SuggestionStatus.GENERATING, Instant.EPOCH)).isTrue();
    suggestions.end(id, SuggestionStatus.FAILED);
  }

  /** Only answers the questions about suggestions: the others are classifications. */
  private void answer(Supplier<Answer> answers) {
    ollama.onChat(text -> text.contains("<case ") ? answers.get() : Answer.status(400));
  }

  private static Answer says(String text, int... cases) {
    return FakeOllama.says(
        "{\"casesAnswerTheProblem\": true, \"statements\": [{\"text\": \"%s\", \"cases\": %s}]}"
            .formatted(text, Arrays.toString(cases)));
  }

  private List<String> questionsAbout(String title) {
    return ollama.requests().stream()
        .filter(request -> request.path().equals("/api/chat"))
        .map(request -> request.body())
        .filter(body -> body.contains("<case ") && body.contains("Title: " + title + marker))
        .toList();
  }

  private String newAgent() {
    String email = uniqueEmail();
    UUID id = accounts.signUp(email);
    jdbc.sql("update app_user set role = 'AGENT' where id = :id").param("id", id).update();
    return accounts.token(email);
  }

  private UUID solvedCase(String title, double similarity) {
    UUID id = new Incidents(jdbc).imported(title, Instant.EPOCH);
    embeddings.save(id, FakeOllama.MODEL, "hash", similar(similarity), Instant.EPOCH);
    return id;
  }

  private void requestAndAwait(UUID id, String status) {
    awaitReady(id);
    assertThat(request(id).getStatus()).isEqualTo(HttpStatus.OK);
    awaitStatus(id, status);
  }

  private void awaitStatus(UUID id, String status) {
    await().untilAsserted(() -> assertThat(read(id).get("status").asString()).isEqualTo(status));
  }

  private void awaitReady(UUID id) {
    await()
        .untilAsserted(() ->
            assertThat(
                    json(accounts.get(INCIDENTS + "/" + id + "/similar", agent))
                        .get("status")
                        .asString())
                .isEqualTo("READY"));
  }

  private JsonNode read(UUID id) {
    return json(accounts.get(path(id), agent));
  }

  private EntityExchangeResult<String> request(UUID id) {
    return accounts.send(HttpMethod.POST, path(id), Map.of(), agent);
  }

  private boolean isOutdated(UUID id) {
    return read(id).at("/suggestion/outdated").asBoolean();
  }

  private static List<String> citedIn(JsonNode suggestion) {
    return suggestion
        .at("/statements/0/cases")
        .valueStream()
        .map(cited -> cited.get("id").asString())
        .toList();
  }

  private JsonNode incident(UUID id) {
    return json(accounts.get(INCIDENTS + "/" + id, agent));
  }

  private UUID create(String title) {
    return create(title, "Text");
  }

  private UUID create(String title, String description) {
    var body = Map.of("title", title + marker, "description", description);
    return UUID.fromString(
        json(accounts.send(HttpMethod.POST, INCIDENTS, body, agent)).get("id").asString());
  }

  private void edit(UUID id, String description, int version) {
    var body = Map.of("title", "Title" + marker, "description", description, "version", version);
    assertThat(accounts.send(HttpMethod.PUT, INCIDENTS + "/" + id, body, agent).getStatus())
        .isEqualTo(HttpStatus.OK);
  }

  private void changeStatus(UUID id, Map<String, Object> body) {
    String path = INCIDENTS + "/" + id + "/status";
    assertThat(accounts.send(HttpMethod.PUT, path, body, agent).getStatus())
        .isEqualTo(HttpStatus.OK);
  }

  private static void assertConflict(EntityExchangeResult<String> answer, String code) {
    assertThat(answer.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(json(answer).get("code").asString()).isEqualTo(code);
  }

  private static String path(UUID id) {
    return INCIDENTS + "/" + id + "/suggestion";
  }
}
