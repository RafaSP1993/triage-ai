# 002: Incidents

Status: Approved

## Goal

A USER reports a problem and follows it. An AGENT finds the incidents that need work, updates them and records how each one was solved. That record is what later incidents learn from.

## Behaviour

- Any signed-in person creates an incident with a title and a description. It starts as `OPEN`.
- A USER sees only their own incidents. AGENT and ADMIN see all.
- Lists show the newest first and can be filtered by status, type, component, priority, source and text. Within one filter any of the chosen values matches; different filters must all match.
- The text filter needs every word to appear in the title or the description, in any letter case, also inside a longer word. It is not the similarity search of spec 005.
- A USER edits the title and description of their own incident while it is `OPEN`.
- AGENT and ADMIN edit any incident created in the application, and move it through the [shared statuses](../README.md#incident-status).
- Resolving needs a resolution text that says how it was solved. The reporter can read it.
- AGENT and ADMIN can correct a resolution without reopening the incident. Its status and resolution date stay.
- Reopening keeps the resolution text. It is shown as the previous resolution and fills the form when the incident is resolved again.
- AGENT and ADMIN see the reporter's email on the incident page, not in the list.

## Permissions

| Action | USER | AGENT | ADMIN |
| --- | --- | --- | --- |
| Create | Yes | Yes | Yes |
| See and filter | Own | All | All |
| Edit title and description | Own, while `OPEN` | All | All |
| Change status, write or correct the resolution | No | Yes | Yes |
| See the reporter's email | No | Yes | Yes |

Imported incidents are read-only for every role.

## Acceptance criteria

- AC-002-01: Given a signed-in person, when they send a valid title and description, then the incident is created as `OPEN` with them as reporter.
- AC-002-02: Given incidents from several people, when a USER lists them, then only their own appear and the total counts only those.
- AC-002-03: Given another person's incident, when a USER opens it by its address, then the answer is `404`.
- AC-002-04: Given an AGENT, when they combine filters, then every result meets all of them.
- AC-002-05: Given filters in the list, when the page is reloaded or its address shared, then the same filters apply.
- AC-002-06: Given their own `OPEN` incident, when a USER edits it, then the change is saved.
- AC-002-07: Given their own incident in another status, when a USER edits it, then the answer is `409` and nothing changes.
- AC-002-08: Given an unresolved incident, when an AGENT resolves it with a resolution text, then it becomes `RESOLVED` and keeps the date.
- AC-002-09: Given an unresolved incident, when an AGENT resolves it without a resolution text, then the answer is `400`.
- AC-002-10: Given a `RESOLVED` incident, when an AGENT reopens it, then it becomes `IN_PROGRESS` and has no resolution date.
- AC-002-11: Given two people editing the same version, when the second one saves, then the answer is `409` and the first change is kept.
- AC-002-12: Given an imported incident, when an AGENT or ADMIN tries to edit it or change its status, then the answer is `409`, `IMPORTED_READ_ONLY`, and nothing changes.
- AC-002-13: Given an incident with a resolution, when an AGENT corrects its text, then the new text is saved and the status and the resolution date stay.
- AC-002-14: Given an incident, when an AGENT or ADMIN opens it, then they see the reporter's email; when a USER opens their own, then the answer does not include it.

## Errors and edge cases

| Situation | Expected result |
| --- | --- |
| Title empty or over 255 characters | `400` with the field |
| Description empty or over 32,767 characters | `400` with the field |
| Resolution over 32,767 characters | `400` with the field |
| Text filter over 200 characters | `400` with the field |
| Correcting a resolution that does not exist | `409`, `NO_RESOLUTION` |
| Status change not in the table | `409`, `INVALID_STATUS_CHANGE` |
| Unknown filter value | `400` with the field |
| No results | Empty list, and the interface offers to clear the filters |

## Out of scope

Assignment, comments, attachments, change history, notifications and deletion.

## Open questions

None.
