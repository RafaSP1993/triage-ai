package com.triageai.triage;

import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/**
 * The state of the classification and the last proposal of the model. The current values belong to
 * the incident.
 */
@Entity
@Table(name = "incident_classification")
class ClassificationEntity {

  @Id private UUID incidentId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ClassificationStatus status;

  @Column(nullable = false)
  private int request;

  @Enumerated(EnumType.STRING)
  private IncidentType proposedType;

  @Enumerated(EnumType.STRING)
  private IncidentComponent proposedComponent;

  @Enumerated(EnumType.STRING)
  private IncidentPriority proposedPriority;

  private String provider;

  private String model;

  private String promptVersion;

  /** Null if the model never gave a valid answer. */
  private Instant proposedAt;

  @Column(nullable = false)
  private Instant updatedAt;

  @Version private Long version;

  protected ClassificationEntity() {
    // Required by JPA.
  }

  ClassificationEntity(UUID incidentId) {
    this.incidentId = incidentId;
  }

  /** Asks for a new classification. Any answer to an earlier request is no longer valid. */
  void request(Instant changedAt) {
    this.status = ClassificationStatus.PENDING;
    this.request++;
    this.updatedAt = changedAt;
  }

  void complete(Proposal proposal, Instant changedAt) {
    this.status = ClassificationStatus.COMPLETED;
    this.proposedType = proposal.values().type();
    this.proposedComponent = proposal.values().component();
    this.proposedPriority = proposal.values().priority();
    this.provider = proposal.provider();
    this.model = proposal.model();
    this.promptVersion = proposal.promptVersion();
    this.proposedAt = changedAt;
    this.updatedAt = changedAt;
  }

  void fail(Instant changedAt) {
    this.status = ClassificationStatus.FAILED;
    this.updatedAt = changedAt;
  }

  /** The proposal stays, to measure how often the model is right. */
  void correct(Instant changedAt) {
    this.status = ClassificationStatus.CORRECTED;
    this.updatedAt = changedAt;
  }

  boolean isWaitingFor(int answeredRequest) {
    return status == ClassificationStatus.PENDING && request == answeredRequest;
  }

  boolean hasProposal() {
    return proposedAt != null;
  }

  UUID getIncidentId() {
    return incidentId;
  }

  ClassificationStatus getStatus() {
    return status;
  }

  int getRequest() {
    return request;
  }

  IncidentClassification getProposedValues() {
    return new IncidentClassification(proposedType, proposedComponent, proposedPriority);
  }

  String getProvider() {
    return provider;
  }

  String getModel() {
    return model;
  }

  String getPromptVersion() {
    return promptVersion;
  }

  Instant getProposedAt() {
    return proposedAt;
  }

  Long getVersion() {
    return version;
  }
}
