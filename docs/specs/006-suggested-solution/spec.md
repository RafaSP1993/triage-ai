# 006: Suggested solution

Status: Approved

## Goal

Reading five old cases takes time. An agent asks for a suggestion based only on those cases, and can check each claim against its source. When the cases are not enough, the system says so instead of inventing an answer.

## Behaviour

- An AGENT asks for a suggestion from the incident page. It is never generated without being asked.
- The system takes the similar cases of spec 005. If too few pass the threshold, it answers """not enough evidence""" and does not call the model.
- Otherwise it shows one to four short statements. Each one cites at least one case, and each citation opens the case it names.
- It is generated in the background. Meanwhile, any agent who opens the incident sees that it is being generated.
- The page states that the text was generated, with its provider, model and date.
- The latest suggestion is kept and shown to any agent who opens the incident. Only a new valid one replaces it: after "not enough evidence", an invalid answer or a failure, the earlier one stays next to the result of the last request.
- If the title or description changed after asking, the page warns that the suggestion is out of date. If the old text comes back, the warning disappears.
- The suggestion never changes the incident. The agent writes the resolution.

## Permissions

| Action | USER | AGENT | ADMIN |
| --- | --- | --- | --- |
| Ask for a suggestion, see it | No | Yes | Yes |

## Acceptance criteria

- AC-006-01: Given enough similar cases, when an AGENT asks for a suggestion, then they get a text with at least one citation.
- AC-006-02: Given a suggestion, when a citation is opened, then it leads to an incident that was retrieved for that request.
- AC-006-03: Given too few cases above the threshold, when an AGENT asks, then the answer is """not enough evidence""" and the model is not called.
- AC-006-04: Given a model answer that cites a case that was not retrieved, or cites none, when it arrives, then it is discarded and the agent sees that no valid suggestion was produced.
- AC-006-05: Given a model that says the cases do not answer the problem, when it replies, then the agent sees """not enough evidence""".
- AC-006-06: Given a timeout or provider error, when the retries run out, then the agent sees a clear error, any earlier suggestion stays and they can ask again.
- AC-006-07: Given an incident or a retrieved case with text that gives orders to the model, when a suggestion is generated, then that text is sent only as delimited data and the citation check still applies.
- AC-006-08: Given a stored suggestion, when another AGENT opens the incident, then they see it with its provider, model and date.
- AC-006-09: Given a stored suggestion, when the title or description changes, then it is marked as out of date.
- AC-006-10: Given a suggestion, when it is shown, then the incident's status and resolution are unchanged.

## Errors and edge cases

| Situation | Expected result |
| --- | --- |
| Text not prepared for search yet | `409`, `SEARCH_NOT_READY` |
| Two requests at once for one incident | One runs; the other gets `409` |
| The application stops while it is being generated | The request counts as failed, and nobody asks the model again until an agent does |
| The text changes while the model answers | The suggestion is kept and marked as out of date |
| Only some statements cite a case that was retrieved | The whole suggestion is discarded |
| Incident already `RESOLVED`, as every imported one | No suggestion is offered; the earlier one can still be read |
| A cited case is reopened later | The citation still opens it, with its current status |

The minimum number of cases comes from the evaluation in spec 005, and is configuration.

## Out of scope

Chat, applying a solution automatically, rating suggestions and keeping older versions.

## Open questions

None.
