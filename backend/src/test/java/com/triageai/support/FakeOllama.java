package com.triageai.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Answers as Ollama does, with invented vectors of the size that the database expects. */
public final class FakeOllama implements AutoCloseable {

  public static final String MODEL = "qwen3-embedding:0.6b";
  public static final String CHAT_MODEL = "granite4.2:3b";

  private static final JsonMapper JSON = JsonMapper.shared();

  private final FakeServer server = new FakeServer(this::answer);
  private final List<String> texts = new ArrayList<>();
  private int groupsBeforeFailing = Integer.MAX_VALUE;
  private volatile boolean downloaded = true;
  private volatile boolean downloadWorks = true;
  // Not 5xx: an incident that nobody is testing fails at once instead of being tried again.
  private volatile Function<String, FakeServer.Answer> chat =
      incident -> FakeServer.Answer.status(400);

  /** The next groups work and the following ones do not. */
  public void failAfter(int groups) {
    groupsBeforeFailing = groups;
  }

  public void recover() {
    groupsBeforeFailing = Integer.MAX_VALUE;
  }

  /** Decides the answer of the chat model from the message with the incident. */
  public void onChat(Function<String, FakeServer.Answer> answers) {
    chat = answers;
  }

  /** The answer of the chat model with any text. */
  public static FakeServer.Answer says(String text) {
    return json(
        Map.of(
            "model",
            CHAT_MODEL,
            "message",
            Map.of("role", "assistant", "content", text),
            "done",
            true));
  }

  /** The answer of the chat model with the three values. */
  public static FakeServer.Answer classifies(String type, String component, String priority) {
    return says(
        JSON.writeValueAsString(
            Map.of("type", type, "component", component, "priority", priority)));
  }

  public void failDownloads() {
    downloadWorks = false;
  }

  /** The model has to be downloaded before it can be used. */
  public void forgetModel() {
    downloaded = false;
  }

  /** Returns the texts prepared since the last call. */
  public List<String> takeTexts() {
    var taken = List.copyOf(texts);
    texts.clear();
    return taken;
  }

  public String url() {
    return server.url();
  }

  public List<FakeServer.Request> requests() {
    return server.requests();
  }

  public List<String> paths() {
    return server.requests().stream().map(FakeServer.Request::path).toList();
  }

  @Override
  public void close() {
    server.close();
  }

  private FakeServer.Answer answer(FakeServer.Request request) {
    return switch (request.path()) {
      case "/api/tags" ->
          json(
              Map.of(
                  "models",
                  downloaded
                      ? List.of(Map.of("name", MODEL), Map.of("name", CHAT_MODEL))
                      : List.of()));
      case "/api/pull" -> {
        if (!downloadWorks) {
          yield FakeServer.Answer.status(500);
        }
        downloaded = true;
        yield json(Map.of("status", "success"));
      }
      case "/api/embed" -> embed(JSON.readTree(request.body()).get("input"));
      case "/api/chat" ->
          chat.apply(JSON.readTree(request.body()).at("/messages/1/content").asString());
      default -> FakeServer.Answer.status(404);
    };
  }

  private FakeServer.Answer embed(JsonNode input) {
    if (groupsBeforeFailing-- <= 0) {
      // Not 5xx: Spring AI would try again for a long time.
      return FakeServer.Answer.status(400);
    }
    List<float[]> vectors = new ArrayList<>();
    for (JsonNode text : input) {
      texts.add(text.asString());
      float[] vector = new float[1024];
      vector[Math.floorMod(text.asString().hashCode(), vector.length)] = 1;
      vectors.add(vector);
    }
    return json(Map.of("model", MODEL, "embeddings", vectors));
  }

  private static FakeServer.Answer json(Object body) {
    return FakeServer.Answer.ok(JSON.writeValueAsString(body));
  }
}
