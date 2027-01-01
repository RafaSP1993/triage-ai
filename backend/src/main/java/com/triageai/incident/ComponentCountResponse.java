package com.triageai.incident;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

/** How many incidents belong to a component. */
public record ComponentCountResponse(
    @Schema(nullable = true, description = "Null for those not classified")
        @Nullable IncidentComponent component,
    long count) {}
