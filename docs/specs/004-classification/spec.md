# 004: Classification

Status: Approved

## Goal

Agents lose time sorting new incidents by hand. The system proposes type, component and priority a moment after creation, and an agent can correct it.

## Behaviour

- A new incident is saved at once and shows its classification as pending. The result appears later without blocking anyone.
- The three values always come from the catalogue. An answer with any other value is a failure, never a guess.
- The status is `PENDING`, `COMPLETED`, `FAILED` or `CORRECTED`. While it is `PENDING` or `FAILED` the incident has no type, component or priority.
- If it fails, AGENT and ADMIN can retry it or fill in the values by hand.
- AGENT and ADMIN can correct any value. The original proposal is kept to measure how often the model is right. A correction gives the three values at once and needs no finished proposal; an answer that arrives after it is discarded.
- Editing the title or description of an unresolved incident classifies it again, unless an agent has already corrected it. Saving the same text again changes nothing.
- An automatic classification is not an edit: it does not change the date of the last update, and nobody who is editing the incident gets a conflict because of it.
- Incidents created before this feature, except the imported ones, are classified when the application first starts with it.
- The reporter sees the current classification of their own incidents, but cannot change it.
- Each result records the provider, model and prompt version.

## Permissions

| Action | USER | AGENT | ADMIN |
| --- | --- | --- | --- |
| See the classification | Own incidents | All | All |
| Correct it, retry it | No | Yes | Yes |
| See the original proposal, provider and model | No | Yes | Yes |

## Acceptance criteria

- AC-004-01: Given a valid new incident, when it is created, then the answer arrives without waiting for the model and the classification is `PENDING`.
- AC-004-02: Given a pending incident, when the model returns three valid values, then the classification is `COMPLETED` and shows them.
- AC-004-03: Given an answer that is malformed or outside the catalogue, when it arrives, then the classification is `FAILED` and no value is stored.
- AC-004-04: Given a timeout or provider error, when the retries run out, then the classification is `FAILED` and no other provider is tried.
- AC-004-05: Given a `FAILED` classification, when an AGENT retries it, then it returns to `PENDING` and is processed again.
- AC-004-06: Given any classification, when an AGENT corrects a value, then the new value is shown and the original proposal is still available.
- AC-004-07: Given a corrected incident, when its text is edited or a late model answer arrives, then the correction stays.
- AC-004-08: Given text edited while the model is working, when the old answer arrives, then it is discarded and the new text is classified.
- AC-004-09: Given pending incidents when the application stops, when it starts again, then they are processed.
- AC-004-10: Given a description that orders the model to choose a value or ignore its rules, when it is classified, then the text is sent only as delimited data and the result still has to pass the catalogue check.
- AC-004-11: Given held-out Kafka incidents, when the evaluation runs by hand, then it reports accuracy per field beside the accuracy of always choosing the most common value.

## Errors and edge cases

| Situation | Expected result |
| --- | --- |
| Text longer than the model limit | Shortened before sending; the stored text does not change |
| Two retries at once | Only one runs |
| Retry on a completed or corrected classification | `409` |
| Two people correct at once, or the model answers while an agent corrects | The second save gets `409` and sees the current values, without losing its own |
| Text edited while pending, on an incident that was resolved meanwhile | Classified again, because the answer would belong to the old text |
| Classification of an imported incident | `404`: its values come from Jira and have no proposal |
| Text in a language other than English | Classified the same way, with no quality promise |

## Out of scope

Training a model, a confidence score, explaining the choice and classifying imported incidents.

## Open questions

None.
