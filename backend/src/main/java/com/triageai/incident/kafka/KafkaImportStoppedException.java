package com.triageai.incident.kafka;

/**
 * Thrown when Jira or the Git server keeps failing and the import cannot go on. The incidents saved
 * before stay. The message is meant for the person who started the import.
 */
public class KafkaImportStoppedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  KafkaImportStoppedException(String message, Throwable cause) {
    super(message, cause);
  }
}
