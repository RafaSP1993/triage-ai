# 005: Similar incidents

Status: Approved

## Goal

Many problems have been solved before under other words. An agent opens an incident and sees the resolved cases closest in meaning, with how each was solved.

## Behaviour

- The incident page shows up to five resolved incidents, most similar first.
- Each result shows title, source, component, how similar it is, its resolution text and a link: to the incident, or also to Jira if imported.
- The search works from any incident, also from a resolved or an imported one.
- Results come from imported incidents and from incidents resolved in the application.
- A long resolution shows its start, with a button to read all of it.
- Cases below the similarity threshold are not shown. If none remain, the page says that no similar case was found.
- The text of a new or edited incident is prepared in the background. Until then the page says that the search is not ready, and the incident does not appear in the results of others.
- Not ready has two forms: being prepared, and not prepared because something failed. Only the second one offers a retry.
- Incidents created before this feature are prepared the first time it starts.
- Search always uses the local embedding model, whichever chat provider is active.

## Permissions

| Action | USER | AGENT | ADMIN |
| --- | --- | --- | --- |
| See similar incidents | No | Yes | Yes |

A USER has no access because the results would show other people's incidents.

## Acceptance criteria

- AC-005-01: Given resolved incidents above the threshold, when an AGENT opens an incident, then they see at most five, ordered from most to least similar.
- AC-005-02: Given an incident, when its similar cases are listed, then it never appears in its own list.
- AC-005-03: Given incidents that are not `RESOLVED`, when a search runs, then none of them appears.
- AC-005-04: Given an incident that is resolved in the application, when a later search runs, then it can appear; and if it is reopened, it no longer does.
- AC-005-05: Given no case above the threshold, when a search runs, then the list is empty and the page says so.
- AC-005-06: Given an incident whose text is not prepared yet, when an AGENT opens it, then the answer says it is not ready, which differs from an empty list.
- AC-005-07: Given an edited title or description, when the new text is prepared, then results reflect the new text.
- AC-005-08: Given vectors from another embedding model, when a search runs, then they are ignored.
- AC-005-09: Given the evaluation set, when the evaluation runs by hand, then it reports recall@5 and the threshold chosen from it.

## Errors and edge cases

| Situation | Expected result |
| --- | --- |
| The local model is down | The rest of the page works; an AGENT can retry the preparation |
| Nothing imported and nothing resolved | Empty list with a hint to run the import |
| The embedding model is changed | The import command prepares every incident again, also those of the application, and the threshold is measured again |

## Out of scope

Free-text semantic search, marking duplicates, linking incidents and feedback on results.

## Open questions

None.
