# 003: Plan

Status: Approved
Spec: [spec.md](spec.md)

## Decisions for the owner

The owner approved these recommendations on 26 December 2026.

| # | Question | Recommendation | Why | Alternative |
| --- | --- | --- | --- | --- |
| 1 | Which local model prepares the text for similarity search? | `qwen3-embedding:0.6b`, with the title and the first 2,000 characters of the description | It found the related incident more often than the other three in our [comparison](#choosing-the-model). Its [licence](https://huggingface.co/Qwen/Qwen3-Embedding-0.6B) is Apache 2.0 | `embeddinggemma:300m`: more than twice as fast, but it found fewer, and it has [its own terms of use](https://ai.google.dev/gemma/docs/embeddinggemma/model_card) |
| 2 | When does Ollama start? | Only with the import command, until 004 needs it | Its image downloads 3.5 GB and takes 8.7 GB on disk. Someone who only wants to see the application should not wait for that | With every `docker compose up`: one way to start, but the first one becomes much slower |
| 3 | How does the application read Kafka's Git history? | With JGit, a new Java library | It reads the 19,092 commit messages in 6 seconds and 15 MB, without files, and tests can use a small local repository | Install `git` in the backend image: no Java library, but every machine that runs the tests needs it too. GitHub's API is not an option: without an account it allows 60 requests an hour, and this needs 191 |
| 4 | Where are the vectors stored? | In our own table, linked to the incident | One query can check that an incident is still `RESOLVED` and that its vector comes from the active model, and the database keeps the link correct | Spring AI's vector store, listed in `docs/tech-stack.md`: less code, but it keeps a second copy of the text in its own table, with no link to the incident |

### Changes to the spec

Checking the real data showed cases that the spec did not cover. `spec.md` already includes them:

- Commits that undo another one (their title starts with `Revert`) are ignored. In 5 incidents, the longest message was that of the revert, which is not the solution.
- A description over 32,767 characters is shortened to that limit, and ends with a mark that says so. There are 6, and the link leads to the full text.
- GitHub mentions in commit messages, such as `@name`, are replaced like Jira mentions. Lines that name contributors or the branch of an author are removed.
- The limit counts imported incidents, not incidents read. Otherwise the 3,000 most recent would leave out good older ones.
- The import never deletes. An incident that no longer meets the conditions in Jira stays as it was.
- The summary also counts the incidents that did not change.

## What the data gives today

Read on 26 December 2026, with the rules of the spec and the changes above.

| Step | Incidents |
| --- | --- |
| Fixed bugs, improvements, new features and tasks with a component | 5,202 |
| Skipped: no commit names them | 957 |
| Skipped: description under 100 characters | 204 |
| Skipped: solution under 100 characters | 1,669 |
| **Imported** | **2,372** |

An incident with several reasons counts only in the first one. All of them fit in the limit of 3,000.

### Choosing the model

Jira links some incidents to each other. For 228 imported incidents with a link to another imported one, we checked how often a linked incident was among the five most similar, out of 500. It is an approximate measure: a link does not always mean the same problem, and similar incidents without a link count as errors.

| Model | Linked incident in the first five | Time per incident | Download from Ollama |
| --- | --- | --- | --- |
| `qwen3-embedding:0.6b` | 73% | 0.52 s | 639 MB |
| `embeddinggemma-2:740m` | 68% | 0.36 s | 1.3 GB |
| `embeddinggemma:300m` | 65% | 0.20 s | 622 MB |
| `nomic-embed-text` | 64% | 0.41 s | 274 MB |

All ran on Ollama 0.40.26 with 4 processor cores and no graphics card, using the copies that Docker publishes, because Ollama's own server was not reachable from the test machine. With `embeddinggemma:300m` we also tried up to 8,000 characters: 40% slower and no better (62%).

## Approach

Everything arrives in one pull request from `feat/003-kafka-import`, split into small commits.

### The command

```bash
docker compose run --rm import
```

`import` is a second service in `compose.yaml` that uses the backend image and starts, does its work and ends. It turns the application into a command with the Spring profile `import`. It belongs to a Compose profile, so `docker compose up` ignores it and Ollama. It can run while the application is in use.

1. Reads the messages of Kafka's main branch into a temporary folder, and keeps them by Jira key.
2. Reads Jira in pages of 500 and saves each incident as soon as it is ready.
3. Downloads the embedding model if it is missing, the first time only.
4. Prepares the imported incidents that have no valid vector, in groups of 8, and saves each group.
5. Prints the summary.

It ends with code 0 if it finished, even if it skipped incidents, and with 1 if it had to stop. Running it again continues: saved incidents do not change, and prepared ones are not prepared again.

### Code

- `incident.kafka` is a new package with the Jira client, the Git reader, the cleaning of personal data, the mapping and `KafkaImportService`. It saves through `ImportedIncidentService`, in `incident`, because repositories stay inside their package.
- `triage` appears with `EmbeddingService` and our own `EmbeddingPort`. `triage.ai` implements it with Spring AI and Ollama, and adds the text format each model expects.
- The command lives in `triage`, because it needs both and `incident` never calls `triage`.
- Spring AI arrives with this spec, only for embeddings. Its chat stays off until 004.
- Each incident is saved in its own transaction, so a bad one does not affect the rest. The model is never called inside a transaction.

### Mapping

| Field | From |
| --- | --- |
| Title | Jira summary |
| Type | Bug, Improvement, New Feature and Task map to the type with the same name. The query asks only for these four |
| Component | The first one in Jira, by the table in the [catalogue](../README.md#catalogue). A name that is not there becomes `OTHER`: 80 incidents today |
| Priority | The value with the same name |
| Created, updated, resolved | The three Jira dates |
| Resolution | The longest message, without its title, among the commits whose title has the key in any letter case |

An incident with an unknown type or priority, or without a date, counts as failed and the rest continue. Only its key and the reason are logged.

### Personal data

- The request to Jira lists the fields it wants. Reporter, assignee and comments are never downloaded.
- Git does send authors and emails. They stay in the temporary folder, which is deleted at the end, also after an error.
- Lines such as `Reviewers:`, `Author:` or `Co-authored-by:` are removed, with the lines that continue them, before anything is measured, saved or logged.
- Emails become `[email]` and mentions become `[user]`. Java annotations such as `@Override` stay.
- In the real data, after cleaning, 4 of about 2,400 solutions still have the name of a known contributor inside a sentence. The README states this limit.

### Failures

| Situation | What happens |
| --- | --- |
| Jira or Git does not answer, or answers `429` or `5xx` | Three more attempts, with growing waits or the wait the server asks for, up to a minute. Then it stops and names the server |
| The model cannot be downloaded or does not answer | It stops and says that the incidents are saved and the command can be repeated |
| Long description | Only its first 2,000 characters are prepared; the stored text does not change |

## API changes

`GET /api/v1/incidents/{id}` and the other answers with a full incident add two values, `null` unless it was imported:

- `jiraKey`, for example `KAFKA-21754`.
- `jiraUrl`, built from the key. No address from the imported text is used.

The incident page shows them as one link that opens in a new tab. There are no new endpoints or error codes.

## Data changes

`V3__add_jira_key.sql` adds `jira_key` to `incident`: unique, and present only when the source is `KAFKA_JIRA`.

`V4__create_incident_embedding.sql` enables the `vector` extension and creates one table.

| Column | Type | Rule |
| --- | --- | --- |
| `incident_id` | `uuid` | Primary key, references `incident`, deleted with it |
| `model` | `varchar(100)` | Not null, the model that created the vector |
| `text_hash` | `char(64)` | Not null, SHA-256 of the text that was prepared |
| `embedding` | `vector(1024)` | Not null |
| `created_at` | `timestamptz` | Not null |

A vector is valid if its model is the active one and its hash matches the current text. This is how the command knows what is left to do. The search has no index, as `docs/architecture.md` explains.

## Configuration

| Variable | Default | Use |
| --- | --- | --- |
| `IMPORT_LIMIT` | 3000 | Most incidents to import |
| `EMBEDDING_MODEL` | `qwen3-embedding:0.6b` | Local model for similarity search |

Changing the model to one with another vector size also needs a migration.

## Test plan

No test uses the network. Jira is a small local HTTP server with invented answers, Git is a repository created by the test, and the model is a fake.

| Criterion | Test level | What it checks |
| --- | --- | --- |
| AC-003-01 | Integration | From an empty database, incidents are `RESOLVED`, with key and link, and stop at the limit |
| AC-003-02 | Integration | A second run leaves rows, versions and vectors identical |
| AC-003-03 | Integration | A changed title updates the row and its vector; a changed priority updates only the row |
| AC-003-04 | Integration | The model fails after one group; the next run asks only for the rest |
| AC-003-05 | Unit, integration | Every form of people line found in the real data; invented names appear in no column and no log line |
| AC-003-06 | Unit | Emails and mentions are replaced; annotations and `java.base@21.0.2` stay |
| AC-003-07 | Unit | Every Jira component in the table, an unknown one, and the first of several |
| AC-003-08 | Unit, integration | No commit, 99 and 100 characters, only a revert, and the count of each reason |
| AC-003-09 | Integration | An incident of the application is identical after the import |
| AC-003-10 | Review | README: source, both links and the command |
| AC-000-01, AC-000-08 | End to end | CI already starts the application with no Ollama; it must keep working |
| AC-000-06 | Integration | The OpenAPI document includes the two new values |
| AC-000-07 | Frontend unit | The link only appears if imported, and text with HTML stays text |

Tests also cover `429` with and without a wait, a server that never recovers, a malformed incident between two good ones, a description of 32,768 characters, and the deletion of the temporary folder after an error.

Before asking for the merge, the import runs twice against the real Jira and Git. The pull request gives both summaries and the time each took.

## New dependencies

| Dependency | Version | Purpose |
| --- | --- | --- |
| `org.eclipse.jgit` | 8.0.0.202612020050-r | Reads the commit messages of Kafka. New |
| `spring-ai-starter-model-ollama` | Spring AI BOM, 2.1.1 | Already in `docs/tech-stack.md` |

`docs/tech-stack.md` gains the first row and the embedding model. It loses `spring-ai-starter-vector-store-pgvector`.

## Risks

| Risk | Response |
| --- | --- |
| Preparing the text is slow on a computer without a graphics card | About 20 minutes estimated for all incidents on 4 processor cores. It only happens once, and it can stop and continue |
| Apache changes or closes public access to its Jira | The application works without the import, and what was imported stays |
| `docker compose down` does not stop Ollama, because it belongs to a profile | Checked. The README gives the full command, `docker compose --profile import down` |
| An incident changes page while Jira is being read | The key prevents duplicates. One could be missed, and the next run would find it |
| The model was chosen with a small sample | It is enough to compare candidates, not to promise a quality. Spec 005 measures it properly and sets the threshold |
