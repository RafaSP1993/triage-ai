package com.triageai.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

record LoginRequest(
    @NotBlank(message = "is required")
        @Pattern(regexp = "[^\\x00-\\x1F\\x7F]*", message = "must not contain control characters")
        String email,
    @NotEmpty(message = "is required") String password) {

  /** Keeps the password out of logs and error messages. */
  @Override
  public String toString() {
    return "LoginRequest[email=" + email + "]";
  }
}
