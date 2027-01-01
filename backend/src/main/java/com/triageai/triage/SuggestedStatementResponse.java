package com.triageai.triage;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** One step of a suggested solution, written by a model. */
public record SuggestedStatementResponse(
    String text,
    @Schema(description = "The incidents that it comes from, at least one")
        List<CitedCaseResponse> cases) {

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "SuggestedStatementResponse[cases=" + cases + "]";
  }
}
