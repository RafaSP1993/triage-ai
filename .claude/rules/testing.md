---
paths:
  - "backend/src/test/**"
  - "frontend/src/**/*.spec.ts"
  - "frontend/e2e/**"
---

# Testing rules

Use the cheapest test that can fail for the right reason.

| Level | Tool | Covers | Name |
| --- | --- | --- | --- |
| Unit | JUnit, Mockito, AssertJ, no Spring context | Service rules, edge cases | `*Test` |
| Web slice | `@WebMvcTest` | Validation, status codes, roles, error format | `*ControllerTest` |
| Data slice | `@DataJpaTest` with Testcontainers | Custom queries, migrations, vector search | `*RepositoryIT` |
| Integration | `@SpringBootTest` with Testcontainers | Main path of each feature | `*IT` |
| Architecture | ArchUnit | Layers, feature boundaries, Spring AI isolation | `ArchitectureTest` |
| Frontend unit | Vitest | Components with logic, services, guards | `*.spec.ts` |
| End to end | Playwright | Two or three critical journeys only | `e2e/*.spec.ts` |

## Rules

- Every acceptance criterion has at least one automated test. Put its id in the name:
  `@DisplayName("AC-002-03: an AGENT can change the status")`.
- A bug fix starts with a test that fails because of the bug.
- Structure tests as given, when, then. One behaviour per test.
- Assert observable results. Use `verify` only when the interaction is the behaviour.
- Do not mock types we do not own, DTOs or entities.
- Never use H2. Database tests run on the same PostgreSQL and pgvector image as production.
- Share one container across the suite. Each test creates its own data and does not depend on order.
- No `Thread.sleep`, no real clock, no network. Inject `Clock`; use Awaitility for async results.
- Test custom queries, not methods that Spring Data already provides.
- Frontend: query by role or label, as a user would. No snapshot tests.

## AI

- CI never calls a real model. Use the fake `ChatModel` and `EmbeddingModel` from test support.
- Always cover: valid output, malformed output, value outside the catalogue, timeout, provider error,
  a citation to an incident that was not retrieved, too little evidence, and incident text that tries
  to give the model instructions.
- Quality is measured by a separate evaluation, run by hand against a real model on held-out Kafka
  incidents. It reports accuracy per field against a majority-class baseline, and recall@5 for search.
  It does not run in CI.

## Coverage

JaCoCo fails the build below 80% line coverage on service classes. There is no global target: a
covered line without a meaningful assertion is worth nothing.
