package com.triageai.triage;

import static com.triageai.support.Accounts.json;
import static com.triageai.support.Accounts.uniqueEmail;
import static com.triageai.support.FakeOllama.classifies;
import static com.triageai.support.FakeOllama.says;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.triageai.support.Accounts;
import com.triageai.support.ApiIntegrationTest;
import com.triageai.support.FakeOllama;
import com.triageai.support.FakeServer.Answer;
import com.triageai.support.FakeServer.Request;
import com.triageai.support.Incidents;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
class ClassificationIT {

  private static final String INCIDENTS = "/api/v1/incidents";
  private static final Answer BUG_IN_STREAMS = classifies("BUG", "STREAMS", "MAJOR");

  @Autowired private RestTestClient api;
  @Autowired private JdbcClient jdbc;
  @Autowired private FakeOllama ollama;

  private Accounts accounts;
  private String ana;
  private String agent;

  @BeforeEach
  void signIn() {
    accounts = new Accounts(api);
    ana = newAccount("USER");
    agent = newAccount("AGENT");
  }

  /** Lets the model finish, so the next test starts with nothing waiting. */
  @AfterEach
  void finish() {
    ollama.onChat(incident -> Answer.status(400));
    await()
        .until(() ->
            jdbc.sql("select count(*) from incident_classification where status = 'PENDING'")
                    .query(Integer.class)
                    .single()
                == 0);
  }

  @Test
  @DisplayName("AC-004-01, AC-000-08: a slow model stops nobody")
  void aSlowModelStopsNobody() {
    var model = new BlockedModel(BUG_IN_STREAMS);

    UUID id = create("Title");
    model.awaitQuestion();

    assertThat(classification(id, ana).get("status").asString()).isEqualTo("PENDING");
    assertThat(classification(id, ana).get("type").isNull()).isTrue();
    var started = changeStatus(id, "IN_PROGRESS", null, 0);
    assertThat(started.getStatus()).isEqualTo(HttpStatus.OK);
    assertThat(changeStatus(id, "RESOLVED", "Fixed", 1).getStatus()).isEqualTo(HttpStatus.OK);

    model.answer();
    awaitStatus(id, "COMPLETED");
  }

