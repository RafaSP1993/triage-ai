package com.triageai.dashboard;

import com.triageai.incident.IncidentMetricsService;
import com.triageai.incident.IncidentSource;
import com.triageai.incident.MetricsScope;
import com.triageai.triage.ClassificationMetricsService;
import java.time.Clock;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Joins the figures of each feature. Only for AGENT and ADMIN: the caller checks the role. */
@Service
public class DashboardService {

  private final IncidentMetricsService incidentMetricsService;
  private final ClassificationMetricsService classificationMetricsService;
  private final Clock clock;

  DashboardService(
      IncidentMetricsService incidentMetricsService,
      ClassificationMetricsService classificationMetricsService,
      Clock clock) {
    this.incidentMetricsService = incidentMetricsService;
    this.classificationMetricsService = classificationMetricsService;
    this.clock = clock;
  }

  /**
   * Measures the incidents of these sources that were created in the period, up to now. All the
   * figures come from the same moment, so they never contradict each other.
   */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public DashboardResponse measure(Set<IncidentSource> sources, DashboardPeriod period) {
    MetricsScope scope = new MetricsScope(sources, period.startingFrom(clock.instant()));
    return DashboardResponse.from(
        incidentMetricsService.measure(scope),
        classificationMetricsService.measure(scope).orElse(null));
  }
}
