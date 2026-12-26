package com.triageai.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.AbstractStringAssert;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@DisplayName("AC-000-04: every failure is Problem Details with a stable code and no internals")
class ApiExceptionHandlerTest {

  private final MockMvcTester mvc =
      MockMvcTester.of(
          List.of(new FailingController()),
          builder -> builder.setControllerAdvice(new ApiExceptionHandler()).build());

  @Test
  void aBusinessRuleKeepsItsStatusCodeAndMessage() {
    assertProblem(mvc.get().uri("/rule").exchange(), HttpStatus.CONFLICT, "BROKEN_RULE")
        .contains("The rule says no.");
  }

  @Test
  void anUnexpectedErrorHidesItsMessage() {
    assertProblem(
            mvc.get().uri("/crash").exchange(), HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR")
        .doesNotContain("select secret", "IllegalStateException", "com.triageai");
  }

  @Test
  void aBrokenLoginServiceIsNotTheFaultOfTheUser() {
    assertProblem(
            mvc.get().uri("/broken-login").exchange(),
            HttpStatus.INTERNAL_SERVER_ERROR,
            "INTERNAL_ERROR")
        .doesNotContain("connection refused");
  }

  @Test
  void aConcurrentChangeIsAConflict() {
    assertProblem(
        mvc.get().uri("/concurrent").exchange(), HttpStatus.CONFLICT, "CONCURRENT_CHANGE");
  }

  @Test
  void invalidFieldsAreListedInOrder() {
    MvcTestResult result = post("{\"name\": \" \", \"colour\": \"RED\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.errors[*].field")
        .asArray()
        .containsExactly("name", "size");
  }

  @Test
  void anUnknownEnumValueNamesTheFieldButNotTheJavaType() {
    MvcTestResult result = post("{\"name\": \"a\", \"size\": \"1\", \"colour\": \"PINK\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR")
        .doesNotContain("PINK", "Colour");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("colour");
  }

  @Test
  void aBrokenBodyIsAValidationError() {
    assertProblem(post("{\"name\":"), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR")
        .doesNotContain("jackson", "Unexpected end");
  }

  @Test
  void anInvalidParameterNamesTheParameter() {
    MvcTestResult result = mvc.get().uri("/list?size=101").exchange();

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("size");
  }

  @Test
  void aParameterOfTheWrongTypeNamesTheParameter() {
    MvcTestResult result = mvc.get().uri("/items/not-a-uuid").exchange();

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR")
        .doesNotContain("java.util.UUID");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("id");
  }

  @Test
  void aWrongMethodSaysWhichOnesAreAllowed() {
    MvcTestResult result = mvc.delete().uri("/rule").exchange();

    assertProblem(result, HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED");
    assertThat(result).headers().hasValue("Allow", "GET");
  }

  private MvcTestResult post(String body) {
    return mvc.post()
        .uri("/items")
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)
        .exchange();
  }

  private static AbstractStringAssert<?> assertProblem(
      MvcTestResult result, HttpStatus status, String code) {
    assertThat(result)
        .hasStatus(status)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status.value());
    return assertThat(result).bodyText();
  }

  enum Colour {
    RED
  }

  record Item(@NotBlank String name, @NotBlank String size, Colour colour) {}

  static class BrokenRuleException extends ApiException {
    BrokenRuleException() {
      super(HttpStatus.CONFLICT, "BROKEN_RULE", "The rule says no.");
    }
  }

  @RestController
  static class FailingController {

    @GetMapping("/rule")
    void rule() {
      throw new BrokenRuleException();
    }

    @GetMapping("/crash")
    void crash() {
      throw new IllegalStateException("select secret from app_user");
    }

    @GetMapping("/broken-login")
    void brokenLogin() {
      throw new InternalAuthenticationServiceException("connection refused");
    }

    @GetMapping("/concurrent")
    void concurrent() {
      throw new OptimisticLockingFailureException("row was updated by another transaction");
    }

    @PostMapping("/items")
    void create(@Valid @RequestBody Item item) {}

    @GetMapping("/items/{id}")
    void read(@PathVariable UUID id) {}

    @GetMapping("/list")
    void list(@RequestParam @Max(100) int size) {}
  }
}
