package com.triageai.shared.error;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Builds every error body of the API, so all of them share one format. */
final class ProblemFactory {

  static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  static final String INTERNAL_ERROR = "INTERNAL_ERROR";

  private ProblemFactory() {}

  static ProblemDetail problem(HttpStatusCode status, String code, String detail) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setProperty("code", code);
    return problem;
  }

  static ProblemDetail validationProblem(String detail, List<FieldProblem> errors) {
    ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, VALIDATION_ERROR, detail);
    problem.setProperty("errors", errors);
    return problem;
  }

  /** Describes a failure that only has a status, without repeating any internal message. */
  static ProblemDetail fromStatus(HttpStatusCode statusCode) {
    HttpStatus status = HttpStatus.resolve(statusCode.value());
    if (status == null || status.is5xxServerError()) {
      return problem(statusCode, INTERNAL_ERROR, "Something went wrong. Try again later.");
    }
    return switch (status) {
      case BAD_REQUEST -> validationProblem("The request is not valid.", List.of());
      case UNAUTHORIZED -> problem(status, "UNAUTHENTICATED", "Log in to continue.");
      case FORBIDDEN -> problem(status, "ACCESS_DENIED", "Your role does not allow this action.");
      case NOT_FOUND -> problem(status, "NOT_FOUND", "There is nothing at this address.");
      case CONFLICT ->
          problem(
              status,
              "CONCURRENT_CHANGE",
              "Someone else changed this at the same time. Reload and try again.");
      default -> problem(status, status.name(), status.getReasonPhrase() + ".");
    };
  }
}
