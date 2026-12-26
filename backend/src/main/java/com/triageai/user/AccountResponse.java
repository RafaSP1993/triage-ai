package com.triageai.user;

import java.time.Instant;
import java.util.UUID;

/** What the API shows of an account. */
public record AccountResponse(UUID id, String email, Role role, Instant createdAt) {

  static AccountResponse from(UserEntity user) {
    return new AccountResponse(user.getId(), user.getEmail(), user.getRole(), user.getCreatedAt());
  }
}
