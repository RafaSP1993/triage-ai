# 003: Kafka import

Status: Approved

## Goal

Similarity search and suggestions need real solved cases from the first day. The owner loads about 2,300 fixed incidents from the public Apache Kafka Jira, with the solution taken from Kafka's Git history, using one command that can be run again safely.

## Behaviour

- The person running the project starts the import with one documented command. The application also works without it, with no historical cases.
- It reads bugs, improvements, new features and tasks marked as fixed that have a component, most recently resolved first, up to a configurable limit of 3,000 imported incidents by default. The description and the solution need at least 100 characters each.
- Each one keeps its Jira key, link, title, description, type, component, priority and dates. Its resolution text is the message of the commit whose title names the Jira key; if there are several, the longest one. Commits that undo another one, whose title starts with `Revert`, are ignored.
- A description over 32,767 characters is shortened to that limit and ends with a mark that says so.
- Jira people fields and Jira comments are never stored, and lines that name commit authors, reviewers or contributors, or the branch of an author, are removed. Email addresses, Jira user mentions and GitHub mentions in commit messages are replaced with a neutral mark.
- Imported incidents are `RESOLVED`, carry the source `KAFKA_JIRA` and show a link to the original.
- They keep the classification from Jira, mapped to the catalogue. The model does not classify them.
- The command prepares them for similarity search and ends with a summary: read, created, updated, unchanged, skipped with the reason, and failed.
- It never deletes. An incident that no longer meets the conditions in Jira stays as it was.

## Permissions

The import is not available in the API or the interface. It needs access to the computer that runs the application.

## Acceptance criteria

- AC-003-01: Given an empty database, when the import finishes, then it holds up to the limit of resolved incidents, each with its Jira key and link.
- AC-003-02: Given a finished import, when it runs again with the same source data, then no incident is duplicated or changed.
- AC-003-03: Given an incident that changed in Jira, when the import runs again, then the stored copy is updated.
- AC-003-04: Given an import that stopped halfway, when it runs again, then it completes without repeating the finished similarity work.
- AC-003-05: Given source data with a reporter, an assignee, a commit author and reviewer lines, when it is imported, then none of them is stored or logged.
- AC-003-06: Given text with an email address, a Jira user mention or, in a commit message, a GitHub mention, when it is imported, then the mark replaces it.
- AC-003-07: Given a type or component outside the catalogue, when it is imported, then type maps by the documented table and component becomes `OTHER`.
- AC-003-08: Given an incident with no matching commit, or with a description or solution under 100 characters, when it is read, then it is skipped and counted with the reason.
- AC-003-09: Given incidents created in the application, when the import runs, then they do not change.
- AC-003-10: Given the README, when a reader looks for the data source, then it names the Apache Kafka Jira and Git repository, links to both and gives the import command.

## Errors and edge cases

| Situation | Expected result |
| --- | --- |
| Jira or the Git server does not answer or limits requests | Waits and retries a few times, then stops with a clear message and keeps what it saved |
| One incident is malformed | Skipped and counted; the rest continue |
| The local embedding model is not available | Stops with a clear message; running it again resumes |
| A person's name written in free text | Cannot be detected reliably. The README states this limit |

## Out of scope

Scheduled synchronisation, other projects or trackers, attachments and writing back to Jira.

## Open questions

None.
