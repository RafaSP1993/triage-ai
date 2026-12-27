package com.triageai.triage;

/**
 * Thrown when a model gives no valid answer. Its message never includes the incident, the answer or
 * the words of the provider, so it can be logged.
 */
public class ModelFailureException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final Kind kind;

  public ModelFailureException(Kind kind) {
    super(kind.text);
    this.kind = kind;
  }

  /** Returns what went wrong. */
  public Kind kind() {
    return kind;
  }

  /** What went wrong, which decides whether it makes sense to try again. */
  public enum Kind {
    /** Timeout, no connection, too many requests or an error of the server. The only temporary. */
    UNAVAILABLE("the model did not answer"),
    /** For example, a wrong key or an unknown model. */
    REJECTED("the provider rejected the request"),
    /** Not the expected JSON, or a value outside the catalogue. */
    INVALID_ANSWER("the answer was not valid"),
    /** The local model could not be downloaded. */
    DOWNLOAD_FAILED("the model could not be downloaded"),
    /** The application is stopping. */
    INTERRUPTED("the application is stopping");

    private final String text;

    Kind(String text) {
      this.text = text;
    }
  }
}
