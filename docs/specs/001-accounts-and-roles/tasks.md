# 001: Tasks

Status: Approved
Plan: [plan.md](plan.md)

Each task leaves the build green and includes its tests. Each one is at least one commit, in this order, on `feat/001-accounts-and-roles`.

Before T1, `main` holds the approved documents and the GitHub repository is public.

## Skeleton

- [x] T1: Backend project with the Maven wrapper, Spotless, Checkstyle, JaCoCo, ArchUnit rules and a public health endpoint.
- [x] T2: Frontend project with strict TypeScript, Angular Material, linting, formatting, Vitest and an empty application shell.
- [x] T3: Docker images, `compose.yaml`, `.env.example` and the nginx proxy with its Content Security Policy. The application starts from a clean clone with no `.env`. (part of AC-000-01)
- [x] T4: CI workflow with the `backend`, `frontend` and `e2e` jobs. The last one starts Compose and checks that the page loads. (AC-001-11)

## Backend

- [x] T5: Common error format with stable codes, including the general `500` handler. (AC-000-04)
- [x] T6: `app_user` table, entity and repository, tested on real PostgreSQL.
- [x] T7: Sign-up with Argon2id, email in lower case, validation and `409` for a repeated email. (AC-001-01, AC-001-02, AC-001-10)
- [ ] T8: Security closed by default: signing key, token checks without tolerance, and the `401` and `403` answers. (AC-001-05, AC-000-02)
- [ ] T9: Login with a 60-minute token, and the same answer for a wrong password and an unknown email. (AC-001-03, AC-001-04)
- [ ] T10: Own account, `GET /users/me`, including `401` when the account no longer exists.
- [ ] T11: First ADMIN at startup, with the missing, partial, invalid and already used cases. (AC-001-06, AC-001-07)
- [ ] T12: Paginated list of accounts for ADMIN. (AC-000-03, AC-000-05)
- [ ] T13: Role change, with the lock that always keeps one ADMIN. (AC-001-08, AC-001-09)
- [ ] T14: OpenAPI document exported to `frontend/openapi.json`, with the test that detects differences. (AC-000-06)

## Frontend

- [ ] T15: Generated API client, session store, interceptor and guards. (AC-001-05)
- [ ] T16: Sign-up and login pages, with the return to the requested page. (AC-001-01, AC-001-03)
- [ ] T17: Account page and logout, with loading and failed states. (AC-000-10)
- [ ] T18: Administration page: accounts, pages and role selector, with loading, empty and failed states. (AC-001-08, AC-001-09, AC-000-10)

## Closing

- [ ] T19: The two Playwright journeys, one of them with the keyboard only. (AC-000-01, AC-001-08, AC-000-10)
- [ ] T20: README: how to start, variables, first ADMIN, known limits and required checks.
- [ ] T21: The owner makes `backend`, `frontend` and `e2e` required in GitHub; a pull request with a failing test is then checked once. (AC-001-11)
