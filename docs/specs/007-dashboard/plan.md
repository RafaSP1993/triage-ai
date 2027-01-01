# 007: Plan

Status: Approved
Spec: [spec.md](spec.md), approved on 25 December 2026

## Decisions for the owner

The owner approved these recommendations on 2 January 2027.

| # | Question | Recommendation | Why | Alternative |
| --- | --- | --- | --- | --- |
| 1 | What do the counts do when a date range is chosen? | They are plain text, and the page says that only "Any time" opens the list | The list has no date filter, so the link would show a different number of incidents | Add a creation date filter to the list: every range works, but it changes spec 002 and adds about one task |
| 2 | How are the charts drawn? | Tables with a bar in each row, in CSS, without a library | Every chart here is a count by category. The value is already text, which is what AC-007-08 asks for | A chart library: more kinds of chart, one more dependency, and a separate text version to maintain |
| 3 | Which proposals count for the correction rate? | Every finished one, also those that no agent has reviewed. The page shows "2 of 10" beside the percentage and says so | It is what AC-007-05 describes, and the data does not say who reviewed a proposal and agreed | Only proposals of resolved incidents: closer to "reviewed", but it changes AC-007-05 and has fewer cases |

### Changes to the spec

Planning showed cases that the spec does not cover. The owner approved them with this plan, and `spec.md` already includes them:

- Unresolved incidents without a priority or a component appear as "Not classified", so each table adds up to the number of unresolved incidents.
- "Last 7 days" means the last 7 times 24 hours, and the same for 30 and 90. It does not depend on the time zone.
- These counts are never links, because the list cannot filter by them: "Not classified", pending and failed.
- The correction rate uses proposals whose classification is `COMPLETED` or `CORRECTED`. A field counts as corrected when its current value is not the proposed one. Values that an agent filled in without any proposal do not count.
- With "Both" sources, the classification still covers only the incidents of the application, and the page says so.

## Approach

Everything arrives in one pull request from `feat/007-dashboard`, split into small commits: backend first, then interface.

### Backend

The new package `dashboard` has a controller, a service and the response records. It has no repository: each feature counts its own data, and `dashboard` only joins the results.

| Class | Package | Responsibility |
| --- | --- | --- |
| `MetricsScope` | `incident` | Record with the sources and, optionally, the first creation date. Both features receive it |
| `IncidentMetricsService`, `IncidentMetricsRepository` | `incident` | Counts and median |
| `ClassificationMetricsService`, `ClassificationMetricsRepository` | `triage` | Pending, failed, proposals and corrections by field |
| `DashboardService`, `DashboardController` | `dashboard` | Turns the period into a date with the `Clock`, and builds the answer |

- The repositories use `JdbcClient`, as `EmbeddingRepository` does, because JPQL is awkward for the median. Like that one, the repository in `triage` joins the `incident` table in SQL.
- One query groups the incidents by status, priority and component. It returns at most 198 rows, and the service adds them up.
- Every status, priority and component is in the answer, also with zero, in the order of the catalogue.
- The median is `percentile_cont(0.5)` over the time from `created_at` to `resolved_at`, only of incidents that are `RESOLVED` now. With an even number, it is the middle point of the two central values.
- `DashboardService` reads everything in one read-only transaction with `REPEATABLE READ`, so a change halfway cannot make two figures disagree.

### Interface

- Route `/dashboard`, loaded on demand, with a new guard for AGENT and ADMIN. The menu shows "Dashboard" only to them. A USER who types the address goes to the incident list.
- The two filters, source and creation date, live only in the address, as in the list. The default is TriageAI and any time.
- Four sections: incidents by status, unresolved by priority, unresolved by component, and classification. The median is a figure with its text, for example "3 days 4 hours".
- Each table has a caption, row headers, the count as text and a bar. The bar is hidden from screen readers, because it repeats the count. All bars have the same colour, from the theme.
- The width of a bar is set with an Angular style binding, which the Content Security Policy of nginx allows. A `style` attribute written in the HTML would be blocked.
- A count opens the list with its filters. "Unresolved" is `OPEN` plus `IN_PROGRESS`. Zero is not a link.
- If the request fails, the page shows the error and "Try again". An unknown value in the address also offers the default view.
- The names of the catalogue move from `features/incidents` to `shared`, because features cannot import each other.

