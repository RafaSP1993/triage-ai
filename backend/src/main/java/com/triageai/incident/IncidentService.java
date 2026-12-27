package com.triageai.incident;

import com.triageai.shared.paging.PageResponse;
import com.triageai.user.UserService;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reports, finds and changes incidents.
 *
 * <p>For a USER, incidents of other people do not exist: every method answers as if the id were
 * unknown.
 */
@Service
public class IncidentService {

  /** The id breaks ties, so no incident repeats or disappears between two pages. */
  private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

  private final IncidentRepository incidents;
  private final UserService userService;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  IncidentService(
      IncidentRepository incidents,
      UserService userService,
      ApplicationEventPublisher events,
      Clock clock) {
    this.incidents = incidents;
    this.userService = userService;
    this.events = events;
    this.clock = clock;
  }

  /**
   * Creates an incident with the status {@link IncidentStatus#OPEN}, reported by the caller.
   * Publishes {@link IncidentTextChanged}.
   */
  @Transactional
  public IncidentResponse create(Caller caller, String title, String description) {
    IncidentEntity incident =
        incidents.saveAndFlush(
            new IncidentEntity(caller.accountId(), title, description, clock.instant()));
    events.publishEvent(new IncidentTextChanged(incident.getId(), incident.getStatus()));
    return responseFor(caller, incident);
  }

  /**
   * Returns one incident. Only AGENT and ADMIN get the email of its reporter.
   *
   * @throws IncidentNotFoundException if it does not exist or the caller may not see it
   */
  @Transactional(readOnly = true)
  public IncidentResponse getIncident(Caller caller, UUID incidentId) {
    return responseFor(caller, visibleIncident(caller, incidentId));
  }

  /**
   * Returns one page of the incidents that the caller may see and that meet the filter, newest
   * first. The total counts only those.
   *
   * @param page page number, from 0
   */
  @Transactional(readOnly = true)
  public PageResponse<IncidentSummaryResponse> listIncidents(
      Caller caller, IncidentFilter filter, int page, int size) {
    Specification<IncidentEntity> conditions = IncidentSpecifications.matching(filter);
    if (!caller.handlesEveryIncident()) {
      conditions = conditions.and(IncidentSpecifications.reportedBy(caller.accountId()));
    }
    return PageResponse.from(
        incidents
            .findAll(conditions, PageRequest.of(page, size, NEWEST_FIRST))
            .map(IncidentSummaryResponse::from));
  }

  /**
   * Changes the title and the description. A USER can only do it while the incident is {@link
   * IncidentStatus#OPEN}. Publishes {@link IncidentTextChanged} if the text is different, and the
   * answer already shows what its listeners changed.
   *
   * @param version the version that the change is based on
   * @throws IncidentNotFoundException if it does not exist or the caller may not see it
   * @throws ImportedReadOnlyException if it was imported
   * @throws IncidentNotOpenException if the caller is a USER and it is no longer open
   * @throws OptimisticLockingFailureException if someone else changed it after that version
   */
  @Transactional
  public IncidentResponse update(
      Caller caller, UUID incidentId, String title, String description, long version) {
    IncidentEntity incident = visibleIncident(caller, incidentId);
    requireChangeable(incident);
    if (!caller.handlesEveryIncident() && incident.getStatus() != IncidentStatus.OPEN) {
      throw new IncidentNotOpenException();
    }
    requireVersion(incident, version);
    boolean sameText = incident.hasText(title, description);
    incident.edit(title, description, clock.instant());
    incidents.saveAndFlush(incident);
    if (sameText) {
      return responseFor(caller, incident);
    }
    events.publishEvent(new IncidentTextChanged(incidentId, incident.getStatus()));
    return responseFor(caller, visibleIncident(caller, incidentId));
  }

  /**
   * Starts, resolves or reopens an incident. Resolving keeps the moment; reopening forgets it but
   * keeps the resolution. Only for AGENT and ADMIN: the caller of this method checks the role.
   *
   * @param resolution how it was solved; only used, and then required, to resolve it
   * @param version the version that the change is based on
   * @throws IncidentNotFoundException if it does not exist
   * @throws ImportedReadOnlyException if it was imported
   * @throws OptimisticLockingFailureException if someone else changed it after that version
   * @throws InvalidStatusChangeException if the current status does not allow the new one
   */
  @Transactional
  public IncidentResponse changeStatus(
      Caller caller,
      UUID incidentId,
      IncidentStatus status,
      @Nullable String resolution,
      long version) {
    IncidentEntity incident = visibleIncident(caller, incidentId);
    requireChangeable(incident);
    requireVersion(incident, version);
    if (!incident.getStatus().canChangeTo(status)) {
      throw new InvalidStatusChangeException();
    }
    if (status == IncidentStatus.RESOLVED) {
      incident.resolve(resolution, clock.instant());
    } else {
      incident.start(clock.instant());
    }
    return responseFor(caller, incidents.saveAndFlush(incident));
  }

