package com.triageai.triage;

/**
 * Thrown when the local embedding model cannot be used. What was prepared before stays, and the
 * work can be repeated later.
 */
public class EmbeddingUnavailableException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public EmbeddingUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
