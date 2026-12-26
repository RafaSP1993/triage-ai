package com.triageai.user;

import static com.triageai.support.Accounts.PASSWORD;
import static com.triageai.support.Accounts.json;
import static com.triageai.support.Accounts.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.support.Accounts;
import com.triageai.support.PostgresContainer;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

/** Has its own database, because these tests depend on how many ADMINs exist. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class AdministrationIT {

  private static final String ADMIN = "admin@example.com";

  @Autowired private RestTestClient api;
  @Autowired private JdbcClient jdbc;
  @Autowired private UserService userService;

  private Accounts accounts;
  private UUID adminId;
  private String adminToken;

  @DynamicPropertySource
  static void ownDatabase(DynamicPropertyRegistry registry) {
    String url = PostgresContainer.createEmptyDatabase();
    registry.add("spring.datasource.url", () -> url);
    registry.add("spring.datasource.username", PostgresContainer::username);
    registry.add("spring.datasource.password", PostgresContainer::password);
  }

  @BeforeEach
  void startWithOneAdmin() {
    jdbc.sql("delete from app_user").update();
    accounts = new Accounts(api);
    adminId = userService.createAdmin(ADMIN, PASSWORD).id();
    adminToken = accounts.token(ADMIN);
  }

  @Test
  @DisplayName("AC-001-08: a new role applies from the next login")
  void aNewRoleAppliesFromTheNextLogin() {
    String email = uniqueEmail();
    UUID id = accounts.signUp(email);
    String oldToken = accounts.token(email);

    var changed = accounts.changeRole(id, "ADMIN", adminToken);

    assertThat(json(changed).get("role").asString()).isEqualTo("ADMIN");
    assertThat(accounts.get("/api/v1/users", oldToken).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(accounts.get("/api/v1/users", accounts.token(email)).getStatus())
        .isEqualTo(HttpStatus.OK);
  }

  @Test
  @DisplayName("AC-001-09: the only ADMIN gets 409 and keeps the role")
  void theOnlyAdminKeepsTheRole() {
    var result = accounts.changeRole(adminId, "USER", adminToken);

    assertThat(result.getStatus()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(result.getResponseBody()).contains("LAST_ADMIN");
    assertThat(userService.hasAdmin()).isTrue();
  }

  @RepeatedTest(5)
  @DisplayName("AC-001-09: two ADMINs who step down at the same time leave one")
  void simultaneousChangesLeaveOneAdmin() throws Exception {
    UUID secondId = accounts.signUp("second@example.com");
    accounts.changeRole(secondId, "ADMIN", adminToken);
    Callable<HttpStatus> first =
        () ->
            HttpStatus.valueOf(
                accounts.changeRole(adminId, "USER", adminToken).getStatus().value());
    Callable<HttpStatus> second =
        () ->
            HttpStatus.valueOf(
                accounts.changeRole(secondId, "USER", adminToken).getStatus().value());

    try (var executor = Executors.newFixedThreadPool(2)) {
      List<HttpStatus> statuses =
          executor.invokeAll(List.of(first, second)).stream().map(Future::resultNow).toList();

      assertThat(statuses).containsExactlyInAnyOrder(HttpStatus.OK, HttpStatus.CONFLICT);
    }
    assertThat(
            jdbc.sql("select count(*) from app_user where role = 'ADMIN'")
                .query(Long.class)
                .single())
        .isEqualTo(1);
  }

  @Test
  @DisplayName("AC-000-05: accounts are paginated and ordered by email")
  void accountsArePaginatedByEmail() {
    accounts.signUp("carla@example.com");
    accounts.signUp("berta@example.com");

    var page = json(accounts.get("/api/v1/users?page=1&size=2", adminToken));

    assertThat(page.get("totalItems").asInt()).isEqualTo(3);
    assertThat(page.get("page").asInt()).isEqualTo(1);
    assertThat(page.get("size").asInt()).isEqualTo(2);
    assertThat(page.get("items").size()).isEqualTo(1);
    assertThat(page.at("/items/0/email").asString()).isEqualTo("carla@example.com");
  }
}
