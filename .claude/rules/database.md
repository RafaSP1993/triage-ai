---
paths:
  - "backend/src/main/resources/db/migration/**"
  - "backend/src/main/java/**/*Repository.java"
  - "backend/src/main/java/**/*Entity.java"
---

# Database rules

- Flyway owns the whole schema, including the vector table. Hibernate runs with `ddl-auto=validate`
  and Spring AI with `initialize-schema=false`.
- Migrations are named `V<number>__<description>.sql`. Never edit one that has reached `main`.
- Table and column names are `snake_case`; tables are singular. Primary keys are UUID.
- Timestamps are `timestamptz`. Store enums as text with a check constraint.
- Declare foreign keys, `not null` and unique constraints in the database, not only in Java.
- Add an index for a real query, and say which one in a comment in the migration.
- Associations are lazy. Set `spring.jpa.open-in-view=false`. Avoid N+1 with a fetch join, an entity
  graph or a projection.
- Editable entities use `@Version` for optimistic locking.
- Vector search is exact, with no index, while the data stays at a few thousand rows.
