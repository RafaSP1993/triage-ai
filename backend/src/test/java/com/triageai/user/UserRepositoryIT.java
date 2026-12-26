package com.triageai.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.triageai.support.PostgresContainer;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresContainer.class)
class UserRepositoryIT {

  private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

  @Autowired private UserRepository users;
  @Autowired private JdbcClient jdbc;

  @Test
  void theDatabaseRejectsARepeatedEmail() {
    users.saveAndFlush(user("repeated@example.com", Role.USER));

    assertThatThrownBy(() -> users.saveAndFlush(user("repeated@example.com", Role.AGENT)))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uq_app_user_email");
  }

  @ParameterizedTest
  @CsvSource({
    "Upper@example.com, USER, ck_app_user_email_lower_case",
    "role@example.com, OWNER, ck_app_user_role"
  })
  void theDatabaseRejectsValuesTheApplicationNeverWrites(
      String email, String role, String constraint) {
    var insert =
        jdbc.sql(
                """
                insert into app_user
                  (id, email, password_hash, role, created_at, updated_at, version)
                values (:id, :email, 'hash', :role, now(), now(), 0)
                """)
            .param("id", UUID.randomUUID())
            .param("email", email)
            .param("role", role);

    assertThatThrownBy(insert::update)
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining(constraint);
  }

  @Test
  void onlyAdminsAreLockedForARoleChange() {
    UserEntity admin = users.saveAndFlush(user("lock-admin@example.com", Role.ADMIN));
    UserEntity agent = users.saveAndFlush(user("lock-agent@example.com", Role.AGENT));

    assertThat(users.findAdminsForUpdate()).contains(admin).doesNotContain(agent);
  }

  private static UserEntity user(String email, Role role) {
    return new UserEntity(email, "hash", role, NOW);
  }
}
