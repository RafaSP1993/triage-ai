package com.triageai.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import com.triageai.shared.paging.PageResponse;
import com.triageai.support.WebSliceTest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@WebSliceTest(UserController.class)
class UserControllerTest {

  private static final UUID ID = UUID.randomUUID();
  private static final AccountResponse ACCOUNT =
      new AccountResponse(ID, "ana@example.com", Role.USER, Instant.parse("2026-01-01T10:00:00Z"));

  @Autowired private MockMvcTester mvc;
  @MockitoBean private UserService userService;

  static Stream<String> tooShortOrTooLong() {
    return Stream.of("", "a".repeat(11), "a".repeat(65));
  }

  @ParameterizedTest
  @MethodSource("tooShortOrTooLong")
  void signUpRejectsAPasswordOutsideTheLimits(String password) {
    assertInvalid(signUp("ana@example.com", password), "password");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "ana", "ana@", "@example.com", "ana @example.com"})
  void signUpRejectsAnInvalidEmail(String email) {
    assertInvalid(signUp(email, "correct horse battery"), "email");
  }

  @Test
  void signUpNamesEveryMissingField() {
    var request =
        mvc.post().uri("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content("{}");

    assertInvalid(request, "email", "password");
  }

  @ParameterizedTest
  @CsvSource({"USER", "AGENT", "ADMIN"})
  @DisplayName("AC-000-03: every role can see its own account")
  void everyRoleSeesItsOwnAccount(String role) {
    given(userService.getAccount(ID)).willReturn(ACCOUNT);

    assertThat(mvc.get().uri("/api/v1/users/me").with(signedInAs(role)))
        .hasStatusOk()
        .bodyJson()
        .isStrictlyEqualTo(
            """
            {"id": "%s", "email": "ana@example.com", "role": "USER",
             "createdAt": "2026-01-01T10:00:00Z"}
            """
                .formatted(ID));
  }

  @Test
  @DisplayName("AC-000-02: account endpoints need a token")
  void accountEndpointsNeedAToken() {
    assertProblem(mvc.get().uri("/api/v1/users/me"), HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
    assertProblem(mvc.get().uri("/api/v1/users"), HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
    assertProblem(changeRole("AGENT"), HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
  }

  @ParameterizedTest
  @ValueSource(strings = {"USER", "AGENT"})
  @DisplayName("AC-000-03: only an ADMIN lists accounts and changes roles")
  void onlyAnAdminManagesAccounts(String role) {
    var list = mvc.get().uri("/api/v1/users").with(signedInAs(role));
    var change = changeRole("ADMIN").with(signedInAs(role));

    assertProblem(list, HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    assertProblem(change, HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    verifyNoInteractions(userService);
  }

  @Test
  @DisplayName("AC-000-05: a page has 20 items by default")
  void aPageHasTwentyItemsByDefault() {
    given(userService.listAccounts(0, 20))
        .willReturn(new PageResponse<>(List.of(ACCOUNT), 0, 20, 1));

    assertThat(mvc.get().uri("/api/v1/users").with(signedInAs("ADMIN")))
        .hasStatusOk()
        .bodyJson()
        .extractingPath("$.items[0].email")
        .isEqualTo("ana@example.com");
  }

  @ParameterizedTest
  @CsvSource({"size=101, size", "size=0, size", "page=-1, page", "page=2147483647, page"})
  @DisplayName("AC-000-05: a page has 100 items at most")
  void aPageOutsideTheLimitsIsRejected(String query, String field) {
    assertInvalid(mvc.get().uri("/api/v1/users?" + query).with(signedInAs("ADMIN")), field);
  }

  @Test
  void anAdminChangesARole() {
    given(userService.changeRole(ID, Role.AGENT)).willReturn(ACCOUNT);

    assertThat(changeRole("AGENT").with(signedInAs("ADMIN"))).hasStatusOk();
  }

  @Test
  void anUnknownRoleIsRejected() {
    assertInvalid(changeRole("OWNER").with(signedInAs("ADMIN")), "role");
  }

  @Test
  void anUnknownAccountIsNotFound() {
    given(userService.changeRole(any(), any())).willThrow(new UserNotFoundException());

    assertProblem(
        changeRole("AGENT").with(signedInAs("ADMIN")), HttpStatus.NOT_FOUND, "USER_NOT_FOUND");
  }

  private MockMvcRequestBuilder signUp(String email, String password) {
    return mvc.post()
        .uri("/api/v1/users")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password));
  }

  private MockMvcRequestBuilder changeRole(String role) {
    return mvc.put()
        .uri("/api/v1/users/{id}/role", ID)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"role\": \"%s\"}".formatted(role));
  }

  private static RequestPostProcessor signedInAs(String role) {
    return jwt()
        .jwt(token -> token.subject(ID.toString()))
        .authorities(new SimpleGrantedAuthority("ROLE_" + role));
  }

  private static void assertInvalid(MockMvcRequestBuilder request, String... fields) {
    var result = request.exchange();
    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_ERROR");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.errors[*].field")
        .asArray()
        .contains((Object[]) fields);
  }

  private static void assertProblem(MockMvcRequestBuilder request, HttpStatus status, String code) {
    var result = request.exchange();
    assertThat(result).hasStatus(status);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
  }
}
