package com.triageai.incident;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when an incident cannot go from its current status to the requested one. */
public class InvalidStatusChangeException extends ApiException {

  private static final long serialVersionUID = 1L;

  InvalidStatusChangeException() {
    super(
        HttpStatus.CONFLICT,
        "INVALID_STATUS_CHANGE",
        "This incident cannot change to that status.");
  }
}
