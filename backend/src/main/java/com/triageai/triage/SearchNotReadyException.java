package com.triageai.triage;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when the similar cases of an incident cannot be searched yet. */
public class SearchNotReadyException extends ApiException {

  private static final long serialVersionUID = 1L;

  SearchNotReadyException() {
    super(HttpStatus.CONFLICT, "SEARCH_NOT_READY", "The similar incidents are not ready yet.");
  }
}
