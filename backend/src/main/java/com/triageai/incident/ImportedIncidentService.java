package com.triageai.incident;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Stores the incidents of Kafka. Never touches those created in the application. */
@Service
public class ImportedIncidentService {

  private final IncidentRepository incidents;

  ImportedIncidentService(IncidentRepository incidents) {
    this.incidents = incidents;
  }

  /**
   * Creates the incident, or updates the one with the same Jira key. Each call is a transaction of
   * its own, so what was saved stays if a later one fails.
   */
  @Transactional
  public ImportResult save(ImportedIncident imported) {
    IncidentEntity stored = incidents.findByJiraKey(imported.jiraKey()).orElse(null);
    if (stored == null) {
      incidents.saveAndFlush(new IncidentEntity(imported));
      return ImportResult.CREATED;
    }
    long version = stored.getVersion();
    stored.copyFrom(imported);
    // Hibernate only writes, and raises the version, if a value is different.
    incidents.flush();
    return stored.getVersion() == version ? ImportResult.UNCHANGED : ImportResult.UPDATED;
  }

  /** Returns the text of every imported incident, the last resolved first. */
  @Transactional(readOnly = true)
  public List<IncidentText> importedTexts() {
    return incidents.findImportedTexts();
  }
}
