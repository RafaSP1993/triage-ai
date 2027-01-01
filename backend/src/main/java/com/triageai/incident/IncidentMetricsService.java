package com.triageai.incident;

import com.triageai.incident.IncidentMetricsRepository.Group;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Measures the incidents of everyone. Only for AGENT and ADMIN: the caller of this service checks
 * the role.
 */
@Service
public class IncidentMetricsService {

  private final IncidentMetricsRepository metrics;

  IncidentMetricsService(IncidentMetricsRepository metrics) {
    this.metrics = metrics;
  }

  /**
   * Counts the incidents of the scope. Each list has every value in the order of the catalogue,
   * also those with no incidents; priorities and components end with the incidents not classified.
   * The median only uses incidents that are resolved now, and is null if there are none.
   */
  @Transactional(readOnly = true)
  public IncidentMetrics measure(MetricsScope scope) {
    List<Group> all = metrics.groups(scope);
    List<Group> unresolved =
        all.stream().filter(group -> group.status() != IncidentStatus.RESOLVED).toList();
    return new IncidentMetrics(
        Arrays.stream(IncidentStatus.values())
            .map(status ->
                new StatusCountResponse(status, sum(all, group -> group.status() == status)))
            .toList(),
        withNull(IncidentPriority.values())
            .map(priority ->
                new PriorityCountResponse(
                    priority, sum(unresolved, group -> group.priority() == priority)))
            .toList(),
        withNull(IncidentComponent.values())
            .map(component ->
                new ComponentCountResponse(
                    component, sum(unresolved, group -> group.component() == component)))
            .toList(),
        metrics.medianResolutionSeconds(scope).map(Math::round).orElse(null));
  }

  private static <T> Stream<T> withNull(T[] values) {
    return Stream.concat(Arrays.stream(values), Stream.of((T) null));
  }

  private static long sum(List<Group> groups, Predicate<Group> condition) {
    return groups.stream().filter(condition).mapToLong(Group::count).sum();
  }
}
