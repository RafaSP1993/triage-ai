package com.triageai.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Answers as Ollama does, with invented vectors of the size that the database expects. */
public final class FakeOllama implements AutoCloseable {

  public static final String MODEL = "qwen3-embedding:0.6b";
  public static final String CHAT_MODEL = "granite4.2:3b";

  private static final JsonMapper JSON = JsonMapper.shared();

  private final FakeServer server = new FakeServer(this::answer);
  private final List<String> texts = new CopyOnWriteArrayList<>();
  private volatile Function<String, float[]> vectors = FakeOllama::anyVector;
  private volatile int groupsBeforeFailing = Integer.MAX_VALUE;
  private final Set<String> downloaded = ConcurrentHashMap.newKeySet();
  private volatile boolean downloadWorks = true;
  // Not 5xx: an incident that nobody is testing fails at once instead of being tried again.
  private volatile Function<String, FakeServer.Answer> chat =
      incident -> FakeServer.Answer.status(400);

  public FakeOllama() {
    downloaded.addAll(List.of(MODEL, CHAT_MODEL));
  }

  /** The next groups of texts get their vectors and the following ones an error of the server. */
  public void failAfter(int groups) {
    groupsBeforeFailing = groups;
  }

  public void recover() {
    groupsBeforeFailing = Integer.MAX_VALUE;
  }

  /** Decides the vector of each text. */
  public void onEmbed(Function<String, float[]> answers) {
    vectors = answers;
  }

  /**
   * Goes back to vectors that only depend on the text, in directions that {@link Vectors} avoids.
   */
  public void embedAnything() {
    recover();
    vectors = FakeOllama::anyVector;
  }

  private static float[] anyVector(String text) {
    float[] vector = new float[Vectors.SIZE];
    vector[Math.floorMod(text.hashCode(), Vectors.RESERVED)] = 1;
    return vector;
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

  /** The models have to be downloaded before they can be used. */
  public void forgetModels() {
    downloaded.clear();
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
          json(Map.of("models", downloaded.stream().map(name -> Map.of("name", name)).toList()));
      case "/api/pull" -> {
        if (!downloadWorks) {
          yield FakeServer.Answer.status(500);
        }
        downloaded.add(JSON.readTree(request.body()).get("model").asString());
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
      return FakeServer.Answer.status(503);
    }
    List<float[]> answers = new ArrayList<>();
    for (JsonNode text : input) {
      texts.add(text.asString());
      answers.add(vectors.apply(text.asString()));
    }
    return json(Map.of("model", MODEL, "embeddings", answers));
  }

  private static FakeServer.Answer json(Object body) {
    return FakeServer.Answer.ok(JSON.writeValueAsString(body));
  }
}
