package com.triageai.triage.ai;

import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentText;
import com.triageai.incident.IncidentType;
import com.triageai.triage.ClassificationPort;
import com.triageai.triage.ModelFailureException;
import com.triageai.triage.ModelFailureException.Kind;
import com.triageai.triage.Profiles;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Classifies with the chat model of the active provider.
 *
 * <p>The rules go in the system message and the incident, as data between marks, in the user
 * message. The schema has the allowed values, and the answer is checked again.
 */
@Component
@Profile(Profiles.CLASSIFIES)
class ChatClassificationAdapter implements ClassificationPort {

  /** A change in the text of the file needs a new version of it. */
  private static final String PROMPT_VERSION = "v1";

  /** The start of a description explains the problem. The rest is mostly logs. */
  private static final int MAX_DESCRIPTION = 2_000;

  private static final Pattern MARK =
      Pattern.compile("<\\s*/?\\s*incident\\s*/?\\s*>", Pattern.CASE_INSENSITIVE);

  private final ChatCalls chat;
  private final String instructions = ChatCalls.readPrompt("classification-" + PROMPT_VERSION);

  ChatClassificationAdapter(ChatCalls chat) {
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
  public IncidentClassification classify(IncidentText incident) {
    JsonNode answer = chat.ask(instructions, schema(), asData(incident));
    return new IncidentClassification(
        value(answer, "type", IncidentType.class),
        value(answer, "component", IncidentComponent.class),
        value(answer, "priority", IncidentPriority.class));
  }

  private static String asData(IncidentText incident) {
    return "<incident>\nTitle: "
        + ChatCalls.withoutMarks(MARK, incident.title())
        + "\n\nDescription:\n"
        + ChatCalls.withoutMarks(MARK, incident.startOfDescription(MAX_DESCRIPTION))
        + "\n</incident>";
  }

  private static <E extends Enum<E>> E value(JsonNode answer, String field, Class<E> catalogue) {
    JsonNode value = answer.path(field);
    return Arrays.stream(catalogue.getEnumConstants())
        .filter(candidate -> value.isString() && candidate.name().equals(value.asString()))
        .findFirst()
        .orElseThrow(() -> new ModelFailureException(Kind.INVALID_ANSWER));
  }

  private static Map<String, Object> schema() {
    Map<String, Object> fields = new LinkedHashMap<>();
    fields.put("type", oneOf(IncidentType.values()));
    fields.put("component", oneOf(IncidentComponent.values()));
    fields.put("priority", oneOf(IncidentPriority.values()));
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

  private static Map<String, Object> oneOf(Enum<?>[] catalogue) {
    return Map.of("type", "string", "enum", Arrays.stream(catalogue).map(Enum::name).toList());
  }
}