## API changes

| Method and path | Access | Request | Success | Errors |
| --- | --- | --- | --- | --- |
| `GET /api/v1/dashboard` | AGENT, ADMIN | `source`, `period` | `200`, dashboard | `400`, `401`, `403` |

- `source` takes one or several sources, as the list does. Without it, only `APPLICATION`.
- `period` is `ALL`, the default, `LAST_7_DAYS`, `LAST_30_DAYS` or `LAST_90_DAYS`.

| Field of the answer | Content |
| --- | --- |
| `byStatus` | `status` and `count`, three items |
| `unresolvedByPriority` | `priority` and `count`, six items. The last one has `priority: null`, the not classified |
| `unresolvedByComponent` | `component` and `count`, eleven items. The last one has `component: null` |
| `medianResolutionSeconds` | `null` if nothing is resolved |
| `classification` | `pending`, `failed`, `proposals`, `correctedType`, `correctedComponent` and `correctedPriority`. `null` if the sources do not include `APPLICATION` |

The API returns counts, and the page works out the percentages. With no proposals, the page shows "no data" instead of 0%.

One request brings everything. This is how the spec's "one metric fails to load" is met: if any query fails, the whole page shows the error and the retry, and never half of the figures.

## Data changes

None, and no new index. On PostgreSQL 16 with 5,000 synthetic incidents of 4,000 characters, each of the three queries took less than 5 ms. The application has about 2,400 after the import.

The same check confirmed the median with no rows (`null`) and with four values, and the case of AC-007-05: of 10 proposals with 2 priorities changed, 2 corrections of priority and none of type or component.

## Test plan

| Criterion | Test level | What it checks |
| --- | --- | --- |
| AC-007-01 | Data slice, integration | Known incidents of every status, with and without classification; each table adds up to its total |
| AC-007-02 | Integration | Without `source`, no imported ones; with each source and with both, the right ones |
| AC-007-03 | Unit, integration | With a fixed `Clock`: an incident exactly at the limit counts and one just before does not, in every metric |
| AC-007-04 | Data slice | Odd and even numbers of resolved ones; a reopened one does not count; one resolved again counts up to its last resolution |
| AC-007-05 | Data slice, frontend unit | 10 proposals with 2 priorities changed: 20% and "2 of 10". The other fields, 0% |
| AC-007-06 | Frontend unit, end to end | The link of each count has its filters; the list shows the same number |
| AC-007-07 | Web slice, frontend unit | No token, USER, AGENT and ADMIN; the menu and the guard for each role |
| AC-007-08 | Frontend unit | Each table is found by its name and each value by its row; the bars are hidden |
| AC-000-04 | Web slice | An unknown source or period gives `400` with the field |
| AC-000-06 | Integration | The OpenAPI document matches `frontend/openapi.json` |
| AC-000-10 | Frontend unit | Loading, failed with retry, and no data |

Tests also cover:

- a correction that keeps the three proposed values, which is not a change in any field;
- a failed classification filled in by hand, which is not a proposal;
- an incident that is pending again and still keeps its old proposal, which is only pending;
- a selection with no incidents: zeros, "no data" in the median and the rates;
- a date range, with which no count is a link.

There is no new end-to-end journey. The existing one of the incidents goes on: when the incident is resolved, the AGENT opens the dashboard, follows the count of resolved ones and finds the same total in the list.

## New dependencies

None. The row "Chart library" of `docs/tech-stack.md` will say that it is not needed. `docs/architecture.md` already has the `dashboard` package.

## Risks

| Risk | Response |
| --- | --- |
| A low correction rate can mean that nobody reviewed, not that the model is right | The page and the README say that it only counts what agents changed. The accuracy of the model is measured by `evaluate` |
| If the text changes and an agent classifies before the model answers again, the comparison uses the proposal for the old text | Accepted: it needs an edit and a correction within a few seconds, or a failed second answer. Avoiding it needs a new column. The README says it |
| With a short range, the median only has incidents that were resolved quickly | The page says that it uses incidents created in the range |
| With "Both", the 2,400 imported incidents hide those of the application | They are out by default |
| Spec 006 is being planned at the same time and both touch the README and the OpenAPI document | The second one to merge updates its branch. This one adds no migration, so the numbers cannot clash |
