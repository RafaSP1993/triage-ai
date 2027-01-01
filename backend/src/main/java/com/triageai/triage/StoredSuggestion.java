package com.triageai.triage;

import java.time.Instant;
import java.util.List;

/**
 * The last valid suggestion, as it is stored.
 *
 * @param textHash of the text of the incident that the model read
 */
record StoredSuggestion(
    String textHash,
    String provider,
    String model,
    Instant createdAt,
    List<SuggestedStatementResponse> statements) {}
