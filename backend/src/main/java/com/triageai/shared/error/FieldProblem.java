package com.triageai.shared.error;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.util.Comparator;

/** One invalid field of a request. */
public record FieldProblem(
    @Schema(requiredMode = RequiredMode.REQUIRED) String field,
    @Schema(requiredMode = RequiredMode.REQUIRED) String message) {

  /** Bean Validation reports problems in no fixed order; the API always sorts them. */
  static final Comparator<FieldProblem> ORDER =
      Comparator.comparing(FieldProblem::field).thenComparing(FieldProblem::message);
}
