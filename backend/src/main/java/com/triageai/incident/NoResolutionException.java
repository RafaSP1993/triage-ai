package com.triageai.incident;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when correcting the resolution of an incident that was never resolved. */
public class NoResolutionException extends ApiException {

  private static final long serialVersionUID = 1L;

  NoResolutionException() {
    super(HttpStatus.CONFLICT, "NO_RESOLUTION", "This incident has no resolution to correct.");
  }
}
