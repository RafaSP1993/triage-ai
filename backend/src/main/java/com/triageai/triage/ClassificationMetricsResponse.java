package com.triageai.triage;

import io.swagger.v3.oas.annotations.media.Schema;

/** How the automatic classification is going. */
public record ClassificationMetricsResponse(
    long pending,
    long failed,
    @Schema(description = "Finished proposals, reviewed by an agent or not") long proposals,
    @Schema(description = "Proposals whose type an agent changed") long correctedType,
    @Schema(description = "Proposals whose component an agent changed") long correctedComponent,
    @Schema(description = "Proposals whose priority an agent changed") long correctedPriority) {}
