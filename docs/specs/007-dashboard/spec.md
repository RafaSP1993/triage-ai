# 007: Dashboard

Status: Approved

## Goal

Agents need to see at a glance how much work is waiting, where it concentrates and whether the automatic classification can be trusted.

## Behaviour

One page shows, for incidents created in the application by default:

- Incidents by status.
- Unresolved incidents by priority and by component. Those without a value appear as "Not classified", so each table adds up to the number of unresolved incidents.
- Median time from creation to resolution.
- Classification: how many are pending or failed, and the share of proposals that agents corrected, per field. It covers only the incidents of the application, also when the filter shows both sources.

A source filter switches to imported incidents or to both. A date range filters by creation date: last 7, 30 or 90 days, or all, which is the default. The last 7 days are the last 7 times 24 hours, and the same for 30 and 90.

Each count opens the incident list with the matching filters, when the list has them. The list cannot filter by creation date, by "Not classified" or by the state of the classification, so those counts are not links.

The correction rate uses the proposals whose classification is `COMPLETED` or `CORRECTED`, also those that no agent has reviewed. A field counts as corrected when its current value is not the proposed one. Values that an agent filled in without any proposal do not count.

## Permissions

| Action | USER | AGENT | ADMIN |
| --- | --- | --- | --- |
| See the dashboard | No | Yes | Yes |

## Acceptance criteria

- AC-007-01: Given known incidents, when an AGENT opens the dashboard, then every count matches them.
- AC-007-02: Given imported incidents, when the dashboard opens, then they are not counted until the source filter includes them.
- AC-007-03: Given a date range, when it is chosen, then every metric uses only incidents created in it.
- AC-007-04: Given resolved incidents, when the median is shown, then it uses only those currently `RESOLVED`.
- AC-007-05: Given 10 completed proposals of which agents changed the priority in 2, when the dashboard opens, then the priority correction rate is 20%.
- AC-007-06: Given a count by status with no date range, when it is opened, then the list shows the same number of incidents.
- AC-007-07: Given a USER, when they request the dashboard or its data, then the answer is `403` and the menu does not offer it.
- AC-007-08: Given any chart, when it is read without colour or with a screen reader, then its values are available as text.

## Errors and edge cases

| Situation | Expected result |
| --- | --- |
| No incidents in the selection | Zero counts; median and rates show "no data", not zero |
| Imported incidents only | Classification metrics show "no data" |
| One metric fails to load | The page shows an error and a retry |

## Out of scope

Custom reports, export, live updates and metrics per person.

## Open questions

None.
