package com.triageai.triage;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/**
 * Thrown when the incident was imported, so its values come from Jira and no model proposed them.
 */
public class ClassificationNotFoundException extends ApiException {

  private static final long serialVersionUID = 1L;

  ClassificationNotFoundException() {
    super(
        HttpStatus.NOT_FOUND,
        "CLASSIFICATION_NOT_FOUND",
        "This incident was imported, so it has no classification of its own.");
  }
}
