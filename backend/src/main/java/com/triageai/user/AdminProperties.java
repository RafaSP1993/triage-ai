package com.triageai.user;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Credentials of the first ADMIN. Read only while no ADMIN exists, so they are checked in {@link
 * AdminBootstrap} and not when they are bound.
 *
 * @param email from {@code ADMIN_EMAIL}. If both are blank, no ADMIN is created.
 * @param password from {@code ADMIN_PASSWORD}, with the same limits as in the sign-up
 */
@ConfigurationProperties("triage.admin")
record AdminProperties(String email, String password) {

  /** Keeps the password out of logs. */
  @Override
  public String toString() {
    return "AdminProperties[password=hidden]";
  }
}
