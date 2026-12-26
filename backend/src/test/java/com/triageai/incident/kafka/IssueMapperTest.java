package com.triageai.incident.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.triageai.incident.ImportedIncident;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class IssueMapperTest {

  private final ObjectNode fields =
      JsonMapper.shared()
          .valueToTree(
              Map.of(
                  "summary", "Title",
                  "issuetype", Map.of("name", "Bug"),
                  "priority", Map.of("name", "Major"),
                  "components", List.of(Map.of("name", "core")),
                  "created", "2026-01-01T10:00:00.123+0000",
                  "updated", "2026-01-03T10:00:00.000+0000",
                  "resolutiondate", "2026-01-02T10:00:00.000+0200"));

  @Test
  void keepsTheDatesOfJira() {
    ImportedIncident incident = map();

    assertThat(incident.createdAt()).isEqualTo(Instant.parse("2026-01-01T10:00:00.123Z"));
    assertThat(incident.updatedAt()).isEqualTo(Instant.parse("2026-01-03T10:00:00Z"));
    assertThat(incident.resolvedAt()).isEqualTo(Instant.parse("2026-01-02T08:00:00Z"));
  }

  @ParameterizedTest
  @CsvSource({"Bug, BUG", "Improvement, IMPROVEMENT", "New Feature, NEW_FEATURE", "Task, TASK"})
  @DisplayName("AC-003-07: each type of Jira has its own")
  void mapsTheType(String name, IncidentType expected) {
    fields.putObject("issuetype").put("name", name);

    assertThat(map().type()).isEqualTo(expected);
  }

  @ParameterizedTest
  @ValueSource(strings = {"Blocker", "Critical", "Major", "Minor", "Trivial"})
  void mapsThePriority(String name) {
    fields.putObject("priority").put("name", name);

    assertThat(map().priority()).isEqualTo(IncidentPriority.valueOf(name.toUpperCase()));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = ':',
      value = {
        "STREAMS:streams,streams-test-utils",
        "CLIENTS:clients,consumer,producer ,admin",
        "BROKER:core,group-coordinator,log,log cleaner,network,replication,Tiered-Storage",
        "KRAFT:kraft,controller",
        "CONNECT:connect,mirrormaker",
        "SECURITY:security",
        "TOOLS:tools",
        "BUILD_AND_TESTS:build,unit tests,system tests",
        "DOCUMENTATION:documentation,docs,website",
        "OTHER:metrics,config,something new"
      })
  @DisplayName("AC-003-07: components follow the table, and any other becomes OTHER")
  void mapsTheComponent(IncidentComponent expected, String names) {
    for (String name : names.split(",")) {
      fields.putArray("components").addObject().put("name", name);

      assertThat(map().component()).as(name).isEqualTo(expected);
    }
  }

  @Test
  @DisplayName("AC-003-07: the first of several components decides")
  void theFirstComponentDecides() {
    var components = fields.putArray("components");
    components.addObject().put("name", "tools");
    components.addObject().put("name", "core");

    assertThat(map().component()).isEqualTo(IncidentComponent.TOOLS);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"summary", "issuetype", "priority", "created", "updated", "resolutiondate"})
  void rejectsAnIncidentWithoutAField(String field) {
    fields.remove(field);

    assertThatThrownBy(this::map)
        .isInstanceOf(MalformedIssueException.class)
        .hasMessageContaining(field);
  }

  @Test
  void shortensOnlyADescriptionOverTheLimit() {
    String longest = "x".repeat(32_767);

    assertThat(map(longest).description()).isEqualTo(longest);
    assertThat(map(longest + "x").description())
        .hasSize(32_767)
        .endsWith("[Shortened. The full text is in Jira.]");
  }

  @Test
  void neverCutsACharacterInHalf() {
    // One "x" first moves the cut from between two emojis to the middle of one.
    for (String start : List.of("", "x")) {
      String shortened = map(start + "😀".repeat(20_000)).description();

      assertThat(shortened.replace("😀", "")).isEqualTo(start + IssueMapper.SHORTENED);
    }
  }

  @Test
  @DisplayName("AC-003-06: the description and the title lose emails and mentions")
  void removesPersonalData() {
    fields.put("summary", "Ask ana@example.com");
    fields.put("description", " First\r\nby [~ana] ");
    JiraIssue issue = new JiraIssue("KAFKA-1", fields);

    assertThat(IssueMapper.description(issue)).isEqualTo("First\nby [user]");
    assertThat(map().title()).isEqualTo("Ask [email]");
  }

  @Test
  void aMissingDescriptionIsEmpty() {
    fields.putNull("description");

    assertThat(IssueMapper.description(new JiraIssue("KAFKA-1", fields))).isEmpty();
  }

  private ImportedIncident map() {
    return map("Description");
  }

  private ImportedIncident map(String description) {
    return IssueMapper.map(new JiraIssue("KAFKA-1", fields), description, "Solution");
  }
}
