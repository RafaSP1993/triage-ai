package com.triageai.incident;

import com.triageai.shared.paging.PageResponse;
import com.triageai.user.UserService;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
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
  private final Clock clock;

  IncidentService(IncidentRepository incidents, UserService userService, Clock clock) {
    this.incidents = incidents;
    this.userService = userService;
    this.clock = clock;
  }

  /** Creates an incident with the status {@link IncidentStatus#OPEN}, reported by the caller. */
  @Transactional
  public IncidentResponse create(Caller caller, String title, String description) {
    var incident = new IncidentEntity(caller.accountId(), title, description, clock.instant());
    return responseFor(caller, incidents.saveAndFlush(incident));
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
