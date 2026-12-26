package com.triageai.user;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when a login fails. It never says whether the email or the password was wrong. */
public class InvalidCredentialsException extends ApiException {

  InvalidCredentialsException() {
    super(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "The email or the password is wrong.");
  }
}
