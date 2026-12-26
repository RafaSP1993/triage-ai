package com.triageai;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.support.ApiIntegrationTest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Keeps {@code frontend/openapi.json}, the source of the frontend's API client, equal to the real
 * API. After changing the API, run it once with {@code -Dopenapi.update=true}.
 */
@ApiIntegrationTest
class OpenApiDocumentIT {

  private static final Path EXPORTED = Path.of("..", "frontend", "openapi.json");
  private static final JsonMapper JSON =
      JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

  @Autowired private RestTestClient api;

  @Test
  @DisplayName("AC-000-06: the exported OpenAPI document matches the API")
  void theExportedDocumentMatchesTheApi() throws IOException {
    String body =
        api.get()
            .uri("/v3/api-docs")
            .exchange()
            .expectStatus()
            .isOk()
            .returnResult(String.class)
            .getResponseBody();
    String current = JSON.writeValueAsString(JSON.readTree(body)).replace("\r\n", "\n") + "\n";

    if (Boolean.getBoolean("openapi.update")) {
      Files.writeString(EXPORTED, current);
    }

    assertThat(EXPORTED)
        .as("Run: ./mvnw verify -Dit.test=OpenApiDocumentIT -Dopenapi.update=true")
        .hasContent(current);
  }
}
