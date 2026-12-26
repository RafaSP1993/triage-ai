package com.triageai.shared.security;

import com.triageai.support.ApiIntegrationTest;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@ApiIntegrationTest
class AccessControlIT {

  @Autowired private RestTestClient api;
  @Autowired private TokenService tokens;

  @ParameterizedTest
  @ValueSource(strings = {"/", "/api/v1/users", "/api/v1/unknown", "/actuator", "/actuator/env"})
  @DisplayName("AC-000-02: without a token, only public addresses answer")
  void everythingElseIsClosed(String path) {
    expectUnauthenticated(api.get().uri(path));
  }

  @Test
  @DisplayName("AC-000-02: health is public")
  void healthIsPublic() {
    api.get().uri("/actuator/health").exchange().expectStatus().isOk();
  }

  @Test
  @DisplayName("AC-001-05: an altered token is rejected")
  void anAlteredTokenIsRejected() {
    String[] parts = tokens.issue(UUID.randomUUID(), "USER").value().split("\\.");
    String claims = new String(Base64.getUrlDecoder().decode(parts[1]));
    String altered = encode(claims.replace("\"USER\"", "\"ADMIN\""));

    expectUnauthenticated(withToken(parts[0] + "." + altered + "." + parts[2]));
  }

  @Test
  @DisplayName("AC-001-05: an unsigned token is rejected")
  void anUnsignedTokenIsRejected() {
    String claims = tokens.issue(UUID.randomUUID(), "ADMIN").value().split("\\.")[1];

    expectUnauthenticated(withToken(encode("{\"alg\":\"none\"}") + "." + claims + "."));
  }

  @Test
  void aValidTokenOfAnAccountThatNoLongerExistsIsRejected() {
    expectUnauthenticated(withToken(tokens.issue(UUID.randomUUID(), "ADMIN").value()));
  }

  @Test
  @DisplayName("AC-000-04: a request rejected by the firewall uses the same error format")
  void aRequestThatNeverReachesAControllerUsesTheSameFormat() {
    api.method(HttpMethod.valueOf("TRACE"))
        .uri("/api/v1/users")
        .exchange()
        .expectStatus()
        .is4xxClientError()
        .expectHeader()
        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .expectBody()
        .jsonPath("$.code")
        .exists();
  }

  private RestTestClient.RequestHeadersSpec<?> withToken(String token) {
    return api.get().uri("/api/v1/unknown").header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
  }

  private static void expectUnauthenticated(RestTestClient.RequestHeadersSpec<?> request) {
    request
        .exchange()
        .expectStatus()
        .isUnauthorized()
        .expectHeader()
        .valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
        .expectHeader()
        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .expectBody()
        .jsonPath("$.code")
        .isEqualTo("UNAUTHENTICATED");
  }

  private static String encode(String json) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes());
  }
}
