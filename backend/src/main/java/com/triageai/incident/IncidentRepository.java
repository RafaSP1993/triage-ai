package com.triageai.incident;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

interface IncidentRepository
    extends JpaRepository<IncidentEntity, UUID>, JpaSpecificationExecutor<IncidentEntity> {

  Optional<IncidentEntity> findByJiraKey(String jiraKey);

  @Query(
      """
      select new com.triageai.incident.IncidentText(i.id, i.title, i.description)
      from IncidentEntity i
      where i.source = com.triageai.incident.IncidentSource.KAFKA_JIRA
      order by i.resolvedAt desc, i.id
      """)
  List<IncidentText> findImportedTexts();
}
