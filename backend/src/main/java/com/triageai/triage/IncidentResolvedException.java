package com.triageai.triage;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when a suggestion is asked for an incident that is already solved. */
public class IncidentResolvedException extends ApiException {

  private static final long serialVersionUID = 1L;

  IncidentResolvedException() {
    super(HttpStatus.CONFLICT, "INCIDENT_RESOLVED", "A resolved incident needs no suggestion.");
  }
}