  @Test
  @DisplayName("AC-004-02: the three values reach the classification, the incident and the filters")
  void theValuesReachEverything() {
    ollama.onChat(incident -> BUG_IN_STREAMS);

    UUID id = create("Title");
    awaitStatus(id, "COMPLETED");

    for (JsonNode shown : List.of(classification(id, ana), incident(id))) {
      assertValues(shown, "BUG", "STREAMS", "MAJOR");
    }
    String filter = INCIDENTS + "?type=BUG&component=STREAMS&priority=MAJOR";
    assertThat(json(accounts.get(filter, ana)).at("/items/0/id").asString())
        .isEqualTo(id.toString());
    JsonNode proposal = classification(id, agent).get("proposal");
    assertValues(proposal, "BUG", "STREAMS", "MAJOR");
    assertThat(proposal.get("provider").asString()).isEqualTo("ollama");
    assertThat(proposal.get("model").asString()).isEqualTo(FakeOllama.CHAT_MODEL);
    assertThat(proposal.get("promptVersion").asString()).isEqualTo("v1");
    // The reporter does not get it.
    assertThat(classification(id, ana).get("proposal").isNull()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-004-02: a classification is not an edit, so nobody who is editing has a conflict")
  void aClassificationIsNotAnEdit() {
    var model = new BlockedModel(BUG_IN_STREAMS);
    UUID id = create("Title");
    JsonNode opened = incident(id);

    model.answer();
    awaitStatus(id, "COMPLETED");

    assertThat(incident(id).get("version")).isEqualTo(opened.get("version"));
    assertThat(incident(id).get("updatedAt")).isEqualTo(opened.get("updatedAt"));
    var started = changeStatus(id, "IN_PROGRESS", null, opened.get("version").asInt());
    assertThat(started.getStatus()).isEqualTo(HttpStatus.OK);
    assertValues(json(started), "BUG", "STREAMS", "MAJOR");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "Private answer",
        "{\"type\": \"BUG\", \"component\": \"STREAMS\", \"priority\": \"URGENT\"}"
      })
  @DisplayName("AC-004-03: an answer outside the catalogue fails and stores nothing")
  void anInvalidAnswerFails(String answer, CapturedOutput output) {
    ollama.onChat(incident -> says(answer));

    UUID id = create("Private title");
    awaitStatus(id, "FAILED");

    assertThat(incident(id).get("type").isNull()).isTrue();
    JsonNode failed = classification(id, agent);
    assertThat(failed.get("type").isNull()).isTrue();
    assertThat(failed.get("proposal").isNull()).isTrue();
    assertThat(output)
        .contains("Incident " + id + " was not classified: the answer was not valid.")
        .doesNotContain("Private");
  }

  @ParameterizedTest
  @CsvSource({"500, 3", "429, 3", "401, 1"})
  @DisplayName("AC-004-04: tries again only if the failure is temporary, and then it fails")
  void triesAgainOnlyIfItIsTemporary(int status, int attempts) {
    String title = "Title " + UUID.randomUUID();
    ollama.onChat(incident -> Answer.status(status));

    UUID id = create(title);
    awaitStatus(id, "FAILED");

    assertThat(questionsAbout(title)).hasSize(attempts);
  }

  @Test
  @DisplayName("AC-004-05: an AGENT retries a failed classification")
  void anAgentRetries() {
    UUID id = create("Title");
    awaitStatus(id, "FAILED");
    var model = new BlockedModel(BUG_IN_STREAMS);

    var retried = retry(id);

    assertThat(json(retried).get("status").asString()).isEqualTo("PENDING");
    assertProblem(retry(id), HttpStatus.CONFLICT, "CLASSIFICATION_NOT_FAILED");
    model.answer();
    awaitStatus(id, "COMPLETED");
    assertProblem(retry(id), HttpStatus.CONFLICT, "CLASSIFICATION_NOT_FAILED");
  }

  @RepeatedTest(3)
  @DisplayName("AC-004-05: of two retries at once, only one runs")
  void ofTwoRetriesOnlyOneRuns() throws Exception {
    String title = "Title " + UUID.randomUUID();
    UUID id = create(title);
    awaitStatus(id, "FAILED");
    ollama.onChat(incident -> BUG_IN_STREAMS);

    var answers = atOnce(() -> retry(id), () -> retry(id));

    assertThat(answers)
        .extracting(EntityExchangeResult::getStatus)
        .containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.CONFLICT);
    awaitStatus(id, "COMPLETED");
    assertThat(questionsAbout(title)).hasSize(2);
  }

  @Test
  @DisplayName("AC-004-06: a correction shows the new values and keeps the proposal")
  void aCorrectionKeepsTheProposal() {
    ollama.onChat(incident -> BUG_IN_STREAMS);
    UUID id = create("Title");
    awaitStatus(id, "COMPLETED");
    JsonNode before = incident(id);

    JsonNode first = json(correct(id, "TASK", "TOOLS", "MINOR", version(id)));
    JsonNode second = json(correct(id, "TASK", "TOOLS", "TRIVIAL", first.get("version").asInt()));

    assertValues(first, "TASK", "TOOLS", "MINOR");
    assertThat(second.get("status").asString()).isEqualTo("CORRECTED");
    assertValues(second, "TASK", "TOOLS", "TRIVIAL");
    assertValues(second.get("proposal"), "BUG", "STREAMS", "MAJOR");
    assertThat(classification(id, agent)).isEqualTo(second);
    assertValues(incident(id), "TASK", "TOOLS", "TRIVIAL");
    assertThat(incident(id).get("version")).isEqualTo(before.get("version"));
  }

  @Test
  @DisplayName("AC-004-06: a failed classification is filled in by hand")
  void aFailedOneIsFilledInByHand() {
    UUID id = create("Title");
    awaitStatus(id, "FAILED");

    JsonNode corrected = json(correct(id, "TASK", "TOOLS", "MINOR", version(id)));

    assertThat(corrected.get("status").asString()).isEqualTo("CORRECTED");
    assertValues(corrected, "TASK", "TOOLS", "MINOR");
    assertThat(corrected.get("proposal").isNull()).isTrue();
  }

