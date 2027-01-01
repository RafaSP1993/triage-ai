# 006: Tasks

Status: Approved
Plan: [plan.md](plan.md)

Each task leaves the build green and includes its tests. Each one is at least one commit, in this order, on `feat/006-suggested-solution`.

## Before the code

- [ ] T1: Add the changes of the plan to `spec.md`, and the flow and the two decisions to `docs/architecture.md`.

## Asking the model

- [ ] T2: `ChatCalls` in `triage.ai`, with what both adapters share: options with a schema, the case of DeepSeek, errors and removal of marks. The classification keeps its behaviour and its tests. One context size and the longer time limit for Ollama. (AC-004-03, AC-004-04)
- [ ] T3: `SuggestionPort`, `ChatSuggestionAdapter` and `prompts/suggestion-v1.txt`: the message with its cases, the schema for the number of cases sent, and the check of the answer, with the five providers. (AC-006-04, AC-006-05, AC-006-07)

## Request and storage

- [ ] T4: Migration `V6` and `SuggestionRepository`: start a request only if none is running, replace a suggestion, store an outcome without losing the earlier one, and read it with the titles of its cases. (AC-006-06, AC-006-08)
- [ ] T5: `SuggestionService`: checks, minimum of cases with `SUGGESTION_MIN_CASES`, and whether the text has changed. (AC-006-03, AC-006-09, AC-006-10)
- [ ] T6: `SuggestionWorker`: starts after the commit, tries once more, stores the outcome, and ends at startup what was left halfway. (AC-006-01, AC-006-02, AC-006-06, AC-000-08)
- [ ] T7: The two endpoints, with roles, the three codes of `409`, the OpenAPI document and the generated client. (AC-000-03, AC-000-04, AC-000-06)

## Interface

- [ ] T8: Section on the incident page: button, statements with links to their cases, provider, model, date and the warning that it is out of date. (AC-006-01, AC-006-02, AC-006-08, AC-006-09, AC-000-07)
- [ ] T9: Generating, each outcome next to the earlier suggestion, errors, and no button for a resolved incident. The end-to-end journey without Ollama. (AC-006-03, AC-006-05, AC-006-06, AC-000-10)

## Closing

- [ ] T10: Real run: one incident from its creation to its suggestion with the local model, and another with Mistral. Results in the pull request.
- [ ] T11: README, `.env.example` and `compose.yaml`: what it does, the variable, what is sent to a hosted provider, the measurement, its limits, and the status of this spec.
