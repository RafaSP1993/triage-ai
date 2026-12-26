package com.triageai.user;

import com.triageai.shared.security.AccountDirectory;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Creates accounts and manages their roles. */
@Service
public class UserService implements AccountDirectory {

  private final UserRepository users;
  private final PasswordEncoder passwordEncoder;
  private final Clock clock;

  UserService(UserRepository users, PasswordEncoder passwordEncoder, Clock clock) {
    this.users = users;
    this.passwordEncoder = passwordEncoder;
    this.clock = clock;
  }

  /**
   * Creates an account with the role {@link Role#USER}. The email is stored in lower case and only
   * the hash of the password is kept.
   *
   * <p>Runs without a transaction of its own, so no connection is held while hashing.
   *
   * @throws EmailAlreadyUsedException if the email has an account, in any letter case
   */
  public AccountResponse signUp(String email, String password) {
    return create(email, password, Role.USER);
  }

  /** Returns whether there is an account with this id. */
  @Override
  public boolean exists(UUID accountId) {
    return users.existsById(accountId);
  }

  private AccountResponse create(String email, String password, Role role) {
    String normalizedEmail = normalize(email);
    if (users.existsByEmail(normalizedEmail)) {
      throw new EmailAlreadyUsedException();
    }
    var user =
        new UserEntity(normalizedEmail, passwordEncoder.encode(password), role, clock.instant());
    try {
      return AccountResponse.from(users.saveAndFlush(user));
    } catch (DataIntegrityViolationException e) {
      // Another sign-up took the email after the check above.
      if (users.existsByEmail(normalizedEmail)) {
        throw new EmailAlreadyUsedException();
      }
      throw e;
    }
  }

  static String normalize(String email) {
    return email.toLowerCase(Locale.ROOT);
  }
}