  /**
   * Replaces the resolution without touching the status or the moment it was resolved. Works also
   * on a reopened incident. Only for AGENT and ADMIN: the caller of this method checks the role.
   *
   * @param version the version that the change is based on
   * @throws IncidentNotFoundException if it does not exist
   * @throws ImportedReadOnlyException if it was imported
   * @throws OptimisticLockingFailureException if someone else changed it after that version
   * @throws NoResolutionException if it was never resolved
   */
  @Transactional
  public IncidentResponse correctResolution(
      Caller caller, UUID incidentId, String resolution, long version) {
    IncidentEntity incident = visibleIncident(caller, incidentId);
    requireChangeable(incident);
    requireVersion(incident, version);
    if (incident.getResolution() == null) {
      throw new NoResolutionException();
    }
    incident.correctResolution(resolution, clock.instant());
    return responseFor(caller, incidents.saveAndFlush(incident));
  }

  /**
   * Returns the text of an incident, for the internal work on it. The caller is not a person, so
   * nothing is checked.
   *
   * @throws IncidentNotFoundException if it does not exist
   */
  @Transactional(readOnly = true)
  public IncidentText text(UUID incidentId) {
    return incidents.findText(incidentId).orElseThrow(IncidentNotFoundException::new);
  }

  /** Returns the text of every incident, for the internal work on them, the newest first. */
  @Transactional(readOnly = true)
  public List<IncidentText> texts() {
    return incidents.findTexts();
  }

  /**
   * Returns how each of these incidents was solved, by its id. Leaves out those that do not exist
   * or are not {@link IncidentStatus#RESOLVED}. Only for AGENT and ADMIN: the caller of this method
   * checks the role.
   */
  @Transactional(readOnly = true)
  public Map<UUID, ResolvedIncident> resolvedIncidents(Collection<UUID> incidentIds) {
    return incidents.findByIdInAndStatus(incidentIds, IncidentStatus.RESOLVED).stream()
        .map(ResolvedIncident::from)
        .collect(Collectors.toMap(ResolvedIncident::id, Function.identity()));
  }

  /**
   * Makes every other change of the incident wait until the end of the current transaction.
   *
   * @throws IncidentNotFoundException if it does not exist
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void lock(UUID incidentId) {
    incidents.lock(incidentId).orElseThrow(IncidentNotFoundException::new);
  }

  /**
   * Sets the current type, component and priority of an incident of the application. This is not an
   * edit: the version and the date of the last update stay, so nobody who is editing gets a
   * conflict.
   */
  @Transactional
  public void classify(UUID incidentId, IncidentClassification values) {
    incidents.setClassification(incidentId, values.type(), values.component(), values.priority());
  }

  /** Leaves an incident of the application without type, component and priority. Not an edit. */
  @Transactional
  public void clearClassification(UUID incidentId) {
    incidents.setClassification(incidentId, null, null, null);
  }

  private static void requireChangeable(IncidentEntity incident) {
    if (incident.getSource() != IncidentSource.APPLICATION) {
      throw new ImportedReadOnlyException();
    }
  }

  /** Catches changes saved while a person was editing. JPA catches those of the same instant. */
  private static void requireVersion(IncidentEntity incident, long version) {
    if (incident.getVersion() != version) {
      throw new OptimisticLockingFailureException("The incident has a newer version");
    }
  }

  private IncidentEntity visibleIncident(Caller caller, UUID incidentId) {
    return incidents
        .findById(incidentId)
        .filter(incident ->
            caller.handlesEveryIncident() || caller.accountId().equals(incident.getReporterId()))
        .orElseThrow(IncidentNotFoundException::new);
  }

  private IncidentResponse responseFor(Caller caller, IncidentEntity incident) {
    String reporterEmail =
        Optional.ofNullable(incident.getReporterId())
            .filter(reporterId -> caller.handlesEveryIncident())
            .map(reporterId -> userService.getAccount(reporterId).email())
            .orElse(null);
    return IncidentResponse.from(incident, reporterEmail);
  }
}
