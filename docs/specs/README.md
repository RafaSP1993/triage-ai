# TriageAI v1 specification

Version 1 is seven small specs, one per branch and pull request. The owner approved all of them on 25 December 2026.

## Decisions

The owner took three decisions with the specs. They rest on the [Kafka Jira](https://issues.apache.org/jira/projects/KAFKA) and the [Kafka Git history](https://github.com/apache/kafka) as read on 25 December 2026.

1. **Components:** the nine areas under Catalogue, plus `OTHER`. Jira's own list has more than 30 names, some repeated, such as `docs` and `documentation`.
2. **Solution of a Kafka incident:** the message of the commit that fixed it, without author or reviewer lines. Jira has no field for the solution, and the comments we sampled were mostly coordination. The public Git history of Kafka is therefore a second data source.
3. **Imported incidents are read-only for every role.** A new import would overwrite any change, and they are the evidence that suggestions cite.

### What the data allows

| Fixed bugs, improvements, features and tasks | Incidents |
| --- | --- |
| With a component in Jira | 5,200 |
| Also with a commit that names them | 4,078 |
| Also with a description and a commit message of 100 characters or more | 2,357 |

Priority will be the hardest field to classify: 57% of those 2,357 are `MAJOR`, so always answering `MAJOR` is already right 57% of the time.

## Specs, in build order

Each spec lives in `docs/specs/NNN-name/spec.md`.

| Spec | Delivers | Needs |
| --- | --- | --- |
| [001 Accounts and roles](001-accounts-and-roles/spec.md) | Sign-up, login, three roles, and the project skeleton with CI | Nothing |
| [002 Incidents](002-incidents/spec.md) | Create, list, filter, edit and resolve incidents | 001 |
| [003 Kafka import](003-kafka-import/spec.md) | A few thousand real resolved incidents, without personal fields | 002 |
| [004 Classification](004-classification/spec.md) | Type, component and priority proposed automatically | 002, and 003 for its evaluation |
| [005 Similar incidents](005-similar-incidents/spec.md) | Resolved incidents close to the current one | 003 |
| [006 Suggested solution](006-suggested-solution/spec.md) | A solution that cites its cases, or says there is not enough evidence | 005 |
| [007 Dashboard](007-dashboard/spec.md) | Basic metrics for agents | 002, 004 |

Out of v1: microservices, messaging, multi-tenancy, model training, a public demo, file attachments, comments, notifications, assignment to a person and deleting incidents.

## Shared behaviour

### Incident status

| From | To | Who | Condition |
| --- | --- | --- | --- |
| `OPEN` | `IN_PROGRESS` | AGENT, ADMIN | None |
| `OPEN` or `IN_PROGRESS` | `RESOLVED` | AGENT, ADMIN | A resolution text is given |
| `RESOLVED` | `IN_PROGRESS` | AGENT, ADMIN | Reopens it; the resolution text stays editable |

Every other change is rejected.

### Catalogue

- Type: `BUG`, `IMPROVEMENT`, `NEW_FEATURE`, `TASK`.
- Priority: `BLOCKER`, `CRITICAL`, `MAJOR`, `MINOR`, `TRIVIAL`.
- Component: one of the areas in this table.

| Component | Jira components it covers |
| --- | --- |
| `STREAMS` | streams, streams-test-utils |
| `CLIENTS` | clients, consumer, producer, admin |
| `BROKER` | core, group-coordinator, log, log cleaner, network, replication, Tiered-Storage |
| `KRAFT` | kraft, controller |
| `CONNECT` | connect, mirrormaker |
| `SECURITY` | security |
| `TOOLS` | tools |
| `BUILD_AND_TESTS` | build, unit tests, system tests |
| `DOCUMENTATION` | documentation, docs, website |
| `OTHER` | Everything else |

When a Jira incident has several components, the first one listed decides.

### Rules for every spec

- AC-000-01: Given a clean clone and no API key, when `docker compose up` runs, then the application starts and a visitor can sign up and log in.
- AC-000-02: Given a request without a valid token, when it reaches anything except sign-up, login, health or the API documentation, then the answer is `401`.
- AC-000-03: Given a signed-in user without the required role, when they call a restricted action, then the answer is `403` and nothing changes.
- AC-000-04: Given any failed request, when the API answers, then the body is Problem Details with a stable `code`, and never a stack trace, SQL or provider message.
- AC-000-05: Given any list, when it is requested, then it is paginated: 20 items by default, 100 at most.
- AC-000-06: Given a published version, when the OpenAPI document is opened, then it describes every endpoint.
- AC-000-07: Given text from an incident or a model that contains HTML, when it is shown, then it appears as plain text and nothing runs.
- AC-000-08: Given the model is down or slow, when a user creates, reads or edits an incident, then the action still works.
- AC-000-09: Given a selected chat provider with no key, when the application starts, then it stops with a message that names the missing variable and no secret.
- AC-000-10: Given a view that loads data, when it is loading, empty or failed, then it says so, and it can be used with the keyboard alone.

The chat provider is the local Ollama, or Claude, OpenAI, DeepSeek or Mistral with the key of the owner. Provider, model and keys are set in environment variables and need a restart. There is no settings screen in v1.
