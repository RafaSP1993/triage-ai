package com.triageai.triage;

import io.swagger.v3.oas.annotations.media.Schema;

/** How far the classification of an incident has got. */
@Schema(enumAsRef = true)
public enum ClassificationStatus {
  /** Waiting for the model. */
  PENDING,
  /** The values are those of the model. */
  COMPLETED,
  /** The model gave no valid answer. */
  FAILED,
  /** The values are those of a person, and no model changes them. */
  CORRECTED
}
