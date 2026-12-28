package com.triageai.triage;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** The result of a search of similar incidents. */
public record SimilarIncidentsResponse(
    SimilarStatus status,
    @Schema(description = "The search ran, but there is no other resolved incident prepared")
        boolean nothingToCompare,
    @Schema(description = "At most five, the most similar first. Empty unless the status is READY")
        List<SimilarIncidentResponse> incidents) {

  static SimilarIncidentsResponse notReady(SimilarStatus status) {
    return new SimilarIncidentsResponse(status, false, List.of());
  }
}
