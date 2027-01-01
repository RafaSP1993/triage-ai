# 007: Tasks

Status: Approved
Plan: [plan.md](plan.md)

Each task leaves the build green and includes its tests. Each one is at least one commit, in this order, on `feat/007-dashboard`.

## Before the code

- [x] T1: Add the approved changes to `spec.md`, and the decision about the chart library to `docs/tech-stack.md`.

## Metrics

- [ ] T2: `MetricsScope`, and the counts by status, priority and component in `IncidentMetricsService`, with zeros and the not classified. (AC-007-01, AC-007-02, AC-007-03)
- [ ] T3: Median time to resolution. (AC-007-04)
- [ ] T4: `ClassificationMetricsService`: pending, failed, proposals and corrections by field. (AC-007-05)
- [ ] T5: `GET /api/v1/dashboard`, with its filters, roles, one snapshot of the data, the OpenAPI document and the generated client. (AC-007-02, AC-007-03, AC-007-07, AC-000-04, AC-000-06)

## Interface

- [ ] T6: Move the names of the catalogue to `shared`, with no change in behaviour.
- [ ] T7: Route, guard and menu by role; page with the two filters in the address, and the loading and failed states. (AC-007-07, AC-000-10)
- [ ] T8: Tables with bars by status, priority and component, their links to the list, and the median. (AC-007-01, AC-007-06, AC-007-08)
- [ ] T9: Classification section: pending, failed, the rate of each field and "no data". (AC-007-05, AC-007-08)
- [ ] T10: End-to-end journey: from the count of resolved incidents to the list. (AC-007-06)

## Closing

- [ ] T11: Real run with the imported incidents and some of the application: compare the figures with the list, and use the page with the keyboard alone. Results in the pull request.
- [ ] T12: README: what the dashboard shows, its limits, and the status of this spec.
