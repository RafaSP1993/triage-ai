package com.triageai.incident;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * An incident that was solved, and how.
 *
 * @param component null if nobody classified it
 * @param jiraKey null unless it was imported, like {@code jiraUrl}
 */
public record ResolvedIncident(
    UUID id,
    String title,
    IncidentSource source,
    @Nullable IncidentComponent component,
    String resolution,
    @Nullable String jiraKey,
    @Nullable String jiraUrl) {

  static ResolvedIncident from(IncidentEntity incident) {
    return new ResolvedIncident(
        incident.getId(),
        incident.getTitle(),
        incident.getSource(),
        incident.getComponent(),
        incident.getResolution(),
        incident.getJiraKey(),
        IncidentResponse.jiraUrl(incident.getJiraKey()));
  }

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "ResolvedIncident[id=" + id + "]";
  }
}
