package com.triageai.shared.error;

import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.InvalidFormatException;

/** Turns every exception that reaches the web layer into the shared error format. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
  private static final String INVALID_FIELDS = "Some fields are not valid.";
  private static final String INVALID_VALUE = "is not an accepted value";

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handleApiException(ApiException exception) {
    return ResponseEntity.status(exception.status())
        .body(ProblemFactory.problem(exception.status(), exception.code(), exception.getMessage()));
  }

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handleUnauthenticated(AuthenticationException exception) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
        .body(ProblemFactory.fromStatus(HttpStatus.UNAUTHORIZED));
  }

  /** Role checks run inside the controller call, so without this they would end as a 500. */
  @ExceptionHandler
  ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException exception) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(ProblemFactory.fromStatus(HttpStatus.FORBIDDEN));
  }

  @ExceptionHandler
  ResponseEntity<ProblemDetail> handleConcurrentChange(ConcurrencyFailureException exception) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ProblemFactory.fromStatus(HttpStatus.CONFLICT));
  }

  /**
   * Also handles {@link AuthenticationServiceException}: there the login itself broke, for example
   * because the database is down, so {@code 401} would be misleading.
   */
  @ExceptionHandler({Exception.class, AuthenticationServiceException.class})
  ResponseEntity<ProblemDetail> handleUnexpected(Exception exception) {
    log.error("Unexpected error", exception);
    return ResponseEntity.internalServerError()
        .body(ProblemFactory.fromStatus(HttpStatus.INTERNAL_SERVER_ERROR));
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException exception,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<FieldProblem> errors =
        exception.getBindingResult().getFieldErrors().stream()
            .map(error -> new FieldProblem(error.getField(), messageOf(error)))
            .sorted(FieldProblem.ORDER)
            .toList();
    return badRequest(errors);
  }

  @Override
  protected ResponseEntity<Object> handleHandlerMethodValidationException(
      HandlerMethodValidationException exception,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<FieldProblem> errors =
        exception.getParameterValidationResults().stream()
            .flatMap(result ->
                result.getResolvableErrors().stream()
                    .map(error ->
                        new FieldProblem(
                            fieldOf(result, error), String.valueOf(error.getDefaultMessage()))))
            .sorted(FieldProblem.ORDER)
            .toList();
    return badRequest(errors);
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException exception,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    if (exception.getCause() instanceof InvalidFormatException invalidFormat) {
      return badRequest(List.of(new FieldProblem(pathOf(invalidFormat), INVALID_VALUE)));
    }
    return ResponseEntity.badRequest()
        .body(ProblemFactory.validationProblem("The request body cannot be read.", List.of()));
  }

  /** Replaces Spring's own bodies, which can repeat internal names and have no code. */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception exception,
      @Nullable Object body,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    if (exception instanceof MethodArgumentTypeMismatchException mismatch) {
      return badRequest(List.of(new FieldProblem(mismatch.getName(), INVALID_VALUE)));
    }
    if (status.is5xxServerError()) {
      log.error("Unexpected error", exception);
    }
    return ResponseEntity.status(status).headers(headers).body(ProblemFactory.fromStatus(status));
  }

  private static ResponseEntity<Object> badRequest(List<FieldProblem> errors) {
    return ResponseEntity.badRequest()
        .body(ProblemFactory.validationProblem(INVALID_FIELDS, errors));
  }

  /** The error can be in the parameter itself or, if it is an object, in one of its fields. */
  private static String fieldOf(ParameterValidationResult result, MessageSourceResolvable error) {
    return error instanceof FieldError fieldError
        ? fieldError.getField()
        : String.valueOf(result.getMethodParameter().getParameterName());
  }

  private static String messageOf(FieldError error) {
    return error.isBindingFailure() ? INVALID_VALUE : String.valueOf(error.getDefaultMessage());
  }

  private static String pathOf(JacksonException exception) {
    return exception.getPath().stream()
        .map(JacksonException.Reference::getPropertyName)
        .map(String::valueOf)
        .collect(Collectors.joining("."));
  }
}
