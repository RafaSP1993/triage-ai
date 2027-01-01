package com.triageai.triage;

import io.swagger.v3.oas.annotations.media.Schema;

/** What happened with the last request of a suggestion. */
@Schema(enumAsRef = true)
public enum SuggestionStatus {
  /** Nobody has asked for one. */
  NONE,
  /** The model is working on it. */
  GENERATING,
  /** The suggestion is the answer to this request. */
  COMPLETED,
  /** There were too few similar cases, or the model said that they do not answer the problem. */
  NOT_ENOUGH_EVIDENCE,
  /** The model answered, but without the citations that it needs. */
  NO_VALID_ANSWER,
  /** The model did not answer. */
  FAILED
}
