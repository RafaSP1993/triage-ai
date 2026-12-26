package com.triageai.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record CreateUserRequest(
    @NotBlank(message = "is required")
        @Email(message = "must be a valid email address")
        @Size(max = 254, message = "must have at most 254 characters")
        @Pattern(regexp = "[^\\x00-\\x1F\\x7F]*", message = "must not contain control characters")
        String email,
    @NotNull(message = "is required")
        @Size(min = 12, max = 64, message = "must have between 12 and 64 characters")
        String password) {

  /** Keeps the password out of logs and error messages. */
  @Override
  public String toString() {
    return "CreateUserRequest[email=" + email + "]";
  }
}
