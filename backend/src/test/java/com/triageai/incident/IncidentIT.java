package com.triageai.incident;

import static com.triageai.support.Accounts.json;
import static com.triageai.support.Accounts.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.support.Accounts;
import com.triageai.support.ApiIntegrationTest;
import com.triageai.support.Incidents;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
class IncidentIT {

  private static final String INCIDENTS = "/api/v1/incidents";

  @Autowired private RestTestClient api;
  @Autowired private JdbcClient jdbc;

  private Accounts accounts;
  private String anaEmail;
  private String ana;
  private String agent;

  @BeforeEach
  void signIn() {
    accounts = new Accounts(api);
    anaEmail = uniqueEmail();
    accounts.signUp(anaEmail);
    ana = accounts.token(anaEmail);
    agent = tokenWithRole("AGENT");
  }

  @Test
  @DisplayName("AC-002-01: a new incident is OPEN and belongs to the person who sent it")
  void aNewIncidentIsOpen() {
    var created =
        accounts.send(
            HttpMethod.POST, INCIDENTS, Map.of("title", "Títle", "description", "Text\n2"), ana);

    assertThat(created.getStatus()).isEqualTo(HttpStatus.CREATED);
    JsonNode incident = json(created);
    assertThat(incident.get("status").asString()).isEqualTo("OPEN");
    assertThat(incident.get("source").asString()).isEqualTo("APPLICATION");
    JsonNode read = read(id(incident), agent);
    assertThat(read.get("title").asString()).isEqualTo("Títle");
    assertThat(read.get("description").asString()).isEqualTo("Text\n2");
    assertThat(read.get("reporterEmail").asString()).isEqualTo(anaEmail);
  }

  @Test
  @DisplayName("AC-002-02: a USER lists only their own incidents, and the total counts only those")
  void aUserListsOnlyTheirOwn() {
    UUID first = create("First", ana);
    UUID second = create("Second", ana);
    UUID other = create("Other", newUser());

    JsonNode page = json(accounts.get(INCIDENTS, ana));

    assertThat(ids(page)).containsExactly(second, first);
    assertThat(page.get("totalItems").asInt()).isEqualTo(2);
    assertThat(ids(json(accounts.get(INCIDENTS + "?size=100", agent))))
        .contains(first, second, other);
  }

  @Test
  @DisplayName("AC-002-03: another person's incident looks like one that does not exist")
  void anotherPersonsIncidentIsNotFound() {
    UUID other = create("Other", newUser());
    UUID imported = new Incidents(jdbc).imported("Imported", Instant.EPOCH);

    for (UUID hidden : List.of(other, imported, UUID.randomUUID())) {
      assertNotFound(accounts.get(path(hidden), ana));
    }
  }

  @Test
  @DisplayName("AC-002-14: AGENT and ADMIN see the reporter's email, and the reporter does not")
  void onlyAgentsSeeTheReporter() {
    UUID id = create("Title", ana);

    assertThat(read(id, agent).get("reporterEmail").asString()).isEqualTo(anaEmail);
    assertThat(read(id, tokenWithRole("ADMIN")).get("reporterEmail").asString())
        .isEqualTo(anaEmail);
    assertThat(read(id, ana).get("reporterEmail").isNull()).isTrue();
    assertThat(accounts.get(INCIDENTS, agent).getResponseBody()).doesNotContain(anaEmail);
  }

  @Test
  @DisplayName("AC-000-05: pages do not repeat or lose incidents created at the same instant")
  void pagesAreStable() {
    String word = "tie" + UUID.randomUUID();
    var rows = new Incidents(jdbc);
    List<UUID> expected = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      expected.add(rows.imported(word, Instant.EPOCH));
    }

    List<UUID> found = new ArrayList<>();
    for (int page = 0; page < 3; page++) {
      found.addAll(
          ids(json(accounts.get(INCIDENTS + "?size=2&page=" + page + "&text=" + word, agent))));
    }

    assertThat(found).containsExactlyInAnyOrderElementsOf(expected);
  }

  @Test
  void theTextOfAnIncidentIsNotLogged(CapturedOutput output) {
    String secret = "secret-" + UUID.randomUUID();

    create(secret, ana);
    accounts.send(HttpMethod.POST, INCIDENTS, Map.of("title", secret), ana);

    assertThat(output).doesNotContain(secret);
  }

  private UUID create(String title, String token) {
    return id(
        json(
            accounts.send(
                HttpMethod.POST, INCIDENTS, Map.of("title", title, "description", "Text"), token)));
  }

  private JsonNode read(UUID id, String token) {
    return json(accounts.get(path(id), token));
  }

  private String newUser() {
    String email = uniqueEmail();
    accounts.signUp(email);
    return accounts.token(email);
  }

  /** The suite shares one database without an ADMIN, so nobody could give the role by the API. */
  private String tokenWithRole(String role) {
    String email = uniqueEmail();
    UUID id = accounts.signUp(email);
    jdbc.sql("update app_user set role = :role where id = :id")
        .param("role", role)
        .param("id", id)
        .update();
    return accounts.token(email);
  }

  private static String path(UUID id) {
    return INCIDENTS + "/" + id;
  }

  private static UUID id(JsonNode incident) {
    return UUID.fromString(incident.get("id").asString());
  }

  private static List<UUID> ids(JsonNode page) {
    return page.get("items").valueStream().map(IncidentIT::id).toList();
  }

  private static void assertNotFound(EntityExchangeResult<String> result) {
    assertThat(result.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(json(result).get("code").asString()).isEqualTo("INCIDENT_NOT_FOUND");
    assertThat(json(result).get("detail").asString()).isEqualTo("This incident does not exist.");
  }
}
