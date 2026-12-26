package com.triageai.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
  private static final UUID ID = UUID.randomUUID();
  private static final String PASSWORD = "correct horse battery";

  @Mock private UserRepository users;
  @Mock private PasswordEncoder passwordEncoder;
  @Captor private ArgumentCaptor<UserEntity> saved;

  private UserService service;

  @BeforeEach
  void setUp() {
    service = new UserService(users, passwordEncoder, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  @DisplayName("AC-001-01: sign-up creates a USER with the email in lower case and a hash")
  void signUpCreatesUser() {
    given(passwordEncoder.encode(PASSWORD)).willReturn("hash");
    given(users.saveAndFlush(saved.capture())).willAnswer(call -> call.getArgument(0));

    AccountResponse account = service.signUp("Ana@Example.COM", PASSWORD);

    assertThat(account.email()).isEqualTo("broken-on-purpose@example.com");
    assertThat(account.role()).isEqualTo(Role.USER);
    assertThat(account.createdAt()).isEqualTo(NOW);
    assertThat(saved.getValue().getPasswordHash()).isEqualTo("hash");
  }

  @Test
  void signUpRejectsAnEmailInUse() {
    given(users.existsByEmail("ana@example.com")).willReturn(true);

    assertThatExceptionOfType(EmailAlreadyUsedException.class)
        .isThrownBy(() -> service.signUp("ANA@example.com", PASSWORD));
  }

  @Test
  void signUpRejectsAnEmailTakenAtTheSameMoment() {
    given(users.existsByEmail("ana@example.com")).willReturn(false, true);
    given(users.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("duplicate"));

    assertThatExceptionOfType(EmailAlreadyUsedException.class)
        .isThrownBy(() -> service.signUp("ana@example.com", PASSWORD));
  }

  @Test
  void signUpDoesNotDisguiseOtherDatabaseErrors() {
    given(users.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("other"));

    assertThatExceptionOfType(DataIntegrityViolationException.class)
        .isThrownBy(() -> service.signUp("ana@example.com", PASSWORD));
  }

  @Test
  @DisplayName("AC-001-09: the only ADMIN cannot lose the role")
  void theOnlyAdminKeepsTheRole() {
    UserEntity admin = storedUser(Role.ADMIN);
    given(users.findAdminsForUpdate()).willReturn(List.of(admin));

    assertThatExceptionOfType(LastAdminException.class)
        .isThrownBy(() -> service.changeRole(ID, Role.USER));
    assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
  }

  @Test
  void theOnlyAdminCanBeGivenTheSameRoleAgain() {
    UserEntity admin = storedUser(Role.ADMIN);
    given(users.findAdminsForUpdate()).willReturn(List.of(admin));

    assertThat(service.changeRole(ID, Role.ADMIN).role()).isEqualTo(Role.ADMIN);
  }

  @Test
  void anAdminCanLoseTheRoleWhileAnotherRemains() {
    UserEntity admin = storedUser(Role.ADMIN);
    given(users.findAdminsForUpdate())
        .willReturn(List.of(admin, new UserEntity("other@example.com", "hash", Role.ADMIN, NOW)));

    assertThat(service.changeRole(ID, Role.AGENT).role()).isEqualTo(Role.AGENT);
  }

  @Test
  void aRoleChangeUpdatesTheTimestamp() {
    UserEntity user = storedUser(Role.USER);

    service.changeRole(ID, Role.AGENT);

    assertThat(user.getUpdatedAt()).isEqualTo(NOW).isAfter(user.getCreatedAt());
  }

  @Test
  void anUnknownAccountCannotChangeRole() {
    assertThatExceptionOfType(UserNotFoundException.class)
        .isThrownBy(() -> service.changeRole(ID, Role.AGENT));
  }

  private UserEntity storedUser(Role role) {
    var user = new UserEntity("ana@example.com", "hash", role, NOW.minusSeconds(60));
    given(users.findById(ID)).willReturn(Optional.of(user));
    return user;
  }
}
