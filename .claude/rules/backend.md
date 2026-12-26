---
paths:
  - "backend/src/main/java/**/*.java"
---

# Backend rules

## Layers

- Controller: HTTP only. Validates input with Bean Validation, calls one service, returns a DTO.
- Service: business rules, authorization on the resource, transactions, entity to DTO mapping.
- Repository: Spring Data JPA. No business rules.
- A feature uses another feature through its service, never through its repository or entities.

## Code

- DTOs are records, named `CreateIncidentRequest`, `IncidentResponse`.
- Map by hand with a static `from(...)` on the response record. No MapStruct and no Lombok.
- Constructor injection only, with `final` fields.
- Do not return `null` from public methods: use `Optional` or an empty collection.
- Inject `Clock` instead of calling `Instant.now()`. Store and return timestamps in UTC.
- Use `@ConfigurationProperties` records with validation, not scattered `@Value`.
- Log with SLF4J placeholders. Never log tokens, passwords, prompts or full incident text.

## API

- Base path `/api/v1`, plural nouns. Lists are always paginated and have a maximum page size.
- Errors use Problem Details (RFC 9457) from one `@RestControllerAdvice`, plus a stable `code` field
  and, for validation errors, an `errors` list with field and message.
- Never expose stack traces, SQL or provider error messages.
- OpenAPI is generated from the code. Annotate only what the code cannot express.

## Security

- Stateless JWT with Spring Security's own encoder and decoder. No extra JWT library.
- Deny by default. Role checks with `@PreAuthorize`; ownership checks in the service.
- Every new endpoint has tests for: no token, wrong role, right role.
