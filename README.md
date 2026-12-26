# TriageAI

[![CI](https://github.com/RafaSP1993/triage-ai/actions/workflows/ci.yml/badge.svg)](https://github.com/RafaSP1993/triage-ai/actions/workflows/ci.yml)

AI-assisted incident management. The goal of version 1 is to classify incidents, find similar
resolved ones and suggest solutions that cite them, using real public incidents from Apache Kafka.

It is a portfolio project that puts quality before the number of features. Each feature starts as an
approved [specification](docs/specs/README.md).

| Spec | Status |
| --- | --- |
| [001 Accounts and roles](docs/specs/001-accounts-and-roles/spec.md) | Implemented |
| [002 Incidents](docs/specs/002-incidents/spec.md) | Implemented |
| [003 Kafka import](docs/specs/003-kafka-import/spec.md) | Implemented |
| [004 Classification](docs/specs/004-classification/spec.md) | Specified |
| [005 Similar incidents](docs/specs/005-similar-incidents/spec.md) | Specified |
| [006 Suggested solution](docs/specs/006-suggested-solution/spec.md) | Specified |
| [007 Dashboard](docs/specs/007-dashboard/spec.md) | Specified |

## Start

You only need Docker with Compose.

```bash
git clone https://github.com/RafaSP1993/triage-ai.git
cd triage-ai
docker compose up
```

- Application: <http://localhost:4200>
- API documentation: <http://localhost:8080/swagger-ui.html>

Both listen only on your own computer. `docker compose down` stops them and keeps the data;
`docker compose down --volumes` also deletes the data.

## Configuration

Every variable is optional. To set one, copy [`.env.example`](.env.example) to `.env`, fill it in and
run `docker compose up` again.

| Variable | Use | If missing |
| --- | --- | --- |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Create the first administrator | There is none, and a warning is logged |
| `JWT_SECRET` | Signs the sessions: Base64 of at least 32 random bytes, for example from `openssl rand -base64 32` | A random key: everyone logs in again after a restart |
| `DB_PASSWORD` | Password of the database | A local default; the database has no published port |
| `IMPORT_LIMIT` | Most incidents that the [import](#import-incidents-from-kafka) loads | 3,000 |
| `EMBEDDING_MODEL` | Local model that prepares incidents for similarity search. Its vectors must have 1,024 dimensions | `qwen3-embedding:0.6b` |

### The first administrator

Sign-up always creates a `USER`. To get an `ADMIN`, set both admin variables and start the
application. It creates the account only if no `ADMIN` exists; after that it ignores the variables.
The application stops, and says why, if only one is set, if a value is not valid, or if the email
already belongs to another account. An `ADMIN` can then change the role of any account.

## Import incidents from Kafka

The application works without this step, with no historical incidents. To load about 2,370 real ones:

```bash
docker compose run --rm import
```

It can run while the application is in use, and again at any time: it updates what changed, never
duplicates or deletes, and continues where it stopped. At the end it prints how many incidents it
read, created, updated, left unchanged, skipped and why, and could not import.

- **Download:** the first time, 3.5 GB of [Ollama](https://ollama.com) and 639 MB of the model.
- **Time:** reading takes less than a minute. Preparing the incidents for similarity search took
  21 minutes on 4 processor cores without a graphics card, only the first time.
- **Stop Ollama afterwards:** `docker compose --profile import stop ollama`. To remove everything the
  import started, use `docker compose --profile import down`.

### Where the data comes from

- The incidents come from the public [Jira of Apache Kafka](https://issues.apache.org/jira/projects/KAFKA):
  bugs, improvements, new features and tasks that were fixed and have a component.
- The solution of each one is the message of the commit that fixed it, from the
  [Git repository of Apache Kafka](https://github.com/apache/kafka).

Reporters, assignees and comments are never requested. Lines that name authors and reviewers are
removed, and emails and user mentions are replaced with a mark. A name written inside a sentence
cannot be detected, so a few can remain. Each incident links to the original.

Apache Kafka is a trademark of the Apache Software Foundation, which has no relation with this project.

## What it does

- Anyone with an account reports an incident, follows it and edits it while it is open.
- An `AGENT` or `ADMIN` sees every incident, starts the work, and resolves it with a text that says how
  it was solved. They can also reopen it or correct that text.
- The list filters by status, type, component, priority, source and words. The filters are part of the
  address, so it can be shared.
- Incidents imported from Kafka arrive resolved and classified, and nobody can change them.
- If two people change the same incident, the second one is told and loses nothing they wrote.

## Stack

Java 25, Spring Boot 4.2, Spring Security with JWT, Spring Data JPA and Flyway; Angular 22 with
signals and Angular Material; PostgreSQL 18 with pgvector; Spring AI with a local Ollama model. All
versions are in [docs/tech-stack.md](docs/tech-stack.md), and the design and its reasons in
[docs/architecture.md](docs/architecture.md).

## Development

You need JDK 25, Node.js 26.15.1 and Docker, which the backend tests use to start PostgreSQL.

| Check | Command |
| --- | --- |
| Backend: format, style, all tests and coverage | `cd backend && ./mvnw verify` |
| Frontend: lint, tests and build | `cd frontend && npm ci && npm run lint && npm test && npm run build` |
| End to end | `cd frontend && npx playwright install chromium && npm run e2e` |

The end-to-end tests need the application running, and `ADMIN_EMAIL` and `ADMIN_PASSWORD` set in the
shell with the values used to start it.

For quick changes in the interface, keep `docker compose up` running and start `npm start` on another
port: `cd frontend && npm start -- --port 4300`. It forwards `/api` to the backend.

The frontend's API client is generated from `frontend/openapi.json`. A backend test fails if that file
no longer matches the API, and its message gives the command that updates it.

### Merging

A pull request needs three green checks: `backend`, `frontend` and `e2e`. They are set as required in
the rules of the `main` branch on GitHub.

## Known limits

- Incidents created in the application have no type, component or priority yet. Spec 004 proposes them.
- The import prepares incidents for similarity search, but nothing shows similar ones yet. That is spec
  005.
- There is no history of changes. An `AGENT` can edit the text of a reporter, and only the date of the
  last change shows it.
- A session lasts 60 minutes and is not renewed.
- A new role applies from the next login of that account. Until then, at most 60 minutes, the old one
  still works. This includes an administrator who has just lost the role.
- The session belongs to one browser tab, so a link opened in a new tab asks for a login.
- There is no email verification, password recovery or limit of login attempts. The application is
  meant to run on your own computer.
- Sign-up says when an email is already registered.
