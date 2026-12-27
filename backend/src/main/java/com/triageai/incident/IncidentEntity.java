package com.triageai.incident;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.DynamicUpdate;

/**
 * Only writes the columns that changed, so a person who saves never overwrites the classification
 * that arrived meanwhile.
 */
@Entity
@DynamicUpdate
@Table(name = "incident")
class IncidentEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false)
  private IncidentSource source;

  /** Only the id, because the account belongs to another feature. Null if imported. */
  @Column(updatable = false)
  private UUID reporterId;

  @Column(nullable = false)
  private String title;

  @Column(nullable = false)
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private IncidentStatus status;

  @Enumerated(EnumType.STRING)
  private IncidentType type;

  @Enumerated(EnumType.STRING)
  private IncidentComponent component;

  @Enumerated(EnumType.STRING)
  private IncidentPriority priority;

  private String resolution;

  private Instant resolvedAt;

  @Column(nullable = false, updatable = false)
  private Instant createdAt;

  @Column(nullable = false)
  private Instant updatedAt;

  /** Only if imported. */
  @Column(updatable = false)
  private String jiraKey;

  @Version private Long version;

  protected IncidentEntity() {
    // Required by JPA.
  }

  /** An incident reported in the application. */
  IncidentEntity(UUID reporterId, String title, String description, Instant createdAt) {
    this.source = IncidentSource.APPLICATION;
    this.reporterId = reporterId;
    this.title = title;
    this.description = description;
    this.status = IncidentStatus.OPEN;
    this.createdAt = createdAt;
    this.updatedAt = createdAt;
  }

  /** An incident of Kafka, already resolved. */
  IncidentEntity(ImportedIncident imported) {
    this.source = IncidentSource.KAFKA_JIRA;
    this.jiraKey = imported.jiraKey();
    this.status = IncidentStatus.RESOLVED;
    this.createdAt = imported.createdAt();
    copyFrom(imported);
  }

  /**
   * Takes the current content of Jira and Git. Equal values leave the row and its version alone.
   */
  final void copyFrom(ImportedIncident imported) {
    this.title = imported.title();
    this.description = imported.description();
    this.type = imported.type();
    this.component = imported.component();
    this.priority = imported.priority();
    this.resolution = imported.resolution();
    this.updatedAt = imported.updatedAt();
    this.resolvedAt = imported.resolvedAt();
  }

  boolean hasText(String otherTitle, String otherDescription) {
    return title.equals(otherTitle) && description.equals(otherDescription);
  }

  void edit(String newTitle, String newDescription, Instant changedAt) {
    this.title = newTitle;
    this.description = newDescription;
    this.updatedAt = changedAt;
  }

  /** Starts the work or takes it up again. The resolution, if there was one, is kept. */
  void start(Instant changedAt) {
    this.status = IncidentStatus.IN_PROGRESS;
    this.resolvedAt = null;
    this.updatedAt = changedAt;
  }

  void resolve(String newResolution, Instant changedAt) {
    this.status = IncidentStatus.RESOLVED;
    this.resolution = newResolution;
    this.resolvedAt = changedAt;
    this.updatedAt = changedAt;
  }

  void correctResolution(String newResolution, Instant changedAt) {
    this.resolution = newResolution;
    this.updatedAt = changedAt;
  }

  UUID getId() {
    return id;
  }

  IncidentSource getSource() {
    return source;
  }

  UUID getReporterId() {
    return reporterId;
  }

  String getTitle() {
    return title;
  }

  String getDescription() {
    return description;
  }

  IncidentStatus getStatus() {
    return status;
  }

  IncidentType getType() {
    return type;
  }

  IncidentComponent getComponent() {
    return component;
  }

  IncidentPriority getPriority() {
    return priority;
  }

  String getResolution() {
    return resolution;
  }

  Instant getResolvedAt() {
    return resolvedAt;
  }

  Instant getCreatedAt() {
    return createdAt;
  }

  Instant getUpdatedAt() {
    return updatedAt;
  }

  String getJiraKey() {
    return jiraKey;
  }

  Long getVersion() {
    return version;
  }
}
