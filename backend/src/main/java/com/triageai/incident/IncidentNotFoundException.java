package com.triageai.incident;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Thrown when there is no incident with the given id, or the caller may not know that there is one.
 */
public class IncidentNotFoundException extends ApiException {

  private static final long serialVersionUID = 1L;

  IncidentNotFoundException() {
    super(HttpStatus.NOT_FOUND, "INCIDENT_NOT_FOUND", "This incident does not exist.");
  }
}
