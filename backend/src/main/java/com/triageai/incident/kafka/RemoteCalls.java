package com.triageai.incident.kafka;

import java.time.Duration;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Repeats a request that failed for a reason that may pass. */
@Component
class RemoteCalls {

  private static final Logger log = LoggerFactory.getLogger(RemoteCalls.class);
  private static final int ATTEMPTS = 4;

  private final KafkaImportProperties properties;

  RemoteCalls(KafkaImportProperties properties) {
    this.properties = properties;
  }

  /**
   * Returns the answer of the first attempt that works.
   *
   * @param server name for the messages
   * @throws KafkaImportStoppedException if every attempt fails
   */
  <T> T call(String server, Supplier<T> request) {
    Duration delay = properties.retryDelay();
    for (int attempt = 1; ; attempt++) {
      try {
        return request.get();
      } catch (TemporaryFailureException e) {
        if (attempt == ATTEMPTS) {
          throw new KafkaImportStoppedException(
              server + " did not answer after " + ATTEMPTS + " attempts.", e);
        }
        Duration wait = shortest(e.retryAfter() == null ? delay : e.retryAfter());
        log.warn("{} did not answer. Trying again in {} s.", server, wait.toSeconds());
        pause(wait);
        delay = delay.multipliedBy(2);
      }
    }
  }

  private Duration shortest(Duration wait) {
    return wait.compareTo(properties.maxRetryDelay()) < 0 ? wait : properties.maxRetryDelay();
  }

  private static void pause(Duration wait) {
    try {
      Thread.sleep(wait);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new KafkaImportStoppedException("The import was interrupted.", e);
    }
  }
}
