package com.triageai.incident;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface IncidentRepository
    extends JpaRepository<IncidentEntity, UUID>, JpaSpecificationExecutor<IncidentEntity> {

  Optional<IncidentEntity> findByJiraKey(String jiraKey);

  @Query(
      """
      select new com.triageai.incident.IncidentText(i.id, i.title, i.description)
      from IncidentEntity i
      order by i.createdAt desc, i.id
      """)
  List<IncidentText> findTexts();

  @Query(
      """
      select new com.triageai.incident.IncidentRepository$ImportedKey(i.jiraKey, i.id)
      from IncidentEntity i
      where i.source = com.triageai.incident.IncidentSource.KAFKA_JIRA
      """)
  List<ImportedKey> findImportedKeys();

  /** The hash gives an order that has nothing to do with the content and never changes. */
  @Query(
      """
      select i from IncidentEntity i
      where i.source = com.triageai.incident.IncidentSource.KAFKA_JIRA
      order by function('md5', i.jiraKey), i.id
      """)
  List<IncidentEntity> findImportedShuffled(Pageable range);

  @Query(
      """
      select new com.triageai.incident.IncidentText(i.id, i.title, i.description)
      from IncidentEntity i
      where i.id = :id
      """)
  Optional<IncidentText> findText(UUID id);

  List<IncidentEntity> findByIdInAndStatus(Collection<UUID> ids, IncidentStatus status);

  /** Waits for whoever is changing the incident, and makes the next ones wait. */
  @Query(value = "select id from incident where id = :id for no key update", nativeQuery = true)
  Optional<UUID> lock(UUID id);

  /**
   * Leaves the version alone. Forgets the entities that were read before, because this does not
   * change them.
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
      update IncidentEntity i
      set i.type = :type, i.component = :component, i.priority = :priority
      where i.id = :id and i.source = com.triageai.incident.IncidentSource.APPLICATION
      """)
  void setClassification(
      UUID id,
      @Nullable IncidentType type,
      @Nullable IncidentComponent component,
      @Nullable IncidentPriority priority);

  record ImportedKey(String jiraKey, UUID id) {}
}
