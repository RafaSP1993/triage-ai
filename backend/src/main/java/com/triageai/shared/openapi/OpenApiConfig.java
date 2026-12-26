package com.triageai.shared.openapi;

import com.triageai.shared.error.FieldProblem;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

  private static final String TOKEN = "accessToken";
  private static final String PROBLEM = "Problem";
  private static final String FIELD_PROBLEM = "FieldProblem";
  private static final String NULL = "null";

  @Bean
  OpenAPI apiDescription() {
    return new OpenAPI()
        .info(
            new Info()
                .title("TriageAI API")
                .version("v1")
                .description("AI-assisted incident management."))
        // Relative, so the document does not depend on where it was generated.
        .servers(List.of(new Server().url("/")))
        .addSecurityItem(new SecurityRequirement().addList(TOKEN))
        .components(
            new Components()
                .addSecuritySchemes(
                    TOKEN,
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("The accessToken returned by the login.")));
  }

  /** Adds the shared error format to every operation. */
  @Bean
  OpenApiCustomizer sharedErrorResponse() {
    return api -> {
      ModelConverters.getInstance(true)
          .read(FieldProblem.class)
          .forEach(api.getComponents()::addSchemas);
      api.getComponents().addSchemas(PROBLEM, problemSchema());
      api.getPaths().values().stream()
          .flatMap(path -> path.readOperations().stream())
          .forEach(
              operation -> operation.getResponses().addApiResponse("default", errorResponse()));
    };
  }

  /**
   * Marks every property of a response as required, because the API never leaves one out. Clients
   * generated from the document then need no checks for missing values.
   */
  @Bean
  OpenApiCustomizer completeResponses() {
    return api ->
        api.getComponents()
            .getSchemas()
            .forEach((name, schema) -> {
              if (name.endsWith("Response")) {
                schema.setRequired(List.copyOf(schema.getProperties().keySet()));
              }
            });
  }

  /**
   * Describes a property that refers to another schema and can be null. The annotation produces a
   * reference next to {@code "type": "null"}, which contradict each other, and generated clients
   * ignore the null.
   */
  @Bean
  OpenApiCustomizer nullableReferences() {
    return api ->
        api.getComponents().getSchemas().values().stream()
            .<Schema<?>>map(schema -> schema)
            .filter(schema -> schema.getProperties() != null)
            .forEach(schema -> schema.getProperties().replaceAll(OpenApiConfig::orNull));
  }

  private static Schema<?> orNull(String name, Schema<?> property) {
    if (property.get$ref() == null
        || property.getTypes() == null
        || !property.getTypes().contains(NULL)) {
      return property;
    }
    return new JsonSchema()
        .description(property.getDescription())
        .anyOf(
            List.of(
                new JsonSchema().$ref(property.get$ref()), new JsonSchema().types(Set.of(NULL))));
  }

  private static ApiResponse errorResponse() {
    return new ApiResponse()
        .description("Any error, as Problem Details")
        .content(
            new Content()
                .addMediaType(
                    org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    new MediaType().schema(new Schema<>().$ref(PROBLEM))));
  }

  private static Schema<?> problemSchema() {
    return new ObjectSchema()
        .description("Problem Details (RFC 9457) with a stable code")
        .addProperty("title", new StringSchema())
        .addProperty("status", new IntegerSchema())
        .addProperty("detail", new StringSchema())
        .addProperty("instance", new StringSchema())
        .addProperty("code", new StringSchema().example("VALIDATION_ERROR"))
        .addProperty(
            "errors",
            new ArraySchema()
                .items(new Schema<>().$ref(FIELD_PROBLEM))
                .description("Only for validation errors"))
        .required(List.of("title", "status", "detail", "code"));
  }
}
