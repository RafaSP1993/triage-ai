# 001: Accounts and roles

Status: Approved

## Goal

People who report incidents and agents who solve them need separate access. Anyone can open an account; only an ADMIN decides who becomes an agent. This spec also delivers the skeleton: backend, frontend, database, Docker Compose and CI.

## Behaviour

- A visitor signs up with an email and a password. The account is always a USER.
- They log in and stay signed in for 60 minutes. Then they log in again; there is no silent renewal.
- Logging out forgets the session in the browser.
- The first ADMIN is created at startup from environment variables.
- An ADMIN sees the list of accounts and changes any role. The new role applies from that account's next login, so at most 60 minutes later.

## Permissions

| Action | Visitor | USER | AGENT | ADMIN |
| --- | --- | --- | --- | --- |
| Sign up, log in | Yes | Yes | Yes | Yes |
| See own account | No | Yes | Yes | Yes |
| List accounts, change a role | No | No | No | Yes |

## Acceptance criteria

- AC-001-01: Given an unused email and a valid password, when a visitor signs up, then a USER account exists and they can log in.
- AC-001-02: Given a sign-up request that includes a role, when it is processed, then the account is still a USER.
- AC-001-03: Given correct credentials, when a user logs in, then they receive a token valid for 60 minutes.
- AC-001-04: Given a wrong password or an unknown email, when someone logs in, then both cases return the same `401` message.
- AC-001-05: Given an expired or altered token, when it is used, then the answer is `401` and the interface returns to the login page.
- AC-001-06: Given no ADMIN exists and the admin variables are set, when the application starts, then it creates one ADMIN.
- AC-001-07: Given an ADMIN exists, when the application restarts, then no account is created or changed.
- AC-001-08: Given an ADMIN, when they change a USER to AGENT, then that person has agent access after their next login.
- AC-001-09: Given only one ADMIN, when they try to lower their own role, then the answer is `409` and the role stays.
- AC-001-10: Given any account, when it is stored, logged or returned, then the password never appears, and only its hash is stored.
- AC-001-11: Given a pull request, when CI runs, then backend and frontend checks must pass before it can merge.

## Errors and edge cases

| Situation | Expected result |
| --- | --- |
| Email already registered, in any letter case | `409`, `EMAIL_ALREADY_USED` |
| Invalid email, or password outside 12 to 64 characters | `400` with the field and the reason |
| No ADMIN and no admin variables | The application starts and logs a warning |
| No ADMIN, and only one admin variable is set or a value is invalid | The application stops and names the variable, never its value |
| No ADMIN, and the admin email belongs to a USER or AGENT | The application stops with a clear message; that account is not promoted |
| Unknown role or account | `400` or `404` |

## Out of scope

Email verification, password recovery, social login, token renewal, login rate limiting and deleting accounts.

## Open questions

None.
