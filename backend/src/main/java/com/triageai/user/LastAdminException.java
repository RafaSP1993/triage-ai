package com.triageai.user;

import com.triageai.shared.error.ApiException;
import org.springframework.http.HttpStatus;

/** Thrown when a role change would leave the application without any ADMIN. */
public class LastAdminException extends ApiException {

  LastAdminException() {
    super(
        HttpStatus.CONFLICT,
        "LAST_ADMIN",
        "This is the only administrator. Give the role to someone else first.");
  }
}
