package com.triageai.triage;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ClassificationRepository extends JpaRepository<ClassificationEntity, UUID> {

  /** The one that has waited longest goes first. */
  @Query(
      """
      select c.incidentId from ClassificationEntity c
      where c.status = com.triageai.triage.ClassificationStatus.PENDING
      order by c.updatedAt, c.incidentId
      """)
  List<UUID> findPending();
}
