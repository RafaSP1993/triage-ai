package com.triageai.user;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when there is no account with the requested id. */
public class UserNotFoundException extends ApiException {

  UserNotFoundException() {
    super(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "This account does not exist.");
  }
}
