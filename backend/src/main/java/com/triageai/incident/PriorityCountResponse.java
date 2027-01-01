package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

/** How many incidents have a priority. */
public record PriorityCountResponse(
    @Schema(nullable = true, description = "Null for those not classified")
        @Nullable IncidentPriority priority,
    long count) {}
