package com.triageai.incident.kafka;

import com.triageai.incident.ImportedIncident;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentType;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.JsonNode;

/** Turns an incident of Jira into one of the catalogue, without personal data. */
final class IssueMapper {

  static final int MAX_DESCRIPTION = 32_767;
  static final String SHORTENED = "\n\n[Shortened. The full text is in Jira.]";

  private static final int MAX_TITLE = 255;
  private static final DateTimeFormatter JIRA_DATE =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.ROOT);

  private static final Map<String, IncidentType> TYPES =
      Map.of(
          "Bug", IncidentType.BUG,
          "Improvement", IncidentType.IMPROVEMENT,
          "New Feature", IncidentType.NEW_FEATURE,
          "Task", IncidentType.TASK);

  private static final Map<String, IncidentPriority> PRIORITIES =
      Map.of(
          "Blocker", IncidentPriority.BLOCKER,
          "Critical", IncidentPriority.CRITICAL,
          "Major", IncidentPriority.MAJOR,
          "Minor", IncidentPriority.MINOR,
          "Trivial", IncidentPriority.TRIVIAL);

  /** The table of {@code docs/specs/README.md}. Anything else is {@code OTHER}. */
  private static final Map<String, IncidentComponent> COMPONENTS =
      components(
          Map.of(
              IncidentComponent.STREAMS, List.of("streams", "streams-test-utils"),
              IncidentComponent.CLIENTS, List.of("clients", "consumer", "producer", "admin"),
              IncidentComponent.BROKER,
                  List.of(
                      "core",
                      "group-coordinator",
                      "log",
                      "log cleaner",
                      "network",
                      "replication",
                      "tiered-storage"),
              IncidentComponent.KRAFT, List.of("kraft", "controller"),
              IncidentComponent.CONNECT, List.of("connect", "mirrormaker"),
              IncidentComponent.SECURITY, List.of("security"),
              IncidentComponent.TOOLS, List.of("tools"),
              IncidentComponent.BUILD_AND_TESTS, List.of("build", "unit tests", "system tests"),
              IncidentComponent.DOCUMENTATION, List.of("documentation", "docs", "website")));

  private IssueMapper() {}

  /** Returns the description without personal data, empty if there is none. */
  static String description(JiraIssue issue) {
    String text = issue.fields().path("description").asString("").replace("\r\n", "\n");
    return PersonalData.removeFromIssue(text).strip();
  }

  /**
   * Joins an incident with its solution.
   *
   * @param description the result of {@link #description}
   * @throws MalformedIssueException if a value is missing or not known
   */
  static ImportedIncident map(JiraIssue issue, String description, String solution) {
    if (!issue.key().matches("KAFKA-\\d{1,10}")) {
      throw new MalformedIssueException("key");
    }
    JsonNode fields = issue.fields();
    return new ImportedIncident(
        issue.key(),
        title(fields),
        shorten(description),
        known(TYPES, fields, "issuetype"),
        component(fields),
        known(PRIORITIES, fields, "priority"),
        shorten(solution),
        date(fields, "created"),
        date(fields, "updated"),
        date(fields, "resolutiondate"));
  }

  private static String title(JsonNode fields) {
    String title = PersonalData.removeFromIssue(fields.path("summary").asString("")).strip();
    if (title.isEmpty() || title.length() > MAX_TITLE) {
      throw new MalformedIssueException("summary");
    }
    return title;
  }

  private static IncidentComponent component(JsonNode fields) {
    String first = fields.path("components").path(0).path("name").asString("");
    return COMPONENTS.getOrDefault(first.strip().toLowerCase(Locale.ROOT), IncidentComponent.OTHER);
  }

  private static <T> T known(Map<String, T> values, JsonNode fields, String field) {
    T value = values.get(fields.path(field).path("name").asString(""));
    if (value == null) {
      throw new MalformedIssueException(field);
    }
    return value;
  }

  private static Instant date(JsonNode fields, String field) {
    try {
      return OffsetDateTime.parse(fields.path(field).asString(""), JIRA_DATE).toInstant();
    } catch (DateTimeParseException e) {
      throw new MalformedIssueException(field);
    }
  }

  private static String shorten(String text) {
    if (text.length() <= MAX_DESCRIPTION) {
      return text;
    }
    int end = MAX_DESCRIPTION - SHORTENED.length();
    // Do not cut a character that takes two positions.
    if (Character.isHighSurrogate(text.charAt(end - 1))) {
      end--;
    }
    return text.substring(0, end) + SHORTENED;
  }

  private static Map<String, IncidentComponent> components(
      Map<IncidentComponent, List<String>> table) {
    Map<String, IncidentComponent> byName = new HashMap<>();
    table.forEach((component, names) -> names.forEach(name -> byName.put(name, component)));
    return Map.copyOf(byName);
  }
}
