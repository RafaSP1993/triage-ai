package com.triageai.incident;

/** Limits of the text that people write. */
final class IncidentLimits {

  static final int MAX_TITLE = 255;
  static final int MAX_LONG_TEXT = 32_767;
  static final int MAX_SEARCH = 200;

  /** PostgreSQL cannot store the character U+0000. */
  static final String STORABLE = "[^\\x00]*";

  static final String REQUIRED = "is required";
  static final String TOO_LONG = "must have at most {max} characters";
  static final String NOT_STORABLE = "must not contain the null character";

  private IncidentLimits() {}
}