  @Test
  @DisplayName("AC-004-07: a correction survives an edit and an answer that was on its way")
  void aCorrectionSurvives() {
    var model = new BlockedModel(BUG_IN_STREAMS);
    UUID id = create("Title");
    model.awaitQuestion();
    correct(id, "TASK", "TOOLS", "MINOR", version(id));

    model.answer();
    assertValues(json(edit(id, "New title", 0)), "TASK", "TOOLS", "MINOR");
    // The worker is busy with one at a time, so this one ends after the late answer.
    awaitStatus(create("Another"), "COMPLETED");

    assertThat(classification(id, agent).get("status").asString()).isEqualTo("CORRECTED");
    assertValues(classification(id, agent), "TASK", "TOOLS", "MINOR");
    assertThat(classification(id, agent).get("proposal").isNull()).isTrue();
  }

  @Test
  @DisplayName("a correction based on an old version is a conflict")
  void aCorrectionNeedsTheCurrentVersion() {
    var model = new BlockedModel(BUG_IN_STREAMS);
    UUID id = create("Title");
    int opened = version(id);
    model.answer();
    awaitStatus(id, "COMPLETED");

    assertProblem(
        correct(id, "TASK", "TOOLS", "MINOR", opened), HttpStatus.CONFLICT, "CONCURRENT_CHANGE");
    assertValues(classification(id, agent), "BUG", "STREAMS", "MAJOR");
  }

  @Test
  @DisplayName("AC-004-08: the answer to an old text is discarded and the new one is classified")
  void theAnswerToAnOldTextIsDiscarded() {
    var old = new CountDownLatch(1);
    var asked = new CountDownLatch(1);
    ollama.onChat(incident -> {
      if (incident.contains("Old title")) {
        asked.countDown();
        pause(old);
        return BUG_IN_STREAMS;
      }
      return classifies("TASK", "TOOLS", "MINOR");
    });
    UUID id = create("Old title");
    pause(asked);

    edit(id, "New title", 0);
    old.countDown();
    awaitStatus(id, "COMPLETED");

    assertValues(classification(id, agent), "TASK", "TOOLS", "MINOR");
    assertValues(classification(id, agent).get("proposal"), "TASK", "TOOLS", "MINOR");
  }

  @Test
  @DisplayName("AC-004-08: an edit answers without the values of the old text")
  void anEditClearsTheOldValues() {
    ollama.onChat(incident -> BUG_IN_STREAMS);
    UUID id = create("Title");
    awaitStatus(id, "COMPLETED");
    var model = new BlockedModel(classifies("TASK", "TOOLS", "MINOR"));

    JsonNode sameText = json(edit(id, "Title", 0));
    assertValues(sameText, "BUG", "STREAMS", "MAJOR");
    JsonNode edited = json(edit(id, "New title", 1));

    assertThat(edited.get("type").isNull()).isTrue();
    assertThat(edited.get("version").asInt()).isEqualTo(2);
    model.answer();
    awaitStatus(id, "COMPLETED");
    assertValues(incident(id), "TASK", "TOOLS", "MINOR");
  }

  @RepeatedTest(5)
  @DisplayName("a person and the model can save at the same instant")
  void aPersonAndTheModelSaveAtOnce() throws Exception {
    var model = new BlockedModel(BUG_IN_STREAMS);
    UUID id = create("Title");
    model.awaitQuestion();

    var saved =
        atOnce(
            () -> changeStatus(id, "IN_PROGRESS", null, 0),
            () -> {
              model.answer();
              return null;
            });

    assertThat(saved.getFirst().getStatus()).isEqualTo(HttpStatus.OK);
    awaitStatus(id, "COMPLETED");
    assertValues(incident(id), "BUG", "STREAMS", "MAJOR");
    assertThat(incident(id).get("status").asString()).isEqualTo("IN_PROGRESS");
  }

  @Test
  void anImportedIncidentHasNone() {
    UUID imported = new Incidents(jdbc).imported("Imported", Instant.EPOCH);

    for (var answer :
        List.of(
            accounts.get(path(imported), agent),
            retry(imported),
            correct(imported, "TASK", "TOOLS", "MINOR", 0))) {
      assertProblem(answer, HttpStatus.NOT_FOUND, "CLASSIFICATION_NOT_FOUND");
    }
    assertValues(incident(imported), "BUG", "STREAMS", "MAJOR");
  }

