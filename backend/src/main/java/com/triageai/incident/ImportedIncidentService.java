package com.triageai.incident;

import java.util.List;
import org.springframework.data.domain.PageRequest;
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

  /**
   * Returns imported incidents with the values of Jira, to compare them with those of a model. The
   * order looks random but is always the same, so two calls return the same incidents.
   *
   * @param reserved how many of the first ones to leave out
   * @param limit how many to return at most
   */
  @Transactional(readOnly = true)
  public List<ClassifiedText> sample(int reserved, int limit) {
    return incidents.findImportedShuffled(PageRequest.ofSize(reserved + limit)).stream()
        .skip(reserved)
        .map(ImportedIncidentService::classifiedText)
        .toList();
  }

  private static ClassifiedText classifiedText(IncidentEntity incident) {
    return new ClassifiedText(
        new IncidentText(incident.getId(), incident.getTitle(), incident.getDescription()),
        new IncidentClassification(
            incident.getType(), incident.getComponent(), incident.getPriority()));
  }
}
