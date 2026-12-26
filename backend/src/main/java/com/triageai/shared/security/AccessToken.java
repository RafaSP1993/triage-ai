package com.triageai.shared.security;

import java.time.Instant;

/** A signed token and the moment it stops being valid. */
public record AccessToken(String value, Instant expiresAt) {

  /** Keeps the token out of logs. */
  @Override
  public String toString() {
    return "AccessToken[expiresAt=" + expiresAt + "]";
  }
}
