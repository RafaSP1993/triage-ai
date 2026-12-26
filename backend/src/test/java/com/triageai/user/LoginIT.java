package com.triageai.user;

import static com.triageai.support.Accounts.PASSWORD;
import static com.triageai.support.Accounts.json;
import static com.triageai.support.Accounts.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.support.Accounts;
import com.triageai.support.ApiIntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.client.RestTestClient;

@ApiIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class LoginIT {

  @Autowired private RestTestClient api;

  private Accounts accounts;

  @BeforeEach
  void setUp() {
    accounts = new Accounts(api);
  }

  @Test
  @DisplayName("AC-001-01, AC-001-03: a new account can log in, in any letter case, for 60 minutes")
  void aNewAccountCanLogIn() {
    String email = uniqueEmail();
    accounts.signUp(email);

    var body = json(accounts.login(email.toUpperCase(Locale.ROOT), PASSWORD));

    assertThat(body.at("/account/email").asString()).isEqualTo(email);
    assertThat(body.at("/account/role").asString()).isEqualTo("USER");
    assertThat(Duration.between(Instant.now(), Instant.parse(body.get("expiresAt").asString())))
        .isBetween(Duration.ofMinutes(59), Duration.ofMinutes(60));
  }

  @Test
  @DisplayName("AC-001-04: a wrong password and an unknown email give the same answer")
  void bothFailuresLookTheSame() {
    String email = uniqueEmail();
    accounts.signUp(email);

    var wrongPassword = accounts.login(email, "wrong horse battery");
    var unknownEmail = accounts.login(uniqueEmail(), "wrong horse battery");

    assertThat(wrongPassword.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(unknownEmail.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(wrongPassword.getResponseBody())
        .contains("INVALID_CREDENTIALS")
        .isEqualTo(unknownEmail.getResponseBody());
  }

  @Test
  @DisplayName("AC-001-10: a login never logs the password or the token, nor returns the password")
  void aLoginLeaksNothing(CapturedOutput output) {
    String email = uniqueEmail();
    accounts.signUp(email);

    var result = accounts.login(email, PASSWORD);
    accounts.login(email, "Never-Shown-Wrong");

    assertThat(result.getResponseBody()).doesNotContain(PASSWORD).doesNotContain("argon2");
    assertThat(output)
        .doesNotContain(PASSWORD)
        .doesNotContain("Never-Shown")
        .doesNotContain(json(result).get("accessToken").asString());
  }

  @Test
  void aCharacterThatPostgresCannotStoreIsAValidationError() {
    var result = accounts.login("a\u0000b@example.com", PASSWORD);

    assertThat(result.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
  }
}
