package com.triageai.triage;

import com.triageai.incident.IncidentSource;
import com.triageai.incident.MetricsScope;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Measures how the automatic classification is going. Only for AGENT and ADMIN: the caller of this
 * service checks the role.
 */
@Service
public class ClassificationMetricsService {

  private final ClassificationMetricsRepository metrics;

  ClassificationMetricsService(ClassificationMetricsRepository metrics) {
    this.metrics = metrics;
  }

  /**
   * Counts the classifications of the scope and the proposals that agents corrected, by field.
   * Empty if the scope leaves out the incidents of the application, because no model classifies the
   * imported ones.
   */
  @Transactional(readOnly = true)
  public Optional<ClassificationMetricsResponse> measure(MetricsScope scope) {
    return scope.sources().contains(IncidentSource.APPLICATION)
        ? Optional.of(metrics.measure(scope))
        : Optional.empty();
  }
}
