package com.triageai.triage.ai;

import java.time.Duration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * How the modules of Spring AI without their own client call a model. By default they wait for an
 * answer without a limit and repeat a failed call up to 10 times.
 */
final class RestCalls {

  private RestCalls() {}

  static RestClient.Builder withTimeout(Duration timeout) {
    var requests = new JdkClientHttpRequestFactory();
    requests.setReadTimeout(timeout);
    return RestClient.builder().requestFactory(requests);
  }

  /** Its own connection to the local server, so each model has its own time limit. */
  static OllamaApi ollama(OllamaConnectionDetails connection, Duration timeout) {
    return OllamaApi.builder()
        .baseUrl(connection.getBaseUrl())
        .restClientBuilder(withTimeout(timeout))
        .build();
  }

  /** The application repeats failed calls itself, the same way with every provider. */
  static RetryTemplate onlyOnce() {
    return new RetryTemplate(RetryPolicy.withMaxRetries(0));
  }
}
