package com.triageai.triage;

/** Whether the similar incidents of one can be searched. */
public enum SimilarStatus {
  /** The search ran. */
  READY,
  /** The text of the incident is waiting for the model. */
  PREPARING,
  /** The text has no vector and nobody is preparing it, usually because the model failed. */
  NOT_PREPARED
}
