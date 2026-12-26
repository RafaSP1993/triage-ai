package com.triageai.incident.kafka;

import tools.jackson.databind.JsonNode;

/** An incident as Jira sends it. Its fields are not checked yet. */
record JiraIssue(String key, JsonNode fields) {

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "JiraIssue[key=" + key + "]";
  }
}
