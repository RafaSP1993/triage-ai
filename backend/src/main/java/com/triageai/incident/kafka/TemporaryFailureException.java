package com.triageai.incident.kafka;

import java.time.Duration;
import org.jspecify.annotations.Nullable;

/** Thrown when a server may answer if it is asked again. */
class TemporaryFailureException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** The wait that the server asked for, if it did. */
  private final @Nullable Duration retryAfter;

  TemporaryFailureException(@Nullable Duration retryAfter, @Nullable Throwable cause) {
    super(cause);
    this.retryAfter = retryAfter;
  }

  @Nullable Duration retryAfter() {
    return retryAfter;
  }
}
