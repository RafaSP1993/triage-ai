# 004: Tasks

Status: Approved
Plan: [plan.md](plan.md)

Each task leaves the build green and includes its tests. Each one is at least one commit, in this order, on `feat/004-classification`.

## Before the code

- [x] T1: Add the approved changes to `spec.md`, and the chat models and the start of Ollama to `docs/tech-stack.md` and `docs/architecture.md`.

## Storage and rules

- [x] T2: `incident_classification` table with its entity and repository, and the `PENDING` rows of existing incidents.
- [x] T3: `IncidentService` publishes `IncidentTextChanged` only for a new or really changed text, and can set or clear the three values without touching the version or the date. A person and the worker can save at the same instant.
- [x] T4: `ClassificationService`: pending on creation and edit, `request` number, late answers discarded, correction and retry. (AC-004-05, AC-004-06, AC-004-07, AC-004-08)

## Model

- [x] T5: The three Spring AI modules, provider and model by variable, and the check at startup. The import still needs no key. (AC-000-09)
- [x] T6: `ClassificationPort` and its adapter: prompt file, marks around the incident, shortened text, schema and check against the catalogue. (AC-004-03, AC-004-10)
- [x] T7: Time limits, attempts and kinds of failure, with the retries of Spring AI turned off. (AC-004-04)
- [x] T8: Worker: starts after the commit, downloads the local model if it is missing, and takes up the pending ones at startup. (AC-004-01, AC-004-02, AC-004-09, AC-000-08)

## API and interface

- [x] T9: The three endpoints, with roles, error codes, the OpenAPI document and the generated client. (AC-000-03, AC-000-04, AC-000-06)
- [x] T10: Classification section on the incident page: pending, completed, failed and corrected, asking again while pending. (AC-004-01, AC-004-02, AC-000-10)
- [x] T11: Original proposal, retry and correction for AGENT and ADMIN, keeping what they chose after a conflict. (AC-004-05, AC-004-06)

## Start and evaluation

- [x] T12: Ollama in `docker compose up` without the backend waiting for it, and CI without Ollama. The end-to-end journey corrects a failed classification by hand. (AC-000-01, AC-000-08, AC-004-06)
- [x] T13: `evaluate` command: fixed sample, accuracy per field and baseline. (AC-004-11)

## More providers

- [x] T16: DeepSeek and Mistral with the key of the owner: variables, check at startup, time limit, schema and kinds of failure. (AC-000-09, AC-004-03, AC-004-04)
- [ ] T17: Evaluation of `mistral-small-2603` with the same 200 incidents, run with the key of the owner, who chose it over Claude Haiku 5.5. Result in the README. (AC-004-11)

## Closing

- [x] T14: Real run with the local model: the evaluation, and one incident from its creation to its correction. Results in the pull request.
- [x] T15: README: what it does, variables, first download, use with a key and what is sent, evaluation and its result, limits, and the status of this spec.
