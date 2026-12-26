---
paths:
  - "frontend/**/*.{ts,html,scss}"
---

# Frontend rules

- Organise by feature under `src/app/features/`. Shared UI goes in `shared/`; auth, interceptors and
  guards in `core/`. Features do not import each other.
- Standalone components, `inject()`, signals, `OnPush`, and built-in control flow (`@if`, `@for`).
- TypeScript is strict, with strict templates. No `any` and no non-null `!`.
- State lives in signals inside services. No state library in v1. Use RxJS for streams of events, not
  to hold state.
- API types and calls are generated from the backend's OpenAPI document. Never edit or duplicate them.
- Use signal forms, with the same limits as the backend. The server's validation is the one that counts.
- Lazy-load each feature route. Guards improve navigation; they are not security.
- Every view that loads data handles four states: loading, empty, error and success.
- Use Angular Material and its theme tokens. No hard-coded colours.
- Accessibility: semantic HTML, labelled controls, keyboard use, and never colour alone.
- Never use `bypassSecurityTrustHtml`. Incident and model text is always rendered as text.
