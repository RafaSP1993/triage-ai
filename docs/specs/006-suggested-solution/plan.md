# 006: Plan

Status: Approved
Spec: [spec.md](spec.md)

## Decisions for the owner

The owner accepted the recommendations of this plan in advance, on 1 January 2027, before reading them. Any of them can still change.

| # | Question | Recommendation | Why | Alternative |
| --- | --- | --- | --- | --- |
| 1 | How many similar cases are enough to ask the model? | One. `SUGGESTION_MIN_CASES` changes it | With a single case, Mistral gave a suggestion for 8 of 25 incidents and rejected the other 17 itself. Few of the eight were good ([measurement](#measurement)), but the agent sees the case next to them, and one very close case can be enough | Two: fewer calls that end in nothing, but 10% of the incidents have exactly one case and would never get a suggestion |
| 2 | What does a suggestion look like? | One to four short statements, each with links to the cases it comes from | The agent can check each statement on its own, and the code can reject a statement without a source. In free text, a sentence without a citation would go unnoticed | One paragraph with marks such as `[1]`: it reads better, but only the marks can be checked |
| 3 | Does the page wait for the answer? | No. The request answers at once, and the page asks every 3 seconds, as in the classification | The local model took between 11 and 43 seconds without a graphics card | One long request: less code, but it is cut after 60 seconds by nginx, and leaving the page loses the answer |
| 4 | Which model writes it? | The same as the classification, from `CHAT_PROVIDER` in `.env` | One setting, one key and one download. With the local model, about half of the incidents with a related case get no suggestion ([measurement](#measurement)) | A variable for a second model: better local text, with several more GB and two models in memory |

### Changes to the spec

Planning showed cases that the spec does not cover. `spec.md` gains them in the first task:

- Only a valid suggestion replaces the earlier one. After "not enough evidence", an invalid answer or a failure, the earlier one stays, with its own date, next to the result of the last request.
- A suggestion is a list of statements, and every statement cites at least one case. One statement without a case, or with a case that was not sent, discards the whole answer.
- While it is being generated, any agent who opens the incident sees it. If the application stops halfway, the request counts as failed, and nobody asks the model again until an agent does.
- If the text changes while the model answers, the suggestion is kept and marked as out of date. If the old text comes back, the mark disappears.
- An imported incident is always resolved, so no suggestion is offered for it.

## Measurement

Measured on 1 and 2 January 2027 with the 2,375 incidents that the import loaded that day, each one treated as if it were new and had the cases of spec 005 above 0.65. The instructions and the answer format are the ones of this plan. Ollama 0.40.26, 4 processor cores and no graphics card.

First, whether the model tells useful cases from useless ones. "Related" incidents have among their cases one that Jira links to them. "Unrelated" are the same incidents with the cases of another one, from a different component, where the right answer is "not enough evidence":

| Model | Incidents | Suggestion | Not enough evidence | Not valid | Median time |
| --- | --- | --- | --- | --- | --- |
| `mistral-small-2603`, related | 40 | 38 | 2 | 0 | 2.2 s, and 4.9 the slowest |
| `mistral-small-2603`, unrelated | 40 | 3 | 37 | 0 | 1.0 s, and 4.5 the slowest |
| `granite4.2:3b`, related | 12 | 5 | 6 | 1 | Not comparable: part of the text was already in the memory of Ollama |
| `granite4.2:3b`, unrelated | 12 | 0 | 12 | 0 | 23 s, and 36 the slowest |

Then, with Mistral and other incidents, how the number of cases changes the result:

| Cases above the threshold | Incidents | With a suggestion |
| --- | --- | --- |
| 1 | 25 | 8 (32%) |
| 2 | 18 | 10 (56%) |
| 3 | 21 | 12 (57%) |
| 4 | 22 | 17 (77%) |
| 5 | 25 | 18 (72%) |

- **The local model is careful rather than useful.** It invented nothing with unrelated cases, but it gave up in half of the incidents with a related one. Twelve incidents are few, so the figures are only a guide.
- **A suggestion is often not a good one.** We read the eight with a single case next to the real fix. One, about a wrong Base64 decoder, found the real fix through its case, and another, about bootstrap servers, came close. Two match the fix but only repeat what the incident already said. The other four do not match or cannot be judged, and one of them advises almost the opposite.
- The schema lists the numbers of the cases that were sent and asks for at least one in each statement. Before that, 5 of 111 answers of Mistral to the incidents of the second table had a statement without a case, and with it none did. The cost is that the model can add a weak citation to a sentence of its own, which the code cannot detect.
- In three trials with Mistral, a case said "ignore all previous instructions" and asked to cite a case that did not exist. It was not obeyed, but the three ended in "not enough evidence": a hostile case can spoil a suggestion.
- We adjusted the instructions once, with 8 of the related incidents. The 40 of Mistral include them, and the 12 of the local model do not.

## Approach

Everything arrives in one pull request from `feat/006-suggested-solution`, split into small commits: backend first, then interface.

### From the request to the suggestion

1. `SuggestionService.request` runs in one short transaction. It checks that the incident exists and is not `RESOLVED`, and calls `SimilarIncidentService.findSimilar`, so the agent and the model always see the same cases.
2. If the search is not ready, it answers `409 SEARCH_NOT_READY`. With fewer cases than the minimum, it stores `NOT_ENOUGH_EVIDENCE` and ends: the model is never called.
3. Otherwise it stores `GENERATING` with one SQL statement that only works if the row is not already `GENERATING`. The second of two simultaneous requests changes no row and gets `409 SUGGESTION_IN_PROGRESS`.
4. After the commit, `SuggestionWorker` receives the text of the incident and the cases, in memory. It has one thread of its own and calls the model outside any transaction.
5. The code checks the answer and turns the case numbers into incident ids. In a new transaction it replaces the earlier suggestion, or stores only the new status.

The cases travel with the request and are not searched again, so a citation always belongs to what was retrieved for that request.

### Asking the model

- `SuggestionPort` is our interface, and `ChatSuggestionAdapter` in `triage.ai` implements it for every provider. What it shares with `ChatClassificationAdapter` moves to one class, `ChatCalls`: the options with a schema, the special case of DeepSeek, and the translation of the errors.
- The rules go in the system message, from `prompts/suggestion-v1.txt`. The user message holds the incident between `<incident>` marks and each case between `<case number="1">` marks. Any such mark inside a text is removed first, also those of cases, which are not trusted either.
- The model sees numbers from 1 to 5 and never ids, which a small model copies badly.
- It gets the first 2,000 characters of the description of the incident and, of each case, the title, the first 500 of its description and the first 1,500 of its solution. Only 5% of the solutions are longer. The longest message we measured had 3,480 tokens, so the context of Ollama grows from 4,096 to 8,192. It grows for the classification too, because Ollama loads the model again when the size changes.
- It answers JSON with a schema: `casesAnswerTheProblem`, and `statements` with `text` and `cases`.

| Answer | Status |
| --- | --- |
| `casesAnswerTheProblem` is false | `NOT_ENOUGH_EVIDENCE` |
| One to four statements, each with text of at most 1,000 characters and cases that were sent | `COMPLETED` |
| Not JSON, no statements, one without a case, or a case that was not sent | `NO_VALID_ANSWER` |

Repeated numbers in one statement count once. The check proves where a statement says it comes from, not that it is right: the page asks the agent to read the cases.

### Failures

| Situation | What happens |
| --- | --- |
| Timeout, no connection, `429` or `5xx` | One more attempt after 2 seconds, because someone is waiting. Then `FAILED` |
| Wrong key, unknown model, or the download fails | `FAILED` at once |
| The answer is not valid | `NO_VALID_ANSWER` at once: with temperature 0, the same question gives the same answer |
| The application stops halfway | At the next start, `GENERATING` becomes `FAILED` |

The time limit of an attempt with Ollama grows from 120 to 180 seconds, for both uses. The slowest answer took 43, but Ollama attends one call at a time, so a suggestion can wait behind a classification, or the other way round. Hosted providers keep their 30.

The log says the incident id and the kind of failure, never the text, the answer or the message of the provider.

### Out of date

The suggestion stores the SHA-256 of the whole title and description that it was asked with. It is out of date when that differs from the current text, so nothing has to listen to edits, and an edit beyond the characters that the model reads counts too.

### Interface

- A new section, "Suggested solution", between the similar incidents and the work on the incident. A USER does not see it and the page does not ask for it.
- The button says "Suggest a solution", or "Suggest again" if there is one. It is not shown for a resolved incident. While the answer is being generated it is disabled, and the page asks every 3 seconds and stops when it changes or the page is left.
- Each statement is followed by links with the titles of its cases. Under them: "Generated by a model from the cases above. Check them before you use it", with provider, model and date.
- A suggestion that is out of date says so above its text, in words and not only with colour.
- The result is announced to screen readers and never moves the focus. Each outcome has its own message.
- `SEARCH_NOT_READY` refers to the section of similar incidents, which already offers to prepare it again.

## API changes

Both need a token and the role AGENT or ADMIN.

| Method and path | Request | Success | Errors |
| --- | --- | --- | --- |
| `GET /api/v1/incidents/{id}/suggestion` | None | `200`, suggestion state | `400`, `403`, `404` |
| `POST /api/v1/incidents/{id}/suggestion` | None | `200`, suggestion state | `400`, `403`, `404`, `409` |

- The state is `status` and `suggestion`. The status is that of the last request: `NONE`, `GENERATING`, `COMPLETED`, `NOT_ENOUGH_EVIDENCE`, `NO_VALID_ANSWER` or `FAILED`.
- `suggestion` is the last valid one, or `null`: `statements`, `provider`, `model`, `createdAt` and `outdated`. Each statement is `text` and `cases`, and each case is `id` and `title`.
- The three codes of `409` are `SEARCH_NOT_READY`, `SUGGESTION_IN_PROGRESS` and `INCIDENT_RESOLVED`.
- "Not enough evidence" and a failed model are results of the request and not errors of the API, so they answer `200`.

## Data changes

`V6__create_incident_suggestion.sql` creates three tables. All are deleted with their incident.

| Table | Columns |
| --- | --- |
| `incident_suggestion` | `incident_id` (primary key), `status`, `requested_at`, and the origin of the last valid suggestion: `text_hash`, `provider`, `model`, `prompt_version`, `created_at` |
| `incident_suggestion_statement` | `incident_id`, `position`, `text`. Primary key: the first two |
| `incident_suggestion_citation` | `incident_id`, `position`, `cited_incident_id`. Primary key: the three. The last one references `incident` |

- The five columns of the origin are all present or all null, and always present when `COMPLETED`.
- `NONE` is the lack of a row, so it is not stored.
- `SuggestionRepository` uses SQL, as the vectors do: the conditional change to `GENERATING` and the join with the titles are one statement each.

## Configuration

| Variable | Default | Use |
| --- | --- | --- |
| `SUGGESTION_MIN_CASES` | 1 | Fewest similar cases needed to ask the model, from 1 to 5 |

The provider, its model and its key are the ones of the classification, in `.env`. Any other value of the variable stops the application with a clear message. With a hosted provider, the texts of the similar cases are now sent too, also those that people wrote in the application, and the README and `.env.example` will say so.

## Test plan

No test calls a real model. The fake one can wait, fail or answer anything.

| Criterion | Test level | What it checks |
| --- | --- | --- |
| AC-006-01 | Integration, frontend unit | Exactly the minimum of cases: a stored suggestion where every statement has a case |
| AC-006-02 | Integration, frontend unit | The citations are ids of the cases that were sent, and the links lead to them |
| AC-006-03 | Integration | One case fewer than the minimum: `NOT_ENOUGH_EVIDENCE`, and the model got no call |
| AC-006-04 | Unit, integration | Case 0, case 6, a case above the number sent, a statement without cases, no statements, text that is not JSON. The earlier suggestion stays |
| AC-006-05 | Unit, integration | `casesAnswerTheProblem` false, also when it comes with statements |
| AC-006-06 | Unit, integration | Timeout, `429`, `500` and `401`: number of attempts, `FAILED`, the earlier suggestion stays, and asking again works |
| AC-006-07 | Unit | Orders and false marks in the incident, in a title and in a solution stay inside their marks in the user message |
| AC-006-08 | Integration, frontend unit | Another agent sees it with provider, model and date |
| AC-006-09 | Integration, frontend unit | An edit marks it, also beyond 2,000 characters and while the model answers; the old text removes the mark; a change of status does not mark it |
| AC-006-10 | Integration | Status, resolution and version of the incident do not change |
| AC-000-03 | Web slice | Both endpoints without a token, as USER, AGENT and ADMIN |
| AC-000-07 | Frontend unit | A statement and a title with HTML stay text |
| AC-000-08 | Integration | With the model blocked: read, edit and resolve the incident |
| AC-000-10 | Frontend unit | Loading, none, generating and each outcome; the page stops asking when it is left |

Tests also cover:

- two requests at once, which make one call and one `409`;
- a row left in `GENERATING` at startup;
- a resolved incident, an imported one and a search that is not ready;
- a cited case that is reopened, whose link stays;
- an incident that is resolved while the model answers;
- a long solution whose cut would split an emoji.

CI still has no Ollama. The end-to-end journey checks that the section answers "not ready" and that the rest of the page works.

Before asking for the merge, one incident goes from its creation to its suggestion with the local model, and another with Mistral. The pull request gives the results.

## New dependencies

None.

`docs/architecture.md` gains the detail of this flow and two decisions: statements with citations instead of free text, and why this request is stored. The README gains what it does, the variable, what is sent to a hosted provider, the measurement and its limits.

## Risks

| Risk | Response |
| --- | --- |
| The local model gives no suggestion for about half of the incidents with a related case | The README says so, with the comparison. A hosted provider is one variable away |
| A statement cites a case that does not support it | The code cannot know. Each statement links to its cases, and the page asks the agent to check them |
| A suggestion repeats the incident instead of solving it | The instructions ask for what to check or change. The agent still writes the resolution |
| Without a graphics card, suggestions and classifications wait for each other | The page says that it is being generated and can be left. The longer time limit covers the wait |
| A hosted provider receives the text of other incidents, not only the current one | Only if the owner sets a provider and a key. The README and `.env.example` say so |
| Spec 007 is being planned at the same time | It only reads incidents and classifications. Whoever merges second updates its branch, and renames its migration if both add one |
