package com.triageai.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtConfigTest {

  private static final Instant LOGIN = Instant.parse("2026-01-01T10:00:00Z");
  private static final UUID ACCOUNT = UUID.randomUUID();

  private final JwtConfig config = new JwtConfig();
  private final SecretKey key = config.jwtSigningKey(new SecurityProperties(""));
  private final TokenService tokens = new TokenService(config.jwtEncoder(key), at(LOGIN));

  @Test
  @DisplayName("AC-001-03: the token expires exactly 60 minutes after the login")
  void theTokenLastsSixtyMinutes() {
    AccessToken token = tokens.issue(ACCOUNT, "AGENT");

    Jwt decoded = decoderAt(LOGIN.plusSeconds(3599)).decode(token.value());

    assertThat(token.expiresAt()).isEqualTo(LOGIN.plusSeconds(3600));
    assertThat(decoded.getExpiresAt()).isEqualTo(token.expiresAt());
    assertThat(decoded.getSubject()).isEqualTo(ACCOUNT.toString());
    assertThat(decoded.getClaims())
        .containsOnlyKeys("iss", "sub", "iat", "exp", "role")
        .containsEntry("role", "AGENT");
  }

  @Test
  @DisplayName("AC-001-05: a token is rejected as soon as it expires")
  void anExpiredTokenIsRejectedWithoutTolerance() {
    String token = tokens.issue(ACCOUNT, "USER").value();

    assertThatExceptionOfType(JwtException.class)
        .isThrownBy(() -> decoderAt(LOGIN.plusSeconds(3601)).decode(token));
  }

  @Test
  void aTokenSignedWithAnotherKeyIsRejected() {
    SecretKey otherKey = config.jwtSigningKey(new SecurityProperties(""));
    String token =
        new TokenService(config.jwtEncoder(otherKey), at(LOGIN)).issue(ACCOUNT, "ADMIN").value();

    assertThatExceptionOfType(JwtException.class).isThrownBy(() -> decoderAt(LOGIN).decode(token));
    assertThatCode(() -> config.jwtDecoder(otherKey, at(LOGIN)).decode(token))
        .doesNotThrowAnyException();
  }

  private JwtDecoder decoderAt(Instant now) {
    return config.jwtDecoder(key, at(now));
  }

  private static Clock at(Instant now) {
    return Clock.fixed(now, ZoneOffset.UTC);
  }
}
