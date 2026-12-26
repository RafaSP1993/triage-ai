# 002: Tasks

Status: Approved
Plan: [plan.md](plan.md)

Each task leaves the build green and includes its tests. Each one is at least one commit, in this order, on `feat/002-incidents`.

## Backend

- [ ] T1: `incident` table with its constraints, catalogue enums, entity and repository, tested on real PostgreSQL.
- [ ] T2: Create an incident, with the text limits, the rejection of `U+0000` and the text kept out of the logs. The API document and the generated client describe the empty values. (AC-002-01)
- [ ] T3: Read one incident: own for USER, all for AGENT and ADMIN, with the reporter's email only for them. (AC-002-03, AC-002-14)
- [ ] T4: Paginated list, newest first, with only their own for a USER. (AC-002-02, AC-000-05)
- [ ] T5: Filters by status, type, component, priority, source and text, with several values. (AC-002-04)
- [ ] T6: Edit title and description, with the version check and the read-only rule for imported incidents. (AC-002-06, AC-002-07, AC-002-11, part of AC-002-12)
- [ ] T7: Change status: start, resolve and reopen. (AC-002-08, AC-002-09, AC-002-10, part of AC-002-12)
- [ ] T8: Correct a resolution. (AC-002-13, the rest of AC-002-12)

Every task with an endpoint also tests access and error format, and updates `frontend/openapi.json`. (AC-000-02, AC-000-03, AC-000-04, AC-000-06)

## Frontend

- [ ] T9: Incident list with pages, as the first page after login, with loading, empty and failed states. The login helper of the end-to-end tests changes with it. (AC-002-02, AC-000-10)
- [ ] T10: Filters kept in the address, with the button that clears them. (AC-002-04, AC-002-05)
- [ ] T11: Page to report an incident. `focusFirstError` moves to `shared`. (AC-002-01)
- [ ] T12: Incident page, with the text shown as plain text. (AC-002-03, AC-002-14, AC-000-07)
- [ ] T13: Edit page, which keeps what was typed when someone else saved first. (AC-002-06, AC-002-07, AC-002-11)
- [ ] T14: Status and resolution for AGENT and ADMIN: start, resolve, reopen and correct. (AC-002-08, AC-002-09, AC-002-10, AC-002-12, AC-002-13)

## Closing

- [ ] T15: Playwright journey from the report to the resolution, added to the CI step that has an ADMIN. (AC-002-01, AC-002-05, AC-002-08, AC-000-07)
- [ ] T16: README: what incidents do, the filters that wait for later specs, and the status of this spec.