  @Test
  @DisplayName("AC-002-03: another person's classification looks like one that does not exist")
  void anotherPersonsIsNotFound() {
    UUID id = create("Title");
    String stranger = newAccount("USER");

    assertProblem(accounts.get(path(id), stranger), HttpStatus.NOT_FOUND, "INCIDENT_NOT_FOUND");
    assertProblem(retry(UUID.randomUUID()), HttpStatus.NOT_FOUND, "INCIDENT_NOT_FOUND");
  }

  /** Holds every answer until the test says so. */
  private final class BlockedModel {

    private final CountDownLatch asked = new CountDownLatch(1);
    private final CountDownLatch released = new CountDownLatch(1);

    BlockedModel(Answer answer) {
      Function<String, Answer> wait =
          incident -> {
            asked.countDown();
            pause(released);
            return answer;
          };
      ollama.onChat(wait);
    }

    void awaitQuestion() {
      pause(asked);
    }

    void answer() {
      released.countDown();
    }
  }

  private static void pause(CountDownLatch latch) {
    await().until(() -> latch.getCount() == 0);
  }

  @SafeVarargs
  private static <T> List<T> atOnce(Callable<T>... calls) throws Exception {
    try (var threads = Executors.newFixedThreadPool(calls.length)) {
      var results = threads.invokeAll(List.of(calls));
      return results.stream().map(result -> result.resultNow()).toList();
    }
  }

  /** What the chat model was asked. The embedding model reads the same text. */
  private List<Request> questionsAbout(String title) {
    return ollama.requests().stream()
        .filter(request -> request.path().equals("/api/chat"))
        .filter(request -> request.body().contains(title))
        .toList();
  }

  private void awaitStatus(UUID id, String status) {
    await()
        .untilAsserted(
            () -> assertThat(classification(id, agent).get("status").asString()).isEqualTo(status));
  }

  private String newAccount(String role) {
    String email = uniqueEmail();
    UUID id = accounts.signUp(email);
    jdbc.sql("update app_user set role = :role where id = :id")
        .param("role", role)
        .param("id", id)
        .update();
    return accounts.token(email);
  }

  private UUID create(String title) {
    var created =
        accounts.send(
            HttpMethod.POST, INCIDENTS, Map.of("title", title, "description", "Private text"), ana);
    assertThat(created.getStatus()).isEqualTo(HttpStatus.CREATED);
    return UUID.fromString(json(created).get("id").asString());
  }

  private EntityExchangeResult<String> edit(UUID id, String title, int version) {
    var body = Map.of("title", title, "description", "Private text", "version", version);
    return accounts.send(HttpMethod.PUT, INCIDENTS + "/" + id, body, agent);
  }

  private EntityExchangeResult<String> changeStatus(
      UUID id, String status, String resolution, int version) {
    Map<String, Object> body =
        resolution == null
            ? Map.of("status", status, "version", version)
            : Map.of("status", status, "resolution", resolution, "version", version);
    return accounts.send(HttpMethod.PUT, INCIDENTS + "/" + id + "/status", body, agent);
  }

  private EntityExchangeResult<String> correct(
      UUID id, String type, String component, String priority, int version) {
    var body =
        Map.of("type", type, "component", component, "priority", priority, "version", version);
    return accounts.send(HttpMethod.PUT, path(id), body, agent);
  }

  private EntityExchangeResult<String> retry(UUID id) {
    return accounts.send(HttpMethod.POST, path(id) + "/retry", Map.of(), agent);
  }

  private JsonNode classification(UUID id, String token) {
    return json(accounts.get(path(id), token));
  }

  private int version(UUID id) {
    return classification(id, agent).get("version").asInt();
  }

  private JsonNode incident(UUID id) {
    return json(accounts.get(INCIDENTS + "/" + id, agent));
  }

  private static String path(UUID id) {
    return INCIDENTS + "/" + id + "/classification";
  }

  private static void assertValues(JsonNode shown, String type, String component, String priority) {
    assertThat(shown.get("type").asString()).isEqualTo(type);
    assertThat(shown.get("component").asString()).isEqualTo(component);
    assertThat(shown.get("priority").asString()).isEqualTo(priority);
  }

  private static void assertProblem(
      EntityExchangeResult<String> answer, HttpStatus status, String code) {
    assertThat(answer.getStatus()).isEqualTo(status);
    assertThat(json(answer).get("code").asString()).isEqualTo(code);
  }
}
