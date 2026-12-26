package com.triageai.user;

import static com.triageai.support.Accounts.json;
import static com.triageai.support.Accounts.uniqueEmail;
import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.support.Accounts;
import com.triageai.support.ApiIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;

@ApiIntegrationTest
class AccountIT {

  @Autowired private RestTestClient api;
  @Autowired private JdbcClient jdbc;

  @Test
  void anAccountIsVisibleUntilItIsDeleted() {
    var accounts = new Accounts(api);
    String email = uniqueEmail();
    accounts.signUp(email);
    String token = accounts.token(email);

    assertThat(json(accounts.get("/api/v1/users/me", token)).get("email").asString())
        .isEqualTo(email);

    jdbc.sql("delete from app_user where email = ?").param(email).update();

    assertThat(accounts.get("/api/v1/users/me", token).getStatus())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
  }
}
