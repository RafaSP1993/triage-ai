---
paths:
  - "backend/src/main/java/**/triage/**"
  - "backend/src/main/resources/prompts/**"
---

# AI rules

## Boundaries

- Services depend on our own interfaces. Spring AI types stay inside `triage.ai`.
- The chat provider is configurable: Ollama by default, Claude or OpenAI with the owner's own key. No
  provider checks in business code.
- Never fall back to another provider on failure. Incident text only goes where the owner chose.
- Keys come from environment variables. Never store, log, return or display them.

## Calls to the model

- Never call a model inside a database transaction.
- Every call has a timeout and a limited number of retries. A model failure never blocks creating,
  reading or updating an incident: record the failure and allow a manual retry.
- Save the provider, model name and prompt version with every result.

## Untrusted text

- Pass incident text as clearly delimited data in the user message, never in the system message.
- Limit its length before sending it.
- The model has no tools and performs no actions. Its output is only shown or stored.
- Validate every output in code: type, component and priority must be in the catalogue. Reject
  anything else instead of guessing.
- Render model output as text, never as HTML.

## Suggestions

- Decide in code, before calling the model, whether there is enough evidence. If not, say so and do
  not call it.
- Every citation must be one of the incidents retrieved for that request. Discard the suggestion if
  it cites any other, or none.

## Embeddings

- Embeddings always come from the local Ollama model, whichever chat provider is active. Use cosine
  distance and the dimension recorded in `docs/tech-stack.md`.
- Store the model with each vector and filter by the active one. Vectors from different models are not
  comparable, even with the same dimension.
- Changing the embedding model means re-embedding every incident with the repeatable command, and
  measuring its similarity threshold again. Never reuse the threshold of another model.
- The command resumes where it stopped and skips incidents that already have a vector.
- Models need different task prefixes or task types. The adapter handles that, not the service.
