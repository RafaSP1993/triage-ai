package com.triageai.triage;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown by a request while the model works on another one for the same incident. */
public class SuggestionInProgressException extends ApiException {

  private static final long serialVersionUID = 1L;

  SuggestionInProgressException() {
    super(
        HttpStatus.CONFLICT, "SUGGESTION_IN_PROGRESS", "A suggestion is already being generated.");
  }
}
