package com.triageai.user;

import com.triageai.shared.security.AccessToken;
import java.time.Instant;

/** The result of a login. */
public record LoginResponse(String accessToken, Instant expiresAt, AccountResponse account) {

  static LoginResponse from(AccessToken token, UserEntity user) {
    return new LoginResponse(token.value(), token.expiresAt(), AccountResponse.from(user));
  }

  /** Keeps the token out of logs. */
  @Override
  public String toString() {
    return "LoginResponse[expiresAt=" + expiresAt + ", account=" + account + "]";
  }
}
