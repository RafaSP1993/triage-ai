# 001: Plan

Status: Approved
Spec: [spec.md](spec.md)

## Decisions for the owner

The owner approved these recommendations on 26 December 2026.

| # | Question | Recommendation | Why | Alternative |
| --- | --- | --- | --- | --- |
| 1 | How are passwords hashed? | Argon2id, which adds the Bouncy Castle library | It is the first choice of [OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html) and accepts any password the spec allows | bcrypt needs no library, but fails above 72 bytes. A valid 64-character password with many accents or emoji can exceed that, so the spec would have to change |
| 2 | Where does the browser keep the session? | `sessionStorage` | It survives a reload and ends when the tab closes | `localStorage` shares the session between tabs, but the token outlives the tab. A cookie that scripts cannot read is safer against injected scripts, but needs CSRF protection |
| 3 | Is the GitHub repository public from the first day? | Yes | GitHub Free only enforces required checks (AC-001-11) in [public repositories](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets) | Private, with a paid plan, or with the rule unenforced until it is published |

With `sessionStorage`, a link opened in a new tab can ask for login again. After login, the application returns to the requested page.

### Cases the spec leaves open

These apply only when no ADMIN exists. If one exists, the admin variables are ignored.

| Situation | Result |
| --- | --- |
| Only one admin variable is set, or a value is invalid | The application stops and names the variable, never its value |
| `ADMIN_EMAIL` already belongs to a USER or AGENT | The application stops with a clear message. It never promotes that account, because anyone could have registered the address first |

Both rows are also in `spec.md`.

## Approach

The first commit on `main` holds only the approved documents. Everything below arrives in one pull request from `feat/001-accounts-and-roles`, split into small commits.

### Skeleton

- `backend/`: one Maven module with the packages `user` and `shared`. Other packages appear with their own spec.
- `frontend/`: Angular with `core/`, `shared/` and `features/`. nginx serves it and forwards `/api` to the backend, so both share one origin and CORS is not needed.
- `compose.yaml`: `db`, `backend` and `frontend`. Ollama joins in the first spec that needs it. Spring AI and the vector extension also wait.
- The application opens at `http://localhost:4200` and the API documentation at `http://localhost:8080/swagger-ui.html`. Ports listen only on the local computer; the database has none.
- CI: one GitHub Actions workflow with three jobs: `backend`, `frontend` and `e2e`. The last one starts Docker Compose from a clean checkout and runs Playwright.

### Configuration

| Variable | If missing |
| --- | --- |
| `JWT_SECRET`, at least 32 bytes, Base64 | A random key is created at startup and a warning is logged. Sessions end when the backend restarts |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | No ADMIN is created and a warning is logged |
| `DB_PASSWORD` | Compose uses a documented local default; the database is reachable only inside the Compose network |

A clean clone therefore starts with no `.env` file, as AC-000-01 requires, and no signing key is ever committed.

### Authentication

- Login uses Spring Security's `DaoAuthenticationProvider`. For an unknown email it still checks a dummy hash, so both failures give the same answer in similar time.
- Argon2id runs with 19 MiB of memory, 2 iterations and 1 thread, the minimum OWASP recommends.
- The token is a JWT signed with HS256. It holds the account id, role, issuer, issue time and expiry, but no email.
- Expiry has no tolerance. Spring's default adds 60 seconds, which would make the session last 61 minutes.
- The API is closed by default. Only sign-up, login, health and the API documentation are public.
- Role checks use `@PreAuthorize` with the role in the token, so a role change applies from the next login.
- A valid token for an account that no longer exists, for example after deleting the database, gets `401`.

### Accounts

- Emails are stored in lower case. A unique constraint also covers two sign-ups at the same moment: the second gets `409`.
- Changing a role first locks the ADMIN rows, then checks that one would remain. Without the lock, two ADMINs lowering each other at once could leave none.
- The first ADMIN is created by a startup runner in the `user` package.

### Errors

One `@RestControllerAdvice` and the two security handlers, for `401` and `403`, share the same Problem Details format. The advice handles denied access explicitly, so its general `500` handler cannot swallow a `403`.

### Frontend

| Route | Who | Content |
| --- | --- | --- |
| `/login`, `/signup` | Visitor | Forms with the same limits as the backend |
| `/account` | Signed in | Email, role and logout |
| `/admin/users` | ADMIN | Paginated accounts and a role selector |

- An `AuthStore` with signals holds the session, restores it on reload and discards it once expired.
- An interceptor adds the token to every API call except sign-up and login. A `401` on any other call clears the session and opens the login page.
- The API client is generated from `frontend/openapi.json`. A backend test compares that file with the real API and fails if they differ.

## API changes

All paths start with `/api/v1`.

