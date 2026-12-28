package com.triageai.triage.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;

import com.triageai.support.FakeOllama;
import com.triageai.support.FakeServer;
import com.triageai.support.FakeServer.Answer;
import com.triageai.triage.ModelFailureException;
import com.triageai.triage.ModelFailureException.Kind;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;

class OllamaEmbeddingAdapterTest {

  @Test
  void returnsOneVectorForEachTextInOrder() {
    try (var ollama = new FakeOllama()) {
      ollama.onEmbed(text -> new float[] {text.length()});

      assertThat(adapter(ollama.url(), Duration.ofSeconds(10)).embed(List.of("a", "bcd")))
          .containsExactly(new float[] {1}, new float[] {3});
    }
  }

  @ParameterizedTest
  @CsvSource({"500, UNAVAILABLE", "503, UNAVAILABLE", "400, REJECTED", "404, REJECTED"})
  @DisplayName("AC-000-08: tells the failures that are worth another attempt")
  void classifiesTheFailures(int status, Kind kind) {
    try (var server = new FakeServer(request -> Answer.status(status))) {
      assertFails(server.url(), Duration.ofSeconds(10), kind);
      assertThat(server.requests()).hasSize(1);
    }
  }

  @Test
  @DisplayName("AC-000-08: does not wait for an answer without a limit")
  void hasATimeLimit() {
    var released = new CountDownLatch(1);
    try (var server =
        new FakeServer(request -> {
          await().until(() -> released.getCount() == 0);
          return Answer.status(500);
        })) {
      assertFails(server.url(), Duration.ofMillis(100), Kind.UNAVAILABLE);
      released.countDown();
    }
  }

  @Test
  void aServerThatIsOffIsAFailureToo() {
    assertFails("http://localhost:1", Duration.ofSeconds(10), Kind.UNAVAILABLE);
  }

  private static void assertFails(String url, Duration timeout, Kind kind) {
    assertThatExceptionOfType(ModelFailureException.class)
        .isThrownBy(() -> adapter(url, timeout).embed(List.of("Private text")))
        .satisfies(failure -> assertThat(failure.kind()).isEqualTo(kind))
        .withMessageNotContaining("Private");
  }

  private static OllamaEmbeddingAdapter adapter(String url, Duration timeout) {
    OllamaConnectionDetails connection = () -> url;
    var properties = new EmbeddingProperties(FakeOllama.MODEL, timeout);
    return new OllamaEmbeddingAdapter(
        new OllamaEmbeddingConfig().ollamaEmbeddingModel(connection, properties),
        connection,
        properties);
  }
}
