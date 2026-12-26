package com.triageai.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.support.ApiIntegrationTest;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;

@ApiIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class SignUpIT {

  @Autowired private RestTestClient api;
  @Autowired private JdbcClient jdbc;

  @Test
  @DisplayName("AC-001-02: a role in the sign-up request has no effect")
  void aRequestedRoleIsIgnored() {
    String email = uniqueEmail();

    var body = Map.of("email", email, "password", "correct horse battery", "role", "ADMIN");
    api.post()
        .uri("/api/v1/users")
        .body(body)
        .exchange()
        .expectStatus()
        .isCreated()
        .expectBody()
        .jsonPath("$.role")
        .isEqualTo("USER");

    assertThat(column("role", email)).isEqualTo("USER");
  }

  @Test
  @DisplayName("AC-001-10: the password never appears; only its Argon2id hash is stored")
  void thePasswordNeverAppears(CapturedOutput output) {
    String email = uniqueEmail();
    String password = "Never-Shown-" + UUID.randomUUID();

    String created = signUp(email, password).getResponseBody();
    String repeated = signUp(email, password).getResponseBody();
    String invalid = signUp("not-an-email", password).getResponseBody();
    String tooLong = signUp(uniqueEmail(), password + password).getResponseBody();

    assertThat(List.of(created, repeated, invalid, tooLong))
        .noneMatch(body -> body.contains("Never-Shown") || body.contains("argon2"));
    assertThat(output).doesNotContain("Never-Shown").doesNotContain("$argon2");
    assertThat(column("password_hash", email)).startsWith("$argon2id$v=19$m=19456,t=2,p=1$");
  }

  @Test
  void anEmailInUseIsRejectedInAnyLetterCase() {
    String email = uniqueEmail();
    signUp(email, "correct horse battery");

    var result = signUp(email.toUpperCase(Locale.ROOT), "correct horse battery");

    assertThat(result.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(result.getResponseBody()).contains("EMAIL_ALREADY_USED");
  }

  @Test
  void twoSimultaneousSignUpsCreateOneAccount() throws Exception {
    String email = uniqueEmail();
    Callable<Integer> attempt = () -> signUp(email, "correct horse battery").getStatus().value();

    try (var executor = Executors.newFixedThreadPool(2)) {
      List<Integer> statuses =
          executor.invokeAll(List.of(attempt, attempt)).stream().map(Future::resultNow).toList();

      assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "123456789012",
        "1234567890123456789012345678901234567890123456789012345678901234",
        "ñáéíóúñáéíóúñáéíóúñáéíóúñáéíóúñáéíóúñáéíóúñáéíóúñáéíóúñáéíóúñáéí"
      })
  @DisplayName("Passwords of 12 and 64 characters are accepted, also above 72 bytes")
  void passwordsAtTheLimitsAreAccepted(String password) {
    assertThat(signUp(uniqueEmail(), password).getStatus()).isEqualTo(HttpStatus.CREATED);
  }

  private EntityExchangeResult<String> signUp(String email, String password) {
    return api.post()
        .uri("/api/v1/users")
        .body(Map.of("email", email, "password", password))
        .exchange()
        .returnResult(String.class);
  }

  private String column(String column, String email) {
    return jdbc.sql("select " + column + " from app_user where email = ?")
        .param(email)
        .query(String.class)
        .single();
  }

  private static String uniqueEmail() {
    return "user-" + UUID.randomUUID() + "@example.com";
  }
}
