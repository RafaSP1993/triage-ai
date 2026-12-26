package com.triageai.incident.kafka;

import java.util.Map;

/** How many incidents the import read, and what it did with them. */
public record ImportSummary(
    int read,
    int created,
    int updated,
    int unchanged,
    Map<SkipReason, Integer> skipped,
    int failed) {

  public ImportSummary {
    skipped = Map.copyOf(skipped);
  }
}
