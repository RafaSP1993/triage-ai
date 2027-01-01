package com.triageai.triage;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

/** The state of the suggested solution of an incident. */
public record SuggestionResponse(
    @Schema(description = "What happened with the last request") SuggestionStatus status,
    @Schema(
            nullable = true,
            description = "The last valid one, which can be older than the last request")
        @Nullable SuggestedSolutionResponse suggestion) {}
