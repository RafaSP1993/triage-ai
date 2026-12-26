package com.triageai.incident;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when a USER edits their own incident after the work on it has started. */
public class IncidentNotOpenException extends ApiException {

  private static final long serialVersionUID = 1L;

  IncidentNotOpenException() {
    super(
        HttpStatus.CONFLICT,
        "INCIDENT_NOT_OPEN",
        "You can only edit an incident while it is open.");
  }
}
