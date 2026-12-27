package com.triageai.triage;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown by a retry when the classification has not failed, or someone else retried it first. */
public class ClassificationNotFailedException extends ApiException {

  private static final long serialVersionUID = 1L;

  ClassificationNotFailedException() {
    super(
        HttpStatus.CONFLICT,
        "CLASSIFICATION_NOT_FAILED",
        "Only a failed classification can be tried again.");
  }
}
