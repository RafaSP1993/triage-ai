package com.triageai.triage.ai;

import com.triageai.incident.IncidentText;
import com.triageai.triage.ModelFailureException;
import com.triageai.triage.ModelFailureException.Kind;
import com.triageai.triage.Profiles;
import com.triageai.triage.SolvedCase;
import com.triageai.triage.SuggestedStatement;
import com.triageai.triage.SuggestionPort;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Suggests a solution with the chat model of the active provider.
 *
 * <p>The model knows each case by a number from 1, not by its id, which a small model copies badly.
 * The schema only allows the numbers that were sent, and the answer is checked again.
 */
@Component
@Profile(Profiles.SERVES)
class ChatSuggestionAdapter implements SuggestionPort {

  /** A change in the text of the file needs a new version of it. */
  private static final String PROMPT_VERSION = "v1";

  private static final int MAX_DESCRIPTION = 2_000;
  private static final int MAX_CASE_DESCRIPTION = 500;

  /** Only 5% of the solutions of Kafka are longer. */
  private static final int MAX_CASE_SOLUTION = 1_500;

  private static final int MAX_STATEMENTS = 4;
  private static final int MAX_STATEMENT = 1_000;

  private static final Pattern MARK =
      Pattern.compile("<\\s*/?\\s*(incident|case)\\b[^<>]*>", Pattern.CASE_INSENSITIVE);

  private final ChatCalls chat;
  private final String instructions = ChatCalls.readPrompt("suggestion-" + PROMPT_VERSION);

  ChatSuggestionAdapter(ChatCalls chat) {
    this.chat = chat;
  }

  @Override
  public String provider() {
    return chat.provider();
  }

  @Override
  public String model() {
    return chat.model();
  }

  @Override
  public String promptVersion() {
    return PROMPT_VERSION;
  }

  @Override
  public void prepareModel() {
    chat.prepareModel();
  }

  @Override
  public Optional<List<SuggestedStatement>> suggest(IncidentText incident, List<SolvedCase> cases) {
    JsonNode answer = chat.ask(instructions, schema(cases.size()), asData(incident, cases));
    JsonNode isEnough = answer.path("casesAnswerTheProblem");
    JsonNode statements = answer.path("statements");
    if (!isEnough.isBoolean()) {
      throw invalid();
    }
    if (!isEnough.asBoolean()) {
      return Optional.empty();
    }
    if (!statements.isArray() || statements.isEmpty() || statements.size() > MAX_STATEMENTS) {
      throw invalid();
    }
    List<SuggestedStatement> checked = new ArrayList<>();
    for (JsonNode statement : statements) {
      checked.add(new SuggestedStatement(text(statement), cited(statement, cases)));
    }
    return Optional.of(List.copyOf(checked));
  }

  private static String text(JsonNode statement) {
    JsonNode value = statement.path("text");
    String text = value.isString() ? value.asString().strip() : "";
    // PostgreSQL cannot store the character U+0000.
    if (text.isEmpty() || text.length() > MAX_STATEMENT || text.indexOf('\0') >= 0) {
      throw invalid();
    }
    return text;
  }

  private static List<UUID> cited(JsonNode statement, List<SolvedCase> cases) {
    JsonNode numbers = statement.path("cases");
    if (!numbers.isArray() || numbers.isEmpty()) {
      throw invalid();
    }
    Set<UUID> cited = new LinkedHashSet<>();
    for (JsonNode number : numbers) {
      if (!number.isInt() || number.asInt() < 1 || number.asInt() > cases.size()) {
        throw invalid();
      }
      cited.add(cases.get(number.asInt() - 1).incident().id());
    }
    return List.copyOf(cited);
  }

  private static ModelFailureException invalid() {
    return new ModelFailureException(Kind.INVALID_ANSWER);
  }

  private static String asData(IncidentText incident, List<SolvedCase> cases) {
    var data = new StringBuilder("<incident>\nTitle: ");
    data.append(clean(incident.title()))
        .append("\n\nDescription:\n")
        .append(clean(incident.startOfDescription(MAX_DESCRIPTION)))
        .append("\n</incident>");
    for (int i = 0; i < cases.size(); i++) {
      SolvedCase solved = cases.get(i);
      data.append("\n\n<case number=\"")
          .append(i + 1)
          .append("\">\nTitle: ")
          .append(clean(solved.incident().title()))
          .append("\n\nProblem:\n")
          .append(clean(solved.incident().startOfDescription(MAX_CASE_DESCRIPTION)))
          .append("\n\nHow it was solved:\n")
          .append(clean(solved.startOfResolution(MAX_CASE_SOLUTION)))
          .append("\n</case>");
    }
    return data.toString();
  }

  private static String clean(String text) {
    return ChatCalls.withoutMarks(MARK, text);
  }

  private static Map<String, Object> schema(int cases) {
    Map<String, Object> number =
        Map.of("type", "integer", "enum", IntStream.rangeClosed(1, cases).boxed().toList());
    Map<String, Object> statement = new LinkedHashMap<>();
    statement.put("text", Map.of("type", "string"));
    statement.put("cases", Map.of("type", "array", "minItems", 1, "items", number));
    Map<String, Object> fields = new LinkedHashMap<>();
    // First, so the model decides before it writes.
    fields.put("casesAnswerTheProblem", Map.of("type", "boolean"));
    fields.put("statements", Map.of("type", "array", "items", object(statement)));
    return object(fields);
  }

  private static Map<String, Object> object(Map<String, Object> fields) {
    return Map.of(
        "type",
        "object",
        "properties",
        fields,
        "required",
        fields.keySet(),
        "additionalProperties",
        false);
  }
}
