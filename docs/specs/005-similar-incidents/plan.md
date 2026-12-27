# 005: Plan

Status: Approved
Spec: [spec.md](spec.md)

## Decisions for the owner

The owner approved these recommendations on 27 December 2026.

| # | Question | Recommendation | Why | Alternative |
| --- | --- | --- | --- | --- |
| 1 | How similar must a case be to appear? | 0.65 or more, on a scale where 1 is the same text | It is the lowest value, in steps of 0.05, at which none of 40 texts that have nothing to do with Kafka found a case. It keeps almost every linked incident that the search can find ([measurement](#measurement)) | 0.70: fewer cases and closer ones, but 29% of the incidents would show none, instead of 11% |
| 2 | What does the evaluation compare with? | Two small files in the repository: 136 pairs of Jira keys that Jira links to each other, and 40 invented incidents about other subjects | Anyone gets the same result, without calling Jira again. The files have no text of Jira and no personal data | Read the links from Jira each time: always current, but the result changes from one day to the next |
| 3 | How is the evaluation started? | With its own command, `docker compose run --rm evaluate-search` | It needs no chat model and no key, and should take under a minute, because the import already saved the vectors | Add it to `evaluate`: one command, but it takes about 20 minutes and can cost money |

### Changes to the spec

Planning showed cases that the spec does not cover. The owner approved them with this plan, and `spec.md` already includes them:

- "Not ready" has two forms: being prepared, and not prepared because something failed. Only the second one offers the retry.
- While the new text of an edited incident is being prepared, that incident does not appear in the results of others either.
- Incidents created before this feature are prepared the first time it starts.
- The search works from any incident, also from a resolved or an imported one.
- The page shows the start of a long solution, with a button to read all of it. The longest has more than 11,000 characters.
- The command that prepares every incident again is the import, which will include the incidents of the application.

## Measurement

Measured on 27 December 2026 with the 2,373 incidents that meet the rules of the import that day, `qwen3-embedding:0.6b`, Ollama 0.40.26 and no graphics card.

Jira links 226 of them to another one in the set. For each, we checked whether a linked incident was among the five most similar of all the others:

| Lowest similarity | Linked incident in the first five | Unrelated texts that find something, of 40 | Incidents with at least one case | Cases shown, on average |
| --- | --- | --- | --- | --- |
| None | 54.0% | 40 | 100% | 5.0 |
| 0.60 | 53.5% | 1 | 96.5% | 4.5 |
| **0.65** | **50.4%** | **0** | **88.6%** | **3.6** |
| 0.70 | 43.4% | 0 | 71.3% | 2.2 |
| 0.75 | 34.5% | 0 | 42.9% | 0.9 |

- **The 73% in the plan of 003 was optimistic.** It searched among 500 incidents, and this one searches among all of them. Choosing five at random would be right 0.2% of the time.
- A link is an approximate reference. It often means "see also" and not "same problem", and a good result without a link counts as an error.
- We read the titles of 60 results. Those under 0.65 usually share only the area of Kafka. Even above 0.70, some are related but do not solve the same problem.
- The threshold depends on very few texts. One about updating a logging library reached 0.649, because Kafka has incidents about the same thing.
- We also wrote 20 short incidents about Kafka, as a user would. With 0.65, 19 find a case. The other one, about a wrong default value in the documentation, loses a good result of 0.58.

Measured again with the finished `evaluate-search` command, the figures are slightly lower: at 0.65, 50.4% of the linked incidents appear, 86.5% of the incidents have one case or more, 76.4% two and 68.4% three. No unrelated text finds anything from 0.60, so 0.65 leaves a small margin. The README has the whole table.

In this first measurement, at 0.65, 79% of the incidents have two cases or more, and 71% have three or more. Spec 006 will use this to decide how many cases are enough.

## Approach

Everything arrives in one pull request from `feat/005-similar-incidents`, split into small commits: backend first, then interface.

### Preparing the text

1. `IncidentService` already publishes `IncidentTextChanged` when an incident is created or its text really changes.
2. In the same transaction, `triage` deletes the vector of the old text. A vector of an incident of the application is therefore always of its current text.
3. After the commit, the id goes to `EmbeddingWorker`, with one thread of its own. It does not wait behind the classification, which takes about ten times longer.
4. The worker downloads the model if it is missing, reads the text and asks for its vector, outside any transaction.
5. In a new transaction it locks the incident and compares the hash of its text. If the text changed meanwhile, the vector is discarded. The new text already has its own turn.

The missing vectors are the queue, so there is no new table or migration. When the application starts, it takes up every incident of the application without a vector of the active model.

### State of an incident

| State | When |
| --- | --- |
| `READY` | It has a vector of the active model and of its current text |
| `PREPARING` | It has none, and it is waiting in the worker or being prepared |
| `NOT_PREPARED` | It has none and nobody is preparing it, for example because Ollama does not answer |

The worker keeps in memory how many times each incident is waiting. This is enough because the application runs as one process and a restart takes up the missing ones. An imported incident is normally `READY`. If the import stopped halfway, an agent can prepare it from its page.

### Searching

One query in `EmbeddingRepository` returns the five nearest incidents with their similarity, which is 1 minus the cosine distance. It leaves out the incident itself, those that are not `RESOLVED` and the vectors of other models. Equal similarities are ordered by id.

- The code removes those under the threshold after the query. If the query found nothing at all, there is nothing to compare with, and the page suggests the import.
- `triage` then asks `IncidentService` for the details of those ids. It only returns the ones that are still `RESOLVED`.
- `SimilarIncidentService` does all this, and spec 006 will use it too.
- The search reads the current status, so a resolved incident appears and a reopened one disappears at once, without preparing anything.

### Failures

| Situation | What happens |
| --- | --- |
| Ollama does not answer | Two more attempts, after 2 and 10 seconds. Then `NOT_PREPARED` |
| An answer takes more than 60 seconds | It counts as a failed attempt. Today embeddings have no time limit, so the adapter gets its own connection, as chat has |
| The download fails | The incidents that were waiting become `NOT_PREPARED`, so each one does not try the same download again |
| The application stops halfway | The next start takes it up |

`EmbeddingPort` will throw the same `ModelFailureException` as the chat, so both share the code that tries again. `EmbeddingUnavailableException` disappears. The import also tries again before it stops. The log never has the text.

### Interface

- A new section, "Similar resolved incidents", after the description. A USER does not see it and the page does not ask for it.
- Each case shows its title as a link, its source, component, similarity as a percentage and solution. Imported ones also link to Jira.
- Solutions over 500 characters show the start and a button that says whether the rest is open. That is about a third of them.
- While it is `PREPARING`, the page asks again every 3 seconds, and stops when it changes or the page is left.
- `NOT_PREPARED` explains it and offers "Prepare again". An empty list says that no similar case was found or, with nothing to compare, how to run the import.

## API changes

Both need a token and the role AGENT or ADMIN.

| Method and path | Request | Success | Errors |
| --- | --- | --- | --- |
| `GET /api/v1/incidents/{id}/similar` | None | `200`, similar incidents | `400`, `403`, `404` |
| `POST /api/v1/incidents/{id}/similar/retry` | None | `200`, similar incidents | `400`, `403`, `404` |

- The answer is `status`, `nothingToCompare` and `incidents`. The last one is empty unless the status is `READY`.
- Each incident is `id`, `title`, `source`, `component`, `similarity` from 0 to 1, `resolution`, `jiraKey` and `jiraUrl`. The component and the two of Jira can be `null`.
- Being not ready is a state of the page and not an error, so it answers `200`. In 006 it is an error, `409 SEARCH_NOT_READY`, because a suggestion cannot be made.
- A retry changes nothing if the incident is `READY` or `PREPARING`, so pressing twice is harmless.
- There are no pages, because there are never more than five.

## Data changes

None. The table of 003 is enough, and the search has no index, as `docs/architecture.md` explains.

## Configuration

| Variable | Default | Use |
| --- | --- | --- |
| `SIMILARITY_THRESHOLD` | 0.65 | Lowest similarity to show a case, from 0 to 1 |
| `EMBEDDING_MODEL` | `qwen3-embedding:0.6b` | Already exists. Now the application needs it too, not only the import |

To change the embedding model: set it, run the import, run the evaluation and set the threshold that it gives. Until then, the vectors of the old model are ignored.

## Evaluation

```bash
docker compose run --rm evaluate-search
```

It works like `evaluate`: a service with the same image and the Spring profile `evaluate-search`. It needs the import first and changes nothing.

- It prints recall@5 without a threshold and with each value from 0.50 to 0.80, the unrelated texts that find something, and how many incidents have one, two or three cases.
- It chooses the lowest value at which no unrelated text finds a case, and says whether it is the configured one.
- It uses the saved vectors. Only the 40 unrelated texts go to the model.
- It leaves out the pairs with an incident that was not imported, and says how many.
- The README publishes the result.

## Test plan

No test calls a real model. The fake one returns the vectors that each test chooses, so the similarities are known.

| Criterion | Test level | What it checks |
| --- | --- | --- |
| AC-005-01 | Data slice, integration | Seven cases above the threshold: the best five, in order; one exactly at the threshold appears, one just below does not |
| AC-005-02 | Data slice | A resolved incident does not find itself |
| AC-005-03 | Data slice | `OPEN` and `IN_PROGRESS` with the same vector do not appear |
| AC-005-04 | Integration | Resolve, search, reopen, search |
| AC-005-05 | Integration, frontend unit | Nothing above the threshold, and nothing to compare with: two different messages |
| AC-005-06 | Integration, frontend unit | With the model blocked, `PREPARING`; with the model down, `NOT_PREPARED`; both differ from an empty list |
| AC-005-07 | Integration | The results change after an edit; a vector that arrives after a newer edit is discarded; the same text again prepares nothing |
| AC-005-08 | Data slice, integration | Vectors of another model are ignored, both of the incident and of the cases |
| AC-005-09 | Unit, integration | Recall and threshold over known vectors; a pair that was not imported; without an import, a clear message and code 1 |
| AC-000-03 | Web slice | Both endpoints without a token, as USER, AGENT and ADMIN |
| AC-000-07 | Frontend unit | A title and a solution with HTML stay text |
| AC-000-08 | Integration, end to end | With the model down: create, read, edit and resolve |
| AC-000-10 | Frontend unit | Loading, preparing, failed, empty and with results; the page stops asking when it is left |

Tests also cover:

- two retries at once, which make one call;
- an edit while the previous text is being prepared;
- a case that is reopened between the query and its details;
- incidents without a vector at startup;
- a failed download with several incidents waiting;
- an imported incident without a vector, prepared from its page;
- a description whose cut at 2,000 characters would split an emoji.

CI still has no Ollama. The end-to-end journey sees "not prepared", and the rest of the page works.

Before asking for the merge, the real import, the evaluation and one incident from its creation to its similar cases run with the local model. The pull request gives the results.

## New dependencies

None.

`docs/architecture.md` gains the flow of the preparation and the reason for the queue without a table. The README gains the command, the variable, the results and their limits.

## Risks

| Risk | Response |
| --- | --- |
| Half of the known links do not appear among the five | The README publishes the figure. The page calls them similar cases, not solutions, and shows how similar each one is |
| 40 unrelated texts are few to choose a threshold | It is configuration, and the evaluation shows the values around it |
| The first incident also downloads the embedding model, 639 MB more than today | The README says it: 6.3 GB in total the first time. It happens in the background |
| Without Ollama there are no similar cases, even with a key for Claude or another provider | It follows from keeping embeddings local. The page says so, and the README corrects its advice to start without Ollama when there is a key |
| The classification and the embedding model run at the same time on the same processor | One vector takes about half a second. The real run measures both together |
