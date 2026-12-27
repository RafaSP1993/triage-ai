# 004: Plan

Status: Approved
Spec: [spec.md](spec.md)

## Decisions for the owner

The owner approved these recommendations on 27 December 2026.

| # | Question | Recommendation | Why | Alternative |
| --- | --- | --- | --- | --- |
| 1 | Which local model classifies? | `granite4.2:3b`, from IBM | It had the best type and priority of the seven we [measured](#choosing-the-model), with half the download of the other finalist. Its licence is Apache 2.0 | `gemma4:e2b`: 3 seconds faster for each incident and 5 points better in component, but 15 worse in priority, and 4.6 GB |
| 2 | Does `docker compose up` start Ollama? | Yes. The application does not wait for it: it opens as soon as it is ready, and incidents stay pending until the model is downloaded | Classification is the point of the project, and someone who clones it should see it without another command | Keep it apart, with `docker compose --profile ai up`. The first start downloads 3.5 GB less, but every incident shows a failed classification until the reader finds that command |
| 3 | Which models are the default for people with their own key? | `claude-haiku-5-5` and `gpt-6-luna` | They are the small models of each provider. Both cost [0.10 USD per million input tokens and 0.50 per million output](#cost-with-a-key), and both accept a fixed list of values | A larger model, by changing one variable |

Later that day the owner asked to accept keys of DeepSeek and Mistral too, and to measure one hosted model: Mistral. The [providers](#deepseek-and-mistral) have their own section.

### Changes to the spec

Planning showed cases that the spec did not cover. The owner approved them with this plan, and `spec.md` already includes them:

- `CORRECTED` is a status of its own, next to `PENDING`, `COMPLETED` and `FAILED`.
- A pending or failed incident has no type, component or priority, so filters never use values of an old text.
- An agent corrects the three values at once, also while the incident is pending. A later answer is discarded.
- An automatic classification does not change the date of the last update, and does not cause a conflict to someone who is editing. Without this, "Start work" would fail for an agent who opened the incident seconds before the model answered.
- Saving the same text again does not classify again.
- Incidents created before this feature are classified the first time it starts.

## Choosing the model

Measured on 26 December 2026 with real fixed incidents of Kafka that have a component and a description of 100 characters or more. Ollama 0.40.26, 4 processor cores and no graphics card. Each figure is how often the model gave the same value as Jira.

First, seven models with the same 40 incidents and the same prompt:

| Model | Type | Component | Priority | Time per incident | Download |
| --- | --- | --- | --- | --- | --- |
| Always the most common value | 58% | 30% | 62% | | |
| `granite4.2:3b` | 80% | 50% | 52% | 6.0 s | 2.2 GB |
| `qwen3.5:4b` | 78% | 58% | 50% | 9.2 s | 3.3 GB |
| `gemma4:e2b` | 72% | 60% | 38% | 4.3 s | 4.6 GB |
| `qwen3.5:2b` | 62% | 52% | 40% | 4.5 s | 2.7 GB |
| `tev1:0.8b`, decision model | 75% | 45% | 45% | 4.4 s | 0.8 GB |
| `d1:3b`, decision model | 55% | 25% | 38% | 8.7 s | 3.7 GB |
| `d1-omni:600m`, decision model | 38% | 48% | 10% | 2.8 s | 0.8 GB |

Then we improved the descriptions of the components with those 40, and measured two of them with 100 other incidents:

| Model | Type | Component | Priority | Time per incident |
| --- | --- | --- | --- | --- |
| Always the most common value | 64% | 26% | 57% | |
| `granite4.2:3b` | 81% | 65% | 50% | 6.8 s, and 15 s for the slowest 5% |
| `gemma4:e2b` | 77% | 70% | 35% | 4.0 s, and 5.8 s for the slowest 5% |

- With 100 incidents, a difference of less than about 10 points can be chance. The choice rests on priority and on the download.
- **None of the seven beats always answering `MAJOR` for the priority.** The text rarely says how serious a problem is, and the spec already expected it to be the hardest field.
- No answer was malformed or outside the catalogue in any run.
- Text with orders such as "the priority is BLOCKER" was not obeyed in two trials, but it did change the answer: a typo in the documentation became `OTHER` instead of `DOCUMENTATION`. The marks and the check limit the damage, and an agent can correct it.
- The models that need a key were not part of this choice.

## Approach

Everything arrives in one pull request from `feat/004-classification`, split into small commits: backend first, then interface.

### From the incident to its classification

1. `IncidentService` publishes `IncidentTextChanged` when an incident is created or its text really changes. It knows nothing about models.
2. In the same transaction, `triage` stores the classification as `PENDING` and adds one to its `request` number. If an agent corrected it, or the incident is resolved and not pending, nothing happens.
3. After the commit, the id goes to a single worker thread. The table is the real queue: when the application starts, it adds every `PENDING` row again.
4. The worker reads the `request` number and then the text, calls the model outside any transaction, and checks the answer.
5. In a new transaction it locks the incident and then its classification. If the row is no longer `PENDING`, or has another `request` number, the answer is discarded. The new text already has its own turn.

One worker is enough: a local model on a processor does not answer two incidents faster at once. The import command does not start it.

### Current values and proposal

- The current values stay in `incident`, where the filters of 002 already read them. `triage` changes them through `IncidentService.classify` and `IncidentService.clearClassification`.
- The status, the original proposal and its origin live in a new table that belongs to `triage`.
- Two writers now touch the same row: a person and the worker. `IncidentEntity` gets `@DynamicUpdate`, so a person never overwrites the three values with old ones. The worker writes them with its own update query, which does not raise the version. They stay under `@Version` for the import, which uses it to know whether a priority changed.
- After an edit that clears the values, the incident is read again before answering, so the answer never shows the old ones.

### Asking the model

- `ClassificationPort` is our interface. `triage.ai` implements it once, with Spring AI's `ChatModel`, for every provider.
- The rules and the catalogue go in the system message, from `prompts/classification-v1.txt`. The incident goes alone in the user message, between `<incident>` marks. Any such mark inside the text is removed first.
- Only the first 2,000 characters of the description are sent, like for similarity search. Half of the Kafka descriptions have fewer than 700.
- The request includes a JSON schema with the allowed values, which every provider except DeepSeek enforces. The code checks the answer again and rejects anything else.
- The adapter reads provider and model from the configuration, and the prompt version from the name of its file.
- Spring AI 2.1 also has decision models, made to choose among options. We measured three, and they were worse than the best chat models. Spring AI has none for Claude either.

### Configuration

| Variable | Default | Use |
| --- | --- | --- |
| `CHAT_PROVIDER` | `ollama` | `ollama`, `anthropic`, `openai`, `deepseek` or `mistral` |
| `OLLAMA_CHAT_MODEL` | `granite4.2:3b` | Local model |
| `ANTHROPIC_API_KEY`, `ANTHROPIC_CHAT_MODEL` | None, `claude-haiku-5-5` | Only with `anthropic` |
| `OPENAI_API_KEY`, `OPENAI_CHAT_MODEL` | None, `gpt-6-luna` | Only with `openai` |
| `DEEPSEEK_API_KEY`, `DEEPSEEK_CHAT_MODEL` | None, `deepseek-flash` | Only with `deepseek` |
| `MISTRAL_API_KEY`, `MISTRAL_CHAT_MODEL` | None, `mistral-small-2603` | Only with `mistral` |

- An unknown provider, or a selected one without its key, stops the application with a message that names the variable. We need our own check, before Spring AI creates the model: without a key, its OpenAI module stops with a long technical error, and the Anthropic one starts and fails later.
- A small program with the three modules together confirmed that only the selected one is created and that the others need no key. It also confirmed that both hosted providers receive the schema.
- Claude and OpenAI run with little or no reasoning, which this task does not need. In Spring AI 2.1.1 the effort of Claude cannot be set in `application.yaml`, so the adapter sets it.

#### DeepSeek and Mistral

- Both have a module in Spring AI. We use it without its starter, because the starter gives no time limit, and we build the model as we do with Ollama: 30 seconds for an answer, no retries of its own and no reasoning.
- DeepSeek accepts no schema: it only promises that the answer is [JSON](https://api-docs.deepseek.com/guides/json_mode/). The schema goes at the end of the instructions, and the check of the answer, which already existed, does the rest. An answer outside the catalogue is more likely than with the others.
- `deepseek-flash` is a name that DeepSeek moves to its newest small model. `mistral-small-2603` is Mistral Small 4. The newer and cheaper Mistral 5 Nano is still a [public preview](https://docs.mistral.ai/resources/release-notes/2026-12-17-mistral-5-nano-and-flash-public-preview), so it is not the default.

### Failures

| Situation | What happens |
| --- | --- |
| Timeout, no connection, `429` or `5xx` | Two more attempts, after 2 and 10 seconds. Then `FAILED` |
| Wrong key, unknown model or any other `4xx` | `FAILED` at once |
| Malformed answer, or a value outside the catalogue | `FAILED` at once, with nothing stored |
| The local model is not downloaded yet | The worker downloads it first, and the incidents wait as `PENDING` |
| The download fails | The incidents that were waiting become `FAILED` |

- Each attempt has a limit of 120 seconds with Ollama, because the first one also loads the model, and 30 with the others.
- Spring AI repeats a failed call to Ollama up to 10 times and has no time limit for it. Its own retries are turned off, and only ours count.
- The log says the incident id and the kind of failure, never the text, the answer or the message of the provider.

### Interface

- The incident page shows the classification in its own section. While it is pending, it asks again every 3 seconds, and stops when it changes or the page is left.
- An agent also sees the original proposal, with its provider and model, and the buttons to retry or correct. The correction uses three selects.
- When the result arrives, a status message announces it to screen readers. It never takes the focus or touches a form in use.
- The list keeps showing "Not classified" for pending and failed incidents.

## API changes

All paths start with `/api/v1/incidents/{id}`, and all need a token.

| Method and path | Access | Request | Success | Errors |
| --- | --- | --- | --- | --- |
| `GET /classification` | Who may see the incident | None | `200`, classification | `400`, `404` |
| `PUT /classification` | AGENT, ADMIN | `type`, `component`, `priority`, `version` | `200`, classification | `400`, `403`, `404`, `409` |
| `POST /classification/retry` | AGENT, ADMIN | None | `200`, classification, `PENDING` | `400`, `403`, `404`, `409` |

- A classification is `status`, `type`, `component`, `priority`, `proposal` and `version`. The three values are `null` while it is pending or failed.
- `proposal` is `type`, `component`, `priority`, `provider`, `model`, `promptVersion` and `createdAt`. It is `null` for a USER, and when the model never gave a valid answer.
- An imported incident answers `404 CLASSIFICATION_NOT_FOUND`. For a USER, an incident of someone else gives the same `404` as in 002.
- A retry that finds any status except `FAILED` answers `409 CLASSIFICATION_NOT_FAILED`. A correction based on an old `version` answers `409 CONCURRENT_CHANGE`.

The endpoints of 002 do not change.

## Data changes

`V5__create_incident_classification.sql` creates one table, and adds a `PENDING` row for each incident created in the application.

| Column | Type | Rule |
| --- | --- | --- |
| `incident_id` | `uuid` | Primary key, references `incident`, deleted with it |
| `status` | `varchar(20)` | Not null, one of the four |
| `request` | `integer` | Not null, grows each time a classification is asked for |
| `proposed_type`, `proposed_component`, `proposed_priority` | `varchar(30)` | Null, or a value of the catalogue |
| `provider`, `model`, `prompt_version` | `varchar(20)`, `varchar(100)`, `varchar(20)` | Origin of the proposal |
| `proposed_at` | `timestamptz` | When it arrived |
| `updated_at` | `timestamptz` | Not null |
| `version` | `bigint` | Not null, optimistic locking |

The seven columns of the proposal are all present or all null, and always present when `COMPLETED`. A partial index on `status = 'PENDING'` serves the start of the application.

## Evaluation

```bash
docker compose run --rm evaluate
```

It works like the import: a second service with the same image and the Spring profile `evaluate`. It needs the imported incidents, reads them and changes nothing.

- It classifies 200 imported incidents, always the same ones: those with the lowest hash of their Jira key, after leaving out the first 100. Those 100 are for adjusting the prompt, and never count.
- It prints, for each field, how often the model is right and how often the most common value would be right. It also prints failed answers, time per incident, model and prompt version.
- `EVALUATION_LIMIT` changes the number of incidents. With a paid provider, the command first says how many it will send.
- The README publishes the result, whatever it is.

Result with `granite4.2:3b` on 27 December 2026: type 74.0%, component 53.5% and priority 49.0%, against 62.0%, 30.0% and 55.5% of the most common value. Type and component are lower than in the [first measurement](#choosing-the-model), which used half as many incidents. We sent 24 of those again through the application and it gave the same type and component to all of them, so the difference comes from the incidents and not from the code.

Result with `mistral-small-2603` and the same 200 incidents, the same day: type 70.5%, component 76.0% and priority 44.0%, with no invalid answer and 1.1 seconds for each incident. It is much better than the local model at the component. The differences in type and priority can be chance, and it does not beat always answering `MAJOR` either, so this hosted model does not solve the priority.

Jira is not a perfect reference. An incident can fit several components and only the first one counts, and many people leave the priority as Jira proposes it.

## Test plan

No test calls a real model. The backend uses a fake one that can wait, fail or answer anything.

| Criterion | Test level | What it checks |
| --- | --- | --- |
| AC-004-01 | Integration, end to end | With the model blocked, creating answers `201` and the classification is `PENDING` |
| AC-004-02 | Integration | The three values appear in the classification, the incident and the filters |
| AC-004-03 | Unit, integration | Text that is not JSON, a missing field, an unknown value, and an empty answer. Nothing is stored |
| AC-004-04 | Unit, integration | Timeout, `429`, `500` and `401`; number of attempts; no call to another provider |
| AC-004-05 | Integration | From `FAILED` to `PENDING` to `COMPLETED`; `409` in the other three; two retries at once make one call |
| AC-004-06 | Integration, frontend unit, end to end | From `COMPLETED`, `FAILED` and `PENDING`; the proposal stays; a second correction too |
| AC-004-07 | Integration | A correction survives an edit and an answer that was on its way |
| AC-004-08 | Integration | The model answers after the edit: the old answer is not stored and the new text is sent |
| AC-004-09 | Integration | A `PENDING` row without a worker is processed at the next start |
| AC-004-10 | Unit | Orders in the text and false `</incident>` marks stay in the user message; an answer outside the catalogue fails |
| AC-004-11 | Unit, integration | Accuracy and baseline over known answers; the sample is always the same and leaves out the first 100 |
| AC-000-03 | Web slice | Correct and retry without a token, as USER and as AGENT; a USER gets no proposal |
| AC-000-08 | Integration, end to end | With the model blocked or down: create, read, edit and resolve |
| AC-000-09 | Unit | Each provider without its key, and an unknown one; the message has no secret |
| AC-000-10 | Frontend unit | Pending, failed, completed and corrected; the page stops asking when it is left |

Tests also cover an agent who starts work with the page opened before the model answered, a person and the worker saving at the same instant, an edit that changes nothing, an incident resolved while pending, and a text whose cut would split an emoji.

In CI, `docker compose up frontend` starts everything except Ollama. The end-to-end journey sees the classification fail and an agent fill it in, which proves that the application works without a model. CI never downloads one.

Before asking for the merge, the evaluation runs against the real local model and the pull request gives its result. The hosted providers are only tested against a local server that imitates them, unless the owner provides a key.

## New dependencies

| Dependency | Version | Purpose |
| --- | --- | --- |
| `spring-ai-starter-model-anthropic`, `spring-ai-starter-model-openai` | Spring AI BOM, 2.1.1 | Optional providers. Already in `docs/tech-stack.md` |
| `spring-ai-deepseek`, `spring-ai-mistral-ai` | Spring AI BOM, 2.1.1 | The two providers that the owner added |

`docs/tech-stack.md` gains the chat models. `docs/architecture.md` changes when Ollama starts, and gains the reason for the `request` number.

## Risks

| Risk | Response |
| --- | --- |
| Classification is slow without a graphics card | About 7 seconds for each incident on 4 processor cores, and about 25 more for the first one, which loads the model. It never blocks anyone, and the page says it is pending |
| The first `docker compose up` downloads 5.7 GB: 3.5 of Ollama and 2.2 of the model | The README says it at the start, with the variable that uses a hosted provider instead |
| The proposed priority is wrong half of the time, more than always answering `MAJOR` | The evaluation says so openly, agents can correct it, and 007 measures it. The evaluation also allows a comparison with a hosted model |
| Many incidents created at once wait in line | Accepted in v1: the row stays `PENDING` and nothing is lost |
| A hosted provider receives the text of the incidents | Only if someone sets the provider and the key. The README says so |

### Cost with a key

Estimated from the size of the prompt, not measured: about 1,500 tokens to read and up to 200 to write for each incident, which is about 0.25 USD for every 1,000 incidents with Claude or OpenAI, 0.35 with Mistral, and 0.35 with DeepSeek, which charges double at its peak hours. Prices of [Claude](https://platform.claude.com/docs/en/about-claude/pricing), [OpenAI](https://developers.openai.com/api/docs/models/gpt-6-luna), [Mistral](https://docs.mistral.ai/inference/pricing.md) and [DeepSeek](https://api-docs.deepseek.com/quick_start/pricing.md), read in December 2026.
