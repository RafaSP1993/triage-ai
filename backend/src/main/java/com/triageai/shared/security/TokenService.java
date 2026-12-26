package com.triageai.shared.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Issues the tokens that identify an account in every request. */
@Service
public class TokenService {

  static final String ISSUER = "triage-ai";
  static final String ROLE_CLAIM = "role";
  static final Duration LIFETIME = Duration.ofMinutes(60);

  private final JwtEncoder encoder;
  private final Clock clock;

  TokenService(JwtEncoder encoder, Clock clock) {
    this.encoder = encoder;
    this.clock = clock;
  }

  /**
   * Issues a token valid for 60 minutes. It holds the account id and the role, and no personal
   * data.
   *
   * <p>The role is fixed until the token expires: a role change applies from the next login.
   */
  public AccessToken issue(UUID accountId, String role) {
    // A JWT stores whole seconds.
    Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
    Instant expiresAt = issuedAt.plus(LIFETIME);
    var claims =
        JwtClaimsSet.builder()
            .issuer(ISSUER)
            .subject(accountId.toString())
            .claim(ROLE_CLAIM, role)
            .issuedAt(issuedAt)
            .expiresAt(expiresAt)
            .build();
    String value = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    return new AccessToken(value, expiresAt);
  }
}
