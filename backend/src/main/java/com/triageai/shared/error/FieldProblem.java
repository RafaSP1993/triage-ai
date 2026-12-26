package com.triageai.shared.error;

import java.util.Comparator;

/** One invalid field of a request. */
public record FieldProblem(String field, String message) {

  /** Bean Validation reports problems in no fixed order; the API always sorts them. */
  static final Comparator<FieldProblem> ORDER =
      Comparator.comparing(FieldProblem::field).thenComparing(FieldProblem::message);
}
