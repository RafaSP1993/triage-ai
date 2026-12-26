package com.triageai.user;

import com.triageai.shared.paging.PageResponse;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates accounts and manages their roles. */
@Service
public class UserService {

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

  /**
   * Returns one account.
   *
   * @throws UserNotFoundException if it does not exist
   */
  public AccountResponse getAccount(UUID accountId) {
    return users
        .findById(accountId)
        .map(AccountResponse::from)
        .orElseThrow(UserNotFoundException::new);
  }

  /**
   * Returns one page of all the accounts, ordered by email.
   *
   * @param page page number, from 0
   */
  public PageResponse<AccountResponse> listAccounts(int page, int size) {
    return PageResponse.from(
        users.findAll(PageRequest.of(page, size, Sort.by("email"))).map(AccountResponse::from));
  }

  /**
   * Changes the role of an account. The new role applies from the next login of that account,
   * because the current token keeps the old one.
   *
   * <p>Simultaneous changes wait for each other, so at least one ADMIN always remains.
   *
   * @throws UserNotFoundException if the account does not exist
   * @throws LastAdminException if it is the only ADMIN and the new role is a different one
   */
  @Transactional
  public AccountResponse changeRole(UUID accountId, Role newRole) {
    // The lock comes first: anything read before it could already be out of date.
    List<UserEntity> admins = users.findAdminsForUpdate();
    UserEntity user = users.findById(accountId).orElseThrow(UserNotFoundException::new);
    if (newRole != Role.ADMIN && admins.size() == 1 && admins.contains(user)) {
      throw new LastAdminException();
    }
    if (user.getRole() != newRole) {
      user.changeRole(newRole, clock.instant());
    }
    return AccountResponse.from(user);
  }

  /** Returns whether there is at least one ADMIN. */
  public boolean hasAdmin() {
    return users.existsByRole(Role.ADMIN);
  }

  /**
   * Creates an account with the role {@link Role#ADMIN}. Only for the startup: no endpoint may call
   * it.
   *
   * @throws EmailAlreadyUsedException if the email has an account, whatever its role
   */
  AccountResponse createAdmin(String email, String password) {
    return create(email, password, Role.ADMIN);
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
