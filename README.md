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
| [004 Classification](docs/specs/004-classification/spec.md) | Implemented |
| [005 Similar incidents](docs/specs/005-similar-incidents/spec.md) | Implemented |
| [006 Suggested solution](docs/specs/006-suggested-solution/spec.md) | Implemented |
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

The first use downloads 6.3 GB: 3.5 of [Ollama](https://ollama.com), 2.2 of the local model that
classifies the incidents and 0.6 of the one that finds similar ones. The models arrive while the
application already works, and new incidents wait for them. To start without them, use
`docker compose up frontend`: the classification of each incident then fails, an `AGENT` can fill it in
by hand, and there are no similar incidents.

Both addresses listen only on your own computer. `docker compose down` stops them and keeps the data;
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
| `CHAT_PROVIDER` | Who [classifies](#classification) and [suggests solutions](#suggested-solution): `ollama`, `anthropic`, `openai`, `deepseek` or `mistral` | `ollama`, on your computer and without a key |
| `ANTHROPIC_API_KEY`, `OPENAI_API_KEY`, `DEEPSEEK_API_KEY`, `MISTRAL_API_KEY` | Your key, only for the provider that you choose | The application stops, and says why, if the chosen provider has no key |
| `OLLAMA_CHAT_MODEL`, `ANTHROPIC_CHAT_MODEL`, `OPENAI_CHAT_MODEL`, `DEEPSEEK_CHAT_MODEL`, `MISTRAL_CHAT_MODEL` | Model of each provider | `granite4.2:3b`, `claude-haiku-5-5`, `gpt-6-luna`, `deepseek-flash` and `mistral-small-2603` |
| `EVALUATION_LIMIT` | How many incidents the [evaluation](#how-good-it-is) classifies | 200 |
| `EMBEDDING_MODEL` | Local model that finds [similar incidents](#similar-incidents). Its vectors must have 1,024 dimensions | `qwen3-embedding:0.6b` |
| `SIMILARITY_THRESHOLD` | Lowest similarity to show an incident, from 0 to 1 | 0.65 |
| `SUGGESTION_MIN_CASES` | Fewest similar incidents needed to [suggest a solution](#suggested-solution), from 1 to 5 | 1 |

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

- **Download:** the first time, 639 MB of the model that prepares them, and Ollama if you never started
  it.
- **Time:** reading takes less than a minute. Preparing the incidents for similarity search took
  21 minutes on 4 processor cores without a graphics card, only the first time.

### Where the data comes from

- The incidents come from the public [Jira of Apache Kafka](https://issues.apache.org/jira/projects/KAFKA):
  bugs, improvements, new features and tasks that were fixed and have a component.
- The solution of each one is the message of the commit that fixed it, from the
  [Git repository of Apache Kafka](https://github.com/apache/kafka).

Reporters, assignees and comments are never requested. Lines that name authors and reviewers are
removed, and emails and user mentions are replaced with a mark. A name written inside a sentence
cannot be detected, so a few can remain. Each incident links to the original.

Apache Kafka is a trademark of the Apache Software Foundation, which has no relation with this project.

## Classification

A model proposes the type, the component and the priority of each new incident, a moment after it is
created. Nobody waits for it: the incident is saved at once and shows its classification as pending.
If the text changes, it is classified again. An `AGENT` can correct the values at any time, and from
then on no model changes them. The original proposal is kept beside the correction.

If the model fails, the application tries twice more when it makes sense, and then an `AGENT` can ask
again or fill in the values. It never turns to another provider.

The text of an incident is only data for the model: it travels apart from the instructions, the model
has no tools, and an answer outside the list of allowed values is rejected.

### With your own key

Keys of Claude (`anthropic`), OpenAI, DeepSeek and Mistral work. Set `CHAT_PROVIDER` and the key of that
provider. The title and the first 2,000 characters of the description of every new or edited incident
are then sent to it, and it charges you: between 0.25 and 0.70 USD for every 1,000 incidents with the
default models, estimated in December 2026. With Ollama, nothing leaves your computer.

Mistral is [measured](#how-good-it-is) with its real service. Claude, OpenAI and DeepSeek are only
tested against a local server that imitates them. DeepSeek is the only one that cannot be forced to
choose from the list of allowed values, so more of its answers may be rejected.

The classification then needs no Ollama, but similar incidents always do: they are found with a local
model, whoever classifies. A [suggested solution](#suggested-solution) starts from them, so it does too.

### How good it is

```bash
docker compose run --rm evaluate
```

It classifies 200 incidents of Kafka, always the same ones, and compares the answers with the values
that people chose in Jira. It needs the [import](#import-incidents-from-kafka) first and changes nothing.
How often each model gave the same value as Jira:

| | `granite4.2:3b`, local | `mistral-small-2603`, with a key | Always the most common value |
| --- | --- | --- | --- |
| Type | 74.0% | 70.5% | 62.0% (`BUG`) |
| Component | 53.5% | 76.0% | 30.0% (`STREAMS`) |
| Priority | 49.0% | 44.0% | 55.5% (`MAJOR`) |
| Time for each incident (median) | 5.7 s | 1.1 s | |

Measured on 27 December 2026, the local model on 4 processor cores without a graphics card. All the
answers were valid. Mistral is clearly better at the component; the differences in type and priority are
small enough to be chance. The type and the component help. The priority does not: always
answering "major" would be right more often. Jira is not a perfect reference either: only the first of
several components counts, and many people leave the priority as Jira proposes it.

## Similar incidents

An `AGENT` or `ADMIN` who opens an incident sees up to five resolved ones that are close in meaning, even
if they use other words, and how each was solved. They come from the import and from the incidents
resolved in the application. A `USER` does not see them, because they belong to other people.

A local model turns the title and the first 2,000 characters of the description into a vector, in the
background, and PostgreSQL finds the nearest ones. Nothing leaves your computer, whichever provider
classifies. If the model fails, the page says so and an `AGENT` can ask again.

### How good the search is

```bash
docker compose run --rm evaluate-search
```

It needs the [import](#import-incidents-from-kafka) first, changes nothing and takes about a minute. Two files
in the repository say what to expect: 136 pairs of incidents that Jira links to each other, and 40
invented incidents about other subjects, which should find nothing.

| Lowest similarity | Linked incident among the five shown | Invented incidents that find something, of 40 | Incidents with at least one case |
| --- | --- | --- | --- |
| None | 53.5% | 40 | 100% |
| 0.55 | 53.1% | 2 | 98.9% |
| 0.60 | 52.7% | 0 | 96.0% |
| **0.65** | **50.4%** | **0** | **86.5%** |
| 0.70 | 42.0% | 0 | 68.3% |
| 0.75 | 31.0% | 0 | 39.4% |

Measured on 27 December 2026 with 2,373 incidents, 226 of them linked, and `qwen3-embedding:0.6b`. No
invented incident finds anything from 0.60. The default is one step higher, 0.65, to leave a margin: 40
texts are few, and between both values most results only share the area of Kafka.

**Half of the linked incidents do not appear.** A link in Jira often means "see also" and not "same
problem", and a good result without a link counts as an error, so the figure is only an approximation.
Take the results as similar cases to read, not as the solution.

To use another embedding model, set `EMBEDDING_MODEL`, start the application again, run the import, which
prepares every incident again, and set `SIMILARITY_THRESHOLD` to a value that suits it: this command
shows the lowest one with which no invented incident finds anything.

## Suggested solution

An `AGENT` or `ADMIN` can ask for a suggestion on an incident that is not resolved. The model that
[classifies](#classification) reads the [similar incidents](#similar-incidents) and writes one to four
statements. Each one links to the incidents that it comes from, and the page says which model wrote it
and when, and whether the incident has changed since.

- Without similar incidents, the answer is "not enough evidence" and the model is not called. The model
  can also say that they do not answer the problem.
- An answer with a statement that cites nothing, or an incident that was not sent, is discarded.
- The suggestion never changes the incident. The `AGENT` writes the resolution.

With your own key, the provider also receives the start of the similar incidents and of their solutions.

### How good the suggestions are

Measured by hand on 1 and 2 January 2027 with incidents of Kafka, each one treated as if it were new.
"Related" ones have a similar case that Jira links to them. "Unrelated" ones got the cases of an incident
of another component, so the right answer is "not enough evidence":

| Model | Related: suggests | Unrelated: says that there is not enough |
| --- | --- | --- |
| `granite4.2:3b` | 5 of 12 | 12 of 12 |
| `mistral-small-2603` | 38 of 40 | 37 of 40 |

**A suggestion with sources can still be wrong.** We compared eight of Mistral, each with a single case,
with the real fix: two were useful, two only repeated the incident and four did not match or could not be
judged. The application checks that each statement cites a case, not that the case supports it. The
details are in the [plan](docs/specs/006-suggested-solution/plan.md#measurement).

Without a graphics card, the local model took from 11 to 49 seconds, and Mistral about 2.

## What it does

- Anyone with an account reports an incident, follows it and edits it while it is open.
- An `AGENT` or `ADMIN` sees every incident, starts the work, and resolves it with a text that says how
  it was solved. They can also reopen it or correct that text.
- The list filters by status, type, component, priority, source and words. The filters are part of the
  address, so it can be shared.
- A model proposes the type, component and priority of each new incident, and an `AGENT` can correct
  them.
- An `AGENT` sees how similar incidents were solved.
- When an `AGENT` asks, a model suggests a solution from those incidents, and each statement cites them.
- Incidents imported from Kafka arrive resolved and classified, and nobody can change them.
- If two people change the same incident, the second one is told and loses nothing they wrote.

## Stack

Java 25, Spring Boot 4.2, Spring Security with JWT, Spring Data JPA and Flyway; Angular 22 with
signals and Angular Material; PostgreSQL 18 with pgvector; Spring AI with local Ollama models, or
Claude, OpenAI, DeepSeek or Mistral with your own key. All versions are in [docs/tech-stack.md](docs/tech-stack.md), and
the design and its reasons in [docs/architecture.md](docs/architecture.md).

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

- The proposed priority is wrong half of the time, because the text of an incident rarely says how
  serious it is.
- Incidents are classified, and prepared for the search, one at a time. Without a graphics card, many
  created at once wait in line.
- The search of similar incidents misses about half of the known relations, and its threshold rests on
  40 invented texts.
- The local model gives no suggestion for about half of the incidents that have a related case, and a
  suggestion that cites its sources can still be wrong.
- There is no history of changes. An `AGENT` can edit the text of a reporter, and only the date of the
  last change shows it.
- A session lasts 60 minutes and is not renewed.
- A new role applies from the next login of that account. Until then, at most 60 minutes, the old one
  still works. This includes an administrator who has just lost the role.
- The session belongs to one browser tab, so a link opened in a new tab asks for a login.
- There is no email verification, password recovery or limit of login attempts. The application is
  meant to run on your own computer.
- Sign-up says when an email is already registered.
