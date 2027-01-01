# Tech stack

Status: Approved by the owner on 2026-12-25. Versions checked on 2026-12-25.

"Managed" means the version comes from the Spring Boot parent. Do not write it in the POM.

## Platform

| Piece | Version | Note |
| --- | --- | --- |
| Java | 25 (LTS) | Eclipse Temurin |
| Maven | 3.9.16 | Through the wrapper; Maven 4 has no stable release |
| Spring Boot | 4.2.1 | |
| Spring AI | 2.1.1 | The 2.1 line targets Spring Boot 4.2 |
| Node.js | 26.15.1 (LTS) | |
| Angular | 22.3.4 | CLI and build 22.3.2 |
| TypeScript | 6.0.3 | Angular 22 does not accept 7 |
| PostgreSQL and pgvector | 18 and 1.0.0 | Image `pgvector/pgvector:1.0.0-pg18` |
| Ollama | 0.40.26 | Image `ollama/ollama:0.40.26` |
| nginx | 1.30 | Image `nginxinc/nginx-unprivileged:1.30-alpine`, serves the frontend |
| Container base images | 25-jdk, 25-jre; 26.15.1-alpine | `eclipse-temurin` for the backend, `node` to build the frontend |

PostgreSQL 19 exists, but Flyway 12.11.0, managed by Spring Boot, asks for an upgrade above version 18.

## Models

| Use | Provider | Model |
| --- | --- | --- |
| Embeddings | Ollama, always | `qwen3-embedding:0.6b`, 1,024 dimensions |
| Chat, default | Ollama | `granite4.2:3b` |
| Chat, optional | Anthropic, with `ANTHROPIC_API_KEY` | `claude-haiku-5-5` |
| Chat, optional | OpenAI, with `OPENAI_API_KEY` | `gpt-6-luna` |
| Chat, optional | DeepSeek, with `DEEPSEEK_API_KEY` | `deepseek-flash` |
| Chat, optional | Mistral, with `MISTRAL_API_KEY` | `mistral-small-2603` |

Provider and model names are configuration, never constants in the code. Set the model explicitly:
the defaults in Spring AI are older models.

## Backend dependencies

| Dependency | Version | Purpose |
| --- | --- | --- |
| `spring-boot-starter-webmvc`, `-validation`, `-actuator` | Managed | REST, validation, health |
| `spring-boot-starter-data-jpa`, `postgresql` | Managed | Persistence |
| `spring-boot-starter-security`, `-security-oauth2-resource-server` | Managed | Authentication and JWT |
| `spring-boot-starter-flyway`, `flyway-database-postgresql` | Managed | Migrations |
| `spring-ai-starter-model-ollama` | Spring AI BOM | Local chat and embeddings |
| `spring-ai-starter-model-anthropic`, `spring-ai-starter-model-openai` | Spring AI BOM | Optional chat providers |
| `spring-ai-deepseek`, `spring-ai-mistral-ai` | Spring AI BOM | Optional chat providers, without the starter because it sets no time limit |
| `org.eclipse.jgit` | 8.0.0.202612020050-r | Reads the commit messages of Kafka |
| `springdoc-openapi-starter-webmvc-ui` | 3.3.1 | OpenAPI and Swagger UI |
| `org.bouncycastle:bcprov-jdk18on` | 1.87 | Required by Spring Security's Argon2 encoder |

Tests: `spring-boot-starter-webmvc-test`, `-data-jpa-test`, `-security-test`,
`spring-boot-testcontainers`, `testcontainers-postgresql` (managed) and `archunit` 1.5.1.

Build: Spotless 3.12.0 with google-java-format 2.0.0, Checkstyle 14.5.0 with its Maven plugin 3.6.0, JaCoCo 0.8.16.

## Frontend dependencies

| Dependency | Version | Purpose |
| --- | --- | --- |
| `@angular/material`, `@angular/cdk` | 22.3.5 | Accessible components |
| `rxjs` | 7.8.2 | Required by Angular |
| `ng-openapi-gen` | 1.1.1 | API client from OpenAPI |
| `vitest`, `jsdom` | 5.1.2, 31.3.0 | Unit tests |
| `@playwright/test` | 1.66.1 | End-to-end tests |
| `eslint`, `angular-eslint`, `typescript-eslint` | 10.17.0, 22.9.0, 8.77.0 | Linting |
| `prettier` | 3.10.3 | Formatting |

## Not used, on purpose

| Library | Instead |
| --- | --- |
| Lombok | Records and explicit constructors |
| MapStruct | A static `from(...)` on each response record |
| JJWT | Spring Security's own JWT support |
| H2 | Testcontainers with the real database |
| NgRx | Signals in services |
| Chart library | Tables with a bar in each row, drawn with CSS: every chart is a count by category |
| Spring AI vector store | Our own table, linked to the incident |
| Redis, Kafka, RabbitMQ | Out of scope for v1 |
