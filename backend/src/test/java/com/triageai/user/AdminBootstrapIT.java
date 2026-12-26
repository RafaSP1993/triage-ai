package com.triageai.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.triageai.TriageAiApplication;
import com.triageai.shared.config.InvalidConfigurationException;
import com.triageai.support.PostgresContainer;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Starts the real application several times, each test on its own empty database. */
@ExtendWith(OutputCaptureExtension.class)
class AdminBootstrapIT {

  private static final String EMAIL = "admin@example.com";
  private static final String PASSWORD = "first admin password";

  private String databaseUrl;

  @BeforeEach
  void createDatabase() {
    databaseUrl = PostgresContainer.createEmptyDatabase();
  }

  @Test
  @DisplayName("AC-001-06, AC-001-07: the first start creates one ADMIN; later ones change nothing")
  void onlyTheFirstStartCreatesTheAdmin() {
    List<String> afterFirstStart;
    try (var application = start("Admin@Example.com", PASSWORD)) {
      LoginResponse login = application.getBean(AuthService.class).login(EMAIL, PASSWORD);
      assertThat(login.account().role()).isEqualTo(Role.ADMIN);
      afterFirstStart = accountsIn(application);
    }

    try (var application = start("another@example.com", "another password")) {
      assertThat(accountsIn(application)).hasSize(1).isEqualTo(afterFirstStart);
    }
  }

  @Test
  @DisplayName("AC-001-07: with an ADMIN, invalid admin variables are ignored")
  void variablesAreIgnoredOnceAnAdminExists() {
    start(EMAIL, PASSWORD).close();

    try (var application = start("not-an-email", "")) {
      assertThat(accountsIn(application)).hasSize(1);
    }
  }

  @Test
  void withoutVariablesItStartsAndWarns(CapturedOutput output) {
    try (var application = start("", "")) {
      assertThat(accountsIn(application)).isEmpty();
      assertThat(output).contains("There is no ADMIN");
    }
  }

  @ParameterizedTest
  @CsvSource({
    "'', long enough password, ADMIN_EMAIL",
    "admin@example.com, '', ADMIN_PASSWORD",
    "wrong-address, long enough password, ADMIN_EMAIL",
    "admin@example.com, too-short, ADMIN_PASSWORD"
  })
  void partialOrInvalidVariablesStopTheApplication(
      String email, String password, String variable, CapturedOutput output) {
    assertThatThrownBy(() -> start(email, password))
        .isInstanceOf(InvalidConfigurationException.class)
        .hasMessageContaining(variable);

    assertThat(output)
        .contains("APPLICATION FAILED TO START")
        .doesNotContain("long enough password", "wrong-address", "too-short");
  }

  @Test
  void anExistingAccountIsNeverPromoted() {
    try (var application = start("", "")) {
      application.getBean(UserService.class).signUp(EMAIL, PASSWORD);
    }

    assertThatThrownBy(() -> start(EMAIL, PASSWORD))
        .isInstanceOf(InvalidConfigurationException.class)
        .hasMessageContaining("ADMIN_EMAIL");

    try (var application = start("", "")) {
      assertThat(application.getBean(UserService.class).hasAdmin()).isFalse();
    }
  }

  private ConfigurableApplicationContext start(String email, String password) {
    return new SpringApplicationBuilder(TriageAiApplication.class)
        .web(WebApplicationType.SERVLET)
        .properties("server.port=0")
        .run(
            "--spring.datasource.url=" + databaseUrl,
            "--spring.datasource.username=" + PostgresContainer.username(),
            "--spring.datasource.password=" + PostgresContainer.password(),
            "--triage.admin.email=" + email,
            "--triage.admin.password=" + password);
  }

  private static List<String> accountsIn(ConfigurableApplicationContext application) {
    return application
        .getBean(JdbcClient.class)
        .sql("select id || email || role || password_hash || version from app_user")
        .query(String.class)
        .list();
  }
}
