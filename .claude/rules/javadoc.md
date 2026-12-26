---
paths:
  - "backend/src/main/java/**/*.java"
---

# Javadoc rules

Javadoc explains the contract and the reason. It never repeats the signature.

## Required

- Public services: the type and every public method.
- Every interface we define, such as the AI ports.
- `@ConfigurationProperties` records: each property, with its unit, default and effect.
- Custom exceptions: when they are thrown.
- `package-info.java` for each feature package: its responsibility and what it must not do.

## Not required

- Controllers and DTOs: OpenAPI is their documentation.
- Entities, repositories with derived queries, private methods and tests. Add Javadoc there only for
  something surprising.

## Style

- First sentence: what it does, third person, ending in a period. "Finds resolved incidents similar
  to the given one."
- Then only what the caller cannot see: side effects, ordering, limits, units, transaction or async
  behaviour, and why an unusual choice was made.
- `@param` and `@return` only when they add information beyond the name and type.
- `@throws` for every exception a caller can act on.
- Use `{@link}` for types and `{@code}` for values. No `@author`, `@version` or change history.
- Update the Javadoc in the same commit as the behaviour. Wrong Javadoc is a bug.

## Example

```java
/**
 * Finds resolved incidents similar to the given one, most similar first.
 *
 * <p>Compares only embeddings created by the active model, because vectors from different models
 * are not comparable. Returns an empty list when nothing reaches the configured threshold.
 *
 * @param limit maximum number of results, from 1 to 20
 * @throws IncidentNotFoundException if the incident does not exist
 */
List<SimilarIncident> findSimilar(UUID incidentId, int limit);
```

Checkstyle fails the build when required Javadoc is missing on services and ports.
