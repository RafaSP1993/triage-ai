package com.triageai.dashboard;

import static com.triageai.support.Accounts.json;
import static com.triageai.support.Accounts.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.support.Accounts;
import com.triageai.support.ApiIntegrationTest;
import com.triageai.support.Incidents;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;

@ApiIntegrationTest
class DashboardIT {

  private static final String BOTH = "source=APPLICATION&source=KAFKA_JIRA";

  @Autowired private RestTestClient api;
  @Autowired private JdbcClient jdbc;

  private Accounts accounts;
  private Incidents rows;
  private String agent;

  @BeforeEach
  void logIn() {
    accounts = new Accounts(api);
    rows = new Incidents(jdbc);
    String email = uniqueEmail();
    UUID id = accounts.signUp(email);
    jdbc.sql("update app_user set role = 'AGENT' where id = :id").param("id", id).update();
    agent = accounts.token(email);
  }

  @Test
  @DisplayName("AC-007-01, AC-007-06: each status has as many incidents as the list")
  void matchesTheList() {
    rows.reported(Instant.now());
    rows.imported("Imported", Instant.now());

    for (String sources : new String[] {"source=APPLICATION", "source=KAFKA_JIRA", BOTH}) {
      for (JsonNode item : dashboard(sources).get("byStatus")) {
        String query = "?status=" + item.get("status").asString() + "&" + sources;
        assertThat(item.get("count").asLong())
            .as(query)
            .isEqualTo(
                json(accounts.get("/api/v1/incidents" + query, agent)).get("totalItems").asLong());
      }
    }
  }

  @Test
  @DisplayName("AC-007-02, AC-007-03: the sources and the period decide what counts")
  void theFiltersDecideWhatCounts() {
    // The database is shared with other tests, so only the difference is known.
    long application = total("");
    long imported = total("source=KAFKA_JIRA");
    long recent = total(BOTH + "&period=LAST_30_DAYS");

    rows.imported("Recent", Instant.now().minus(29, ChronoUnit.DAYS));
    rows.imported("Old", Instant.now().minus(31, ChronoUnit.DAYS));

    assertThat(total("")).isEqualTo(application);
    assertThat(total("source=KAFKA_JIRA")).isEqualTo(imported + 2);
    assertThat(total(BOTH + "&period=LAST_30_DAYS")).isEqualTo(recent + 1);
    assertThat(dashboard("").get("classification").isNull()).isFalse();
    assertThat(dashboard("source=KAFKA_JIRA").get("classification").isNull()).isTrue();
  }

  private long total(String query) {
    return dashboard(query)
        .get("byStatus")
        .valueStream()
        .mapToLong(item -> item.get("count").asLong())
        .sum();
  }

  private JsonNode dashboard(String query) {
    return json(accounts.get("/api/v1/dashboard?" + query, agent));
  }
}
