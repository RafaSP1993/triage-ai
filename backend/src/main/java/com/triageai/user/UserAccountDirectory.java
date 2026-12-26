package com.triageai.user;

import com.triageai.shared.security.AccountDirectory;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
class UserAccountDirectory implements AccountDirectory {

  private final UserRepository users;

  UserAccountDirectory(UserRepository users) {
    this.users = users;
  }

  @Override
  public boolean exists(UUID accountId) {
    return users.existsById(accountId);
  }
}
