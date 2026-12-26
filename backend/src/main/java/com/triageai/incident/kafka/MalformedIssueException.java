package com.triageai.incident.kafka;

/** Thrown when an incident of Jira lacks a value or has one that is not known. */
class MalformedIssueException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Names the field and never its value, because the message is logged. */
  MalformedIssueException(String field) {
    super("The field " + field + " is missing or not valid");
  }
}
