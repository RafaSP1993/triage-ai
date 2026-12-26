package com.triageai.shared.security;

import java.util.List;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Reads the role of a valid token and rejects it if its account no longer exists. */
@Component
class AccountAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

  private final AccountDirectory accounts;

  AccountAuthenticationConverter(AccountDirectory accounts) {
    this.accounts = accounts;
  }

  @Override
  public AbstractAuthenticationToken convert(Jwt token) {
    if (!accounts.exists(UUID.fromString(token.getSubject()))) {
      throw new InvalidBearerTokenException("The account no longer exists");
    }
    String role = token.getClaimAsString(TokenService.ROLE_CLAIM);
    return new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
  }
}
