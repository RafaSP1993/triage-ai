package com.triageai.user;

import java.util.List;
import org.springframework.security.core.userdetails.User;

/** Carries the account through Spring Security's password check, so it is read only once. */
class AccountPrincipal extends User {

  private static final long serialVersionUID = 1L;

  private final transient UserEntity user;

  AccountPrincipal(UserEntity user) {
    super(user.getEmail(), user.getPasswordHash(), List.of());
    this.user = user;
  }

  UserEntity user() {
    return user;
  }
}
