package com.triageai.support;

import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Signs up and logs in through the API, as a client would. */
public final class Accounts {

  public static final String PASSWORD = "correct horse battery";

  private static final JsonMapper JSON = JsonMapper.shared();

  private final RestTestClient api;

  public Accounts(RestTestClient api) {
    this.api = api;
  }

  public static String uniqueEmail() {
    return "user-" + UUID.randomUUID() + "@example.com";
  }

  /** Creates a USER and returns its id. */
  public UUID signUp(String email) {
    var result = post("/api/v1/users", email, PASSWORD);
    return UUID.fromString(json(result).get("id").asString());
  }

  public EntityExchangeResult<String> login(String email, String password) {
    return post("/api/v1/auth/login", email, password);
  }

  /** Logs in and returns the token. */
  public String token(String email) {
    return json(login(email, PASSWORD)).get("accessToken").asString();
  }

  public EntityExchangeResult<String> get(String path, String token) {
    return api.get()
        .uri(path)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .returnResult(String.class);
  }

  /** Sends a body with a token. */
  public EntityExchangeResult<String> send(
      HttpMethod method, String path, Object body, String token) {
    return api.method(method)
        .uri(path)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .body(body)
        .exchange()
        .returnResult(String.class);
  }

  public EntityExchangeResult<String> changeRole(UUID accountId, String role, String token) {
    return api.put()
        .uri("/api/v1/users/{id}/role", accountId)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .body(Map.of("role", role))
        .exchange()
        .returnResult(String.class);
  }

  public static JsonNode json(EntityExchangeResult<String> result) {
    return JSON.readTree(result.getResponseBody());
  }

  private EntityExchangeResult<String> post(String path, String email, String password) {
    return api.post()
        .uri(path)
        .body(Map.of("email", email, "password", password))
        .exchange()
        .returnResult(String.class);
  }
}
