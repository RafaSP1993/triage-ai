# 002: Plan

Status: Approved
Spec: [spec.md](spec.md)

## Decisions for the owner

The owner approved these recommendations on 26 December 2026.

| # | Question | Recommendation | Why | Alternative |
| --- | --- | --- | --- | --- |
| 1 | Can a filter take several values? | Yes. Within one filter any value matches; different filters must all match | The work waiting is `OPEN` plus `IN_PROGRESS`, and the dashboard (007) links to unresolved incidents | One value per filter: simpler to use, but agents need two searches to find what is waiting |
| 2 | How does the text filter match? | Every word must appear in the title or the description, in any letter case, also inside a longer word | `NullPointer` finds `NullPointerException` | PostgreSQL full-text search: understands plurals and verb forms, but in our check `NullPointer` did not find `NullPointerException`, nor `clients` find `org.apache.kafka.clients` |
| 3 | Can an agent correct a resolution without reopening the incident? | Yes, and the resolution date stays | Reopening to fix a typo would change the date and distort the median time in 007 | Only by reopening and resolving again: one endpoint less |
| 4 | Do AGENT and ADMIN see who reported an incident? | Yes, the email, only on the incident page | There are no comments or notifications, so it is their only way to ask for details | Do not show it: less personal data on screen |

### Changes to the spec

`spec.md` already includes them:

- Decisions 1 to 4, each as a line under Behaviour. Decision 3 also adds the criterion AC-002-13, and decision 4 adds AC-002-14.
- Limits the spec did not give: the resolution has at most 32,767 characters, like the description, and the text filter at most 200. Beyond them, `400` with the field.
- Reopening keeps the resolution text. It is shown as the previous resolution and fills the form when the incident is resolved again.

## Approach

Everything arrives in one pull request from `feat/002-incidents`, split into small commits: backend first, then interface.

### What waits for later specs

Type, component and priority exist as columns and filters, but nothing fills them yet: 003 imports them and 004 proposes them. Until then the interface shows "Not classified". The event that starts the classification arrives with 004, and the Jira key and link with 003.

### Backend