| Method and path | Access | Request | Success | Errors |
| --- | --- | --- | --- | --- |
| `POST /users` | Public | `email`, `password` | `201`, account | `400`, `409 EMAIL_ALREADY_USED` |
| `POST /auth/login` | Public | `email`, `password` | `200`, `accessToken`, `expiresAt`, account | `400`, `401 INVALID_CREDENTIALS` |
| `GET /users/me` | Signed in | None | `200`, account | `401` |
| `GET /users?page=0&size=20` | ADMIN | None | `200`, page ordered by email | `400`, `401`, `403` |
| `PUT /users/{id}/role` | ADMIN | `role` | `200`, account | `400`, `401`, `403`, `404 USER_NOT_FOUND`, `409 LAST_ADMIN` |

An account is `id`, `email`, `role` and `createdAt`. A page is `items`, `page`, `size` and `totalItems`; a size above 100 gets `400`.

Shared codes: `VALIDATION_ERROR`, `UNAUTHENTICATED`, `ACCESS_DENIED`, `NOT_FOUND`, `CONCURRENT_CHANGE` and `INTERNAL_ERROR`. Logout has no endpoint: the browser forgets the token.

## Data changes

`V1__create_app_user.sql` creates one table. It is not called `user` because PostgreSQL reserves that word.

| Column | Type | Rule |
| --- | --- | --- |
| `id` | `uuid` | Primary key |
| `email` | `varchar(254)` | Not null, unique, lower case |
| `password_hash` | `varchar(255)` | Not null |
| `role` | `varchar(20)` | Not null, `USER`, `AGENT` or `ADMIN` |
| `created_at`, `updated_at` | `timestamptz` | Not null |
| `version` | `bigint` | Not null, optimistic locking |

The unique constraint already gives the index for login and for the ordered list, so there are no others.

## Test plan

| Criterion | Test level | What it checks |
| --- | --- | --- |
| AC-001-01 | Integration, end to end | Sign up, then log in; the account is a USER |
| AC-001-02 | Web slice, integration | A `role` in the sign-up request has no effect |
| AC-001-03 | Unit, integration | Expiry is exactly 60 minutes after issue, with a fixed `Clock` |
| AC-001-04 | Integration | Wrong password and unknown email return an identical body |
| AC-001-05 | Integration, frontend unit | Expired, altered and unsigned tokens get `401`; the interface goes to login |
| AC-001-06 | Integration | An empty database and both variables give one ADMIN who can log in |
| AC-001-07 | Integration | A second start with different variables changes nothing |
| AC-001-08 | Integration, end to end | The old token keeps USER; the next login gives AGENT |
| AC-001-09 | Unit, integration | `409` for the only ADMIN; two simultaneous changes leave one ADMIN |
| AC-001-10 | Integration | The password is absent from responses, captured logs and the table; the hash is Argon2id |
| AC-001-11 | Manual, once | A pull request with a failing test cannot be merged |
| AC-000-01 | End to end in CI | Clean checkout, no `.env`, Compose starts, sign-up and login work |
| AC-000-02, AC-000-03 | Web slice | Each endpoint with no token, wrong role and right role |
| AC-000-04 | Web slice | `400`, `401`, `403`, `404`, `409` and `500` share the format and leak nothing |
| AC-000-05 | Web slice | Default size 20; 101 is rejected |
| AC-000-06 | Integration | The OpenAPI document matches `frontend/openapi.json` |
| AC-000-10 | Frontend unit, end to end | Loading, empty and failed states; the main journey with the keyboard only |

Tests also cover the spec's edge cases: letter case in emails, passwords of 11, 12, 64 and 65 characters, a 64-character password above 72 bytes, a missing or partial admin configuration, and unknown roles and accounts. ArchUnit checks the package rules.

The other shared criteria do not apply yet: there is no incident text (AC-000-07) and no model (AC-000-08, AC-000-09).

There are two Playwright journeys: sign up, log in, reload and log out; and an ADMIN turning a USER into an AGENT.

## New dependencies

Rows added to `docs/tech-stack.md`. Versions checked on 25 December 2026.

| Dependency | Version | Purpose |
| --- | --- | --- |
| `org.bouncycastle:bcprov-jdk18on` | 1.87 | Required by Spring Security's Argon2 encoder. Spring Boot does not manage its version |
| Image `nginxinc/nginx-unprivileged` | `1.30-alpine` | Serves the frontend without root |
| Images `eclipse-temurin` and `node` | `25-jdk` and `25-jre`; `26.15.1-alpine` | Build and run the containers |

## Risks

| Risk | Response |
| --- | --- |
| A lowered ADMIN keeps access for up to 60 minutes and could restore their own role | Accepted in the spec, because roles apply from the next login. The README states it |
| A malicious script in the page could read the token | Text is never rendered as HTML, nginx sends a Content Security Policy, and the token lasts 60 minutes |
| Sign-up reveals that an email is registered, and login attempts are unlimited | Accepted: the spec asks for the `409` and excludes rate limiting. The application runs locally |
| This pull request is the largest, because it includes the skeleton | Small commits in order: skeleton, CI, accounts, login, administration, interface |
| The merge rule lives in GitHub settings, not in code | The README lists the required checks: `backend`, `frontend` and `e2e` |
