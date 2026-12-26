package com.triageai.user;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when someone signs up with an email that already has an account, in any letter case. */
public class EmailAlreadyUsedException extends ApiException {

  EmailAlreadyUsedException() {
    super(HttpStatus.CONFLICT, "EMAIL_ALREADY_USED", "An account with this email already exists.");
  }
}
