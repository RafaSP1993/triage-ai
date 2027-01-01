# Architecture

Status: Approved by the owner on 2026-12-25.

TriageAI runs on the reader's own computer with Docker Compose. There is no public deployment.

It is a modular monolith: one Angular application, one Spring Boot application and one
PostgreSQL database that also stores the vectors.

```mermaid
flowchart LR
  UI[Angular SPA] -->|REST and JWT| API[Spring Boot API]
  API -->|JPA and vector search| DB[(PostgreSQL and pgvector)]
  API -->|embeddings, and chat by default| O[Ollama]
  API -.->|chat, optional, with your own key| C[Claude, OpenAI, DeepSeek or Mistral]
  J[Apache Kafka Jira] -->|incidents, repeatable import| API
  G[Apache Kafka Git history] -->|solutions, repeatable import| API
```

## Repository

```text
triage-ai/
  backend/            Spring Boot, one Maven module
  frontend/           Angular
  docs/               architecture, tech stack, specs, ADRs
  compose.yaml
  .env.example        names only, never real values
```

## Backend packages

Base package: `com.triageai`.

| Package | Responsibility | May use |
| --- | --- | --- |
| `user` | Registration, login, roles | `shared` |
| `incident` | Incident lifecycle, filters, import of public incidents | `user`, `shared` |
| `triage` | Classification, similar incidents, suggestions | `incident`, `shared` |
| `triage.ai` | Spring AI adapters and prompts, the only place that knows Spring AI | Ports in `triage` |
| `dashboard` | Read-only metrics | `incident`, `triage`, `shared` |
| `shared` | Security setup, error format, common configuration | Nothing |

ArchUnit checks these dependencies and the layers. `incident` never calls `triage`; it publishes an
in-process event, so incidents work when the AI does not.

## Choosing the model

- Chat, used to classify and suggest: Ollama by default, with no key and no cost. Anyone who has a key
  can switch to Claude, OpenAI, DeepSeek or Mistral.
- Embeddings: always the local Ollama model, whichever chat provider is active. Switching the chat
  provider therefore never requires re-embedding.
- Keys are read from environment variables. They are never stored in the database, returned by the API
  or shown in the interface.
- If the selected provider has no key, the application stops at startup with a clear message.
- There is no automatic fallback to another provider: incident text only goes where the owner chose.
- Every result stores the provider and model that produced it.

## Main flows

### Create and classify

1. `POST /api/v1/incidents` saves the incident with classification `PENDING` and returns `201`.
2. After the commit, a single worker thread classifies it. The model is called outside any transaction.
3. The result becomes `COMPLETED` or `FAILED`. A failed one can be retried by hand.
4. If the process stops in between, the row stays `PENDING`. On startup, pending rows are retried.
5. A new text raises the `request` number of the row, so the answer to the old text is discarded.
6. When an agent corrects the classification, the original proposal is kept, to measure accuracy.

### Import from Kafka

1. The command starts the same application with the Spring profile `import`, and ends with it.
2. `incident.kafka` reads the commit messages and then Jira, removes personal data and saves each
   incident in its own transaction.
3. `triage` prepares the incidents whose vector is missing or old, in small groups, outside any
   transaction. After a failure, the next run continues from there.

### Prepare for similarity search

1. When an incident is created or its text changes, the vector of the old text is deleted in the same
   transaction.
2. After the commit, a worker thread of its own asks the local model for the new vector, outside any
   transaction, and saves it only if the text is still the same.
3. If the model fails, the incident has no vector, and an agent can retry by hand.
4. On startup, the incidents of the application without a vector of the active model are prepared.

### Similar incidents and suggestion

1. Search resolved incidents by cosine distance, only among vectors from the active model.
2. Drop results below the similarity threshold.
3. If too few remain, answer "not enough evidence" without calling the model.
4. Otherwise note that a suggestion is being generated, and answer the agent. Of two requests at once,
   only one can note it.
5. A worker thread asks the model for a few statements based only on those incidents, outside any
   transaction. Each statement names its incidents by their number in the request.
6. Check that every statement cites at least one of them, and no other, then store it in place of the
   earlier suggestion. Any other outcome only changes the status, and the earlier suggestion stays.
7. On startup, what was being generated counts as failed. Nobody asks the model without an agent.

The threshold and the minimum number of incidents come from the evaluation, not from intuition. The
threshold belongs to one embedding model and is measured again if that model changes.

## Decisions

| Decision | Why | Rejected |
| --- | --- | --- |
| Modular monolith | One developer and one deployment; clear boundaries are enough | Microservices |
| Package by feature, layers inside | Related code stays together and boundaries can be tested | Global `controller`, `service`, `repository` packages |
| Ports only around AI | Five real providers and a fake justify the interface | Full hexagonal architecture |
| In-process event after commit | A slow or failed model never blocks an incident | Synchronous call; message broker |
| Own table for vectors, not Spring AI's vector store | One query checks the status of the incident and the model of its vector, and the database keeps the link correct | Spring AI's store, which keeps a second copy of the text with no link to the incident |
| PostgreSQL for vectors | One database, one backup, joins and filters | Separate vector database |
| Exact vector search | On 5,000 synthetic vectors: 14 ms and no missed results. Review above 20,000 rows or 100 ms at p95 | HNSW: 1 ms, but it missed 2% of the top five at 5,000 rows and 10% at 20,000 |
| Embeddings always local, chat provider configurable | One set of vectors and one threshold; the app works without any key; Claude has no embeddings API | Embeddings from each provider, which cannot be mixed and need recalculating |
| Fixing commit message as the solution of imported incidents | Jira has no solution field and its comments are mostly coordination | Jira comments |
| Imported incidents are read-only | A new import would overwrite edits, and suggestions cite them | Editable by agents |
| Ollama starts with `docker compose up`, and nothing waits for it | Classification works without another command, and the rest of the application opens at once | A separate Compose profile: a smaller first download, but every classification fails until the reader finds it |
| Pending rows in the database are the queue of the classification | Nothing is lost if the application stops, and no other service is needed. A `request` number tells a late answer from the current one | Message broker; a queue only in memory |
| Missing vectors are the queue of the preparation | An incident without a vector says by itself what is left to do, so there is no state that could contradict it. What is being prepared now is only in memory, because there is one process | A table with the state of each preparation |
| A suggestion is a list of statements with their own citations | The code can reject a statement without a source, and the agent checks each one apart | Free text with marks, where a sentence without a mark goes unnoticed |
| A suggestion is requested, stored and read later | A local model can take most of a minute, and the agent can leave the page | One long request, which the proxy cuts |
| Chat models with a fixed schema classify | They were better than the decision models of Spring AI in our [measurement](specs/004-classification/plan.md#choosing-the-model), and work with every provider | Decision models, with none for Claude |
| Kafka's Git history read with JGit | Needs no Git program in the image or in the tests | Git command; GitHub API, limited to 60 requests an hour |
| Import as a Java command in the backend | Reuses the domain, validation and tests | Separate Python script |

Write an ADR in `docs/adr/` when a decision is costly to reverse and had a real alternative.