- A new package, `incident`, with controller, service and repository. It uses `user` only through `UserService`, to read the reporter's email.
- The controller builds a small `Caller` record from the token, with the account id and role. The service decides what that caller may see and change.
- A USER's list always carries the condition "reporter is me", so the page and the total come from the same query.
- For a USER, an incident of someone else, an imported one and one that does not exist give the same `404`.
- Filters are built with Spring Data specifications, because the number of words varies. `%`, `_` and `\` in the text are escaped and match literally.
- The newest is the last created. The id breaks ties, so no incident repeats or disappears between pages.
- List items leave out the description and the resolution.

### Order of the checks

When several rules fail at once, the first one in this list answers:

1. Request format, `400`.
2. Role, `403`, only for the status and the resolution.
3. Visible to the caller, `404`.
4. Imported, `409 IMPORTED_READ_ONLY`.
5. For a USER, still `OPEN`, `409 INCIDENT_NOT_OPEN`.
6. Same version, `409 CONCURRENT_CHANGE`.
7. Allowed by the status table, `409 INVALID_STATUS_CHANGE`; or for a correction, a resolution exists, `409 NO_RESOLUTION`.

### Two people at once

Each incident carries a `version`, and every change sends back the one it was based on. The service compares it with the stored one, and `@Version` covers two requests at the same instant. The service flushes before it builds the answer; otherwise it would return the old version and the next save would fail.

On a conflict, the interface keeps what the person wrote and offers to open the current version.

### Untrusted text

- Incident text is always rendered as text, keeping its line breaks.
- PostgreSQL cannot store the character `U+0000`. It is rejected with `400` in every text field and in the text filter; otherwise it would end as a `500`.
- Request records hide the text in `toString()`, so it cannot reach the logs.

### Frontend

| Route | Who | Content |
| --- | --- | --- |
| `/incidents` | Signed in | Filters, list and pages. It becomes the first page after login |
| `/incidents/new` | Signed in | Title and description |
| `/incidents/:id` | Signed in | The incident; for AGENT and ADMIN, also the status and the resolution |
| `/incidents/:id/edit` | Who may edit it | The same form as `new` |

- Filters, page and size live only in the address, so reloading, sharing and the back button work without extra state. Changing a filter returns to the first page.
- An unknown value in the address shows the error and the button that clears the filters. It is never ignored silently.
- Selects apply at once; the text applies with Enter or its button.
- Buttons appear by role, status and source. The API checks everything again.
- `focusFirstError` moves from `features/auth` to `shared`, because features cannot import each other.

## API changes

All paths start with `/api/v1`, and all need a token, so `401` applies to every one.

| Method and path | Access | Request | Success | Errors |
| --- | --- | --- | --- | --- |
| `POST /incidents` | Signed in | `title`, `description` | `201`, incident | `400` |
| `GET /incidents` | Signed in | `status`, `type`, `component`, `priority`, `source`, `text`, `page`, `size` | `200`, page, newest first | `400` |
| `GET /incidents/{id}` | Signed in | None | `200`, incident | `400`, `404` |
| `PUT /incidents/{id}` | Signed in | `title`, `description`, `version` | `200`, incident | `400`, `404`, `409` |
| `PUT /incidents/{id}/status` | AGENT, ADMIN | `status`, `resolution`, `version` | `200`, incident | `400`, `403`, `404`, `409` |
| `PUT /incidents/{id}/resolution` | AGENT, ADMIN | `resolution`, `version` | `200`, incident | `400`, `403`, `404`, `409` |

- A list item is `id`, `title`, `status`, `type`, `component`, `priority`, `source` and `createdAt`.
- An incident adds `description`, `resolution`, `reporterEmail`, `updatedAt`, `resolvedAt` and `version`.
- `resolution` is required when the new status is `RESOLVED`, and rejected with `400` otherwise.
- `type`, `component`, `priority`, `resolution`, `reporterEmail` and `resolvedAt` can be `null`. `reporterEmail` is `null` for a USER and for imported incidents.

New codes: `INCIDENT_NOT_FOUND`, `INCIDENT_NOT_OPEN`, `INVALID_STATUS_CHANGE`, `IMPORTED_READ_ONLY` and `NO_RESOLUTION`.

These are the first responses with empty values. In a check with the project's versions, springdoc ignored `@Nullable`, so the generated client would have treated them as always present. `OpenApiConfig` will describe them as `anyOf` with `null`, which the client generator turns into `IncidentType | null`.

## Data changes

`V2__create_incident.sql` creates one table.

| Column | Type | Rule |
| --- | --- | --- |
| `id` | `uuid` | Primary key |
| `source` | `varchar(20)` | Not null, `APPLICATION` or `KAFKA_JIRA` |
| `reporter_id` | `uuid` | References `app_user`. Present only when the source is `APPLICATION` |
| `title` | `varchar(255)` | Not null |
| `description` | `text` | Not null, at most 32,767 characters |
| `status` | `varchar(20)` | Not null, `OPEN`, `IN_PROGRESS` or `RESOLVED` |
| `type`, `component`, `priority` | `varchar(30)` | Null, or a value of the catalogue |
| `resolution` | `text` | Not null when `RESOLVED`, at most 32,767 characters |
| `resolved_at` | `timestamptz` | Present only when `RESOLVED` |
| `created_at`, `updated_at` | `timestamptz` | Not null |
| `version` | `bigint` | Not null, optimistic locking |

There is one index, on `reporter_id` and `created_at`, for a USER's own list. The text filter has none: on PostgreSQL 16, with 5,000 synthetic incidents of about 4,000 characters, a two-word search took about 130 ms and its count about the same. The import brings about 2,300. If it becomes slow, a trigram index speeds up the same query without changing its results.

## Test plan

| Criterion | Test level | What it checks |
| --- | --- | --- |
| AC-002-01 | Integration, end to end | Created as `OPEN`, with the signed-in person as reporter |
| AC-002-02 | Integration | With incidents of two people, a USER gets only their own, and the total matches |
| AC-002-03 | Integration | Another person's incident and an unknown id give an identical `404`, when reading and when editing |
| AC-002-04 | Data slice | Each filter alone, all combined, several values, several words, and words split between title and description |
| AC-002-05 | Frontend unit, end to end | The address sets the filters; a reload keeps them |
| AC-002-06 | Integration | The change is saved and the version grows |
| AC-002-07 | Unit, integration | `409` in `IN_PROGRESS` and `RESOLVED`; the stored text is the same |
| AC-002-08 | Unit, end to end | From `OPEN` and from `IN_PROGRESS`, with a fixed `Clock` |
| AC-002-09 | Web slice | Resolution missing, empty and only spaces |
| AC-002-10 | Unit, integration | Back to `IN_PROGRESS`, no date, and the text is kept |
| AC-002-11 | Integration, frontend unit | An old version gets `409` and the first change stays; the form keeps what was typed |
| AC-002-12 | Integration | The three changes, as AGENT and as ADMIN, on an imported row inserted by the test |
| AC-002-13 | Unit, integration | The text changes; status and date do not |
| AC-002-14 | Integration | AGENT and ADMIN get the email; the reporter gets `null`; the list never has it |
| AC-000-02, AC-000-03 | Web slice | Each endpoint with no token, wrong role and right role |
| AC-000-04 | Web slice | Every new code uses the shared format |
| AC-000-05 | Web slice | Default size 20; 101 is rejected |
| AC-000-06 | Integration | The OpenAPI document matches `frontend/openapi.json`, including the empty values |
| AC-000-07 | Frontend unit, end to end | A title and a description with HTML appear as text and nothing runs |
| AC-000-10 | Frontend unit | Loading, empty and failed states; no results offers to clear the filters |

Tests also cover the nine combinations of current and new status, titles of 255 and 256 characters, descriptions of 32,767 and 32,768, `%` and `_` in the text filter, `U+0000`, unknown filter values, and incidents created at the same instant.

There is one new Playwright journey: a USER reports an incident with HTML in it, an AGENT finds it with filters, reloads and resolves it, and the USER reads the resolution. It runs in the CI step that already has an ADMIN, because it needs an AGENT. The login helper of the current journeys changes, because the first page is now the list.

AC-000-08 and AC-000-09 wait for the first model, in 003 and 004.

## New dependencies

None.

## Risks

| Risk | Response |
| --- | --- |
| Three filters find nothing until 003 or 004 | Tested with rows inserted by the tests. The README says so until then |
| A role change applies from the next login, so a former AGENT can still see every incident for up to 60 minutes | Accepted in 001 and stated in the README |
| The interface repeats the rules that decide which buttons to show | It is only a convenience; the API decides, and its tests cover every combination |
| An agent can edit the reporter's text and there is no history | Accepted: the spec excludes change history. `updatedAt` shows that something changed |
| A page of 100 incidents reads their full text from the database, although the list does not show it | At most a few megabytes in the worst case. If it is slow, read only the listed columns |
