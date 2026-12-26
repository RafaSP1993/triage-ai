# 003: Tasks

Status: Approved
Plan: [plan.md](plan.md)

Each task leaves the build green and includes its tests. Each one is at least one commit, in this order, on `feat/003-kafka-import`.

## Before the code

- [x] T1: Add the approved changes to `spec.md`, and the approved dependencies and model to `docs/tech-stack.md` and `docs/architecture.md`.

## Import

- [ ] T2: `jira_key` column, and `ImportedIncidentService`, which creates, updates or leaves an imported incident as it is. (AC-003-02, AC-003-03, AC-003-09)
- [ ] T3: Cleaning of personal data in descriptions and commit messages. (AC-003-05, AC-003-06)
- [ ] T4: Mapping of type, component, priority and dates, and the shortened description. (AC-003-07)
- [ ] T5: Git reader with JGit: messages by Jira key, reverts ignored, longest message chosen, temporary folder always deleted.
- [ ] T6: Jira client: pages, only the fields needed, attempts and waits.
- [ ] T7: `KafkaImportService`: joins the parts, applies the limit, skips with a reason and counts. (AC-003-01, AC-003-08)

## Similarity preparation

- [ ] T8: `incident_embedding` table, `EmbeddingPort` and its Ollama adapter with Spring AI, with chat turned off. The application still starts without Ollama. (AC-000-08)
- [ ] T9: `EmbeddingService`: prepares only what is missing or changed, in groups, and resumes. (AC-003-04)

## Command and interface

- [ ] T10: Import command with its summary and exit code, and the `import` and `ollama` services in Compose. (AC-003-01, AC-003-04, AC-000-01)
- [ ] T11: `jiraKey` and `jiraUrl` in the API and the generated client, and the link on the incident page. (AC-003-01, AC-000-06, AC-000-07)

## Closing

- [ ] T12: README: source with both links, the command, what it downloads, how long it takes, how to stop Ollama, the limit about names, and the status of this spec. (AC-003-10)
- [ ] T13: Two runs against the real Jira and Git, with their summaries and times in the pull request. (AC-003-01, AC-003-02)
