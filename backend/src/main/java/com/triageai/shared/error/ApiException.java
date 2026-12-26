package com.triageai.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a business rule rejects a request. Each feature extends it, so the shared handler can
 * build the response without knowing the feature.
 *
 * <p>The message reaches the client: it must not contain secrets or internal details.
 */
public abstract class ApiException extends RuntimeException {

  private final HttpStatus status;
  private final String code;

  protected ApiException(HttpStatus status, String code, String message) {
    super(message);
    this.status = status;
    this.code = code;
  }

  HttpStatus status() {
    return status;
  }

  String code() {
    return code;
  }
}
