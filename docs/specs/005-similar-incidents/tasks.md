# 005: Tasks

Status: Approved
Plan: [plan.md](plan.md)

Each task leaves the build green and includes its tests. Each one is at least one commit, in this order, on `feat/005-similar-incidents`.

## Before the code

- [x] T1: Add the approved changes to `spec.md`, and the preparation flow to `docs/architecture.md`.

## Preparing the text

- [ ] T2: Embeddings with a time limit, `ModelFailureException` for both models, and the attempts shared with the classification. The import keeps its messages and its exit code. (AC-003-04)
- [ ] T3: `EmbeddingService`: deletes the vector when the text changes, and only saves one if the text is still the same. The import also prepares the incidents of the application. (AC-005-07, AC-005-08)
- [ ] T4: `EmbeddingWorker`: starts after the commit, tries again, downloads the model and takes up the missing ones at startup. (AC-005-06, AC-000-08)

## Search

- [ ] T5: Query of the five nearest: resolved, active model and never the incident itself. (AC-005-01, AC-005-02, AC-005-03, AC-005-08)
- [ ] T6: `SimilarIncidentService`: threshold, state, details of each case and retry. (AC-005-01, AC-005-04, AC-005-05, AC-005-06)
- [ ] T7: The two endpoints, with roles, the OpenAPI document and the generated client. (AC-000-03, AC-000-04, AC-000-06)

## Interface

- [ ] T8: Section on the incident page: cases with their similarity, links and shortened solution, and the two empty messages. (AC-005-01, AC-005-05, AC-000-07, AC-000-10)
- [ ] T9: Preparing and not prepared: asks again while it waits, and the retry. The end-to-end journey without Ollama. (AC-005-06, AC-000-08, AC-000-10)

## Evaluation

- [ ] T10: `evaluate-search` command with the two files, recall@5, the table of thresholds and the chosen one. (AC-005-09)

## Closing

- [ ] T11: Real run with the local model: import, evaluation, and one incident from its creation to its similar cases. Results in the pull request.
- [ ] T12: README: what it does, command, variable, first download, use without Ollama, results, limits, and the status of this spec.
