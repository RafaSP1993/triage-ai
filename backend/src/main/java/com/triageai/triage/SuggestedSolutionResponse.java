package com.triageai.triage;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

/** The last valid suggestion for an incident. */
public record SuggestedSolutionResponse(
    List<SuggestedStatementResponse> statements,
    String provider,
    String model,
    Instant createdAt,
    @Schema(description = "The title or the description changed after asking for it")
        boolean outdated) {}
