package com.triageai.incident;

import java.sql.Types;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Counts incidents. Uses SQL because JPA has no median. */
@Repository
class IncidentMetricsRepository {

  private static final String IN_SCOPE =
      """
      source in (:sources)
      and (cast(:createdFrom as timestamptz) is null or created_at >= :createdFrom)
      """;

  private final JdbcClient jdbc;

  IncidentMetricsRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Returns how many incidents share the same three values. Leaves out the groups with none. */
  List<Group> groups(MetricsScope scope) {
    return inScope(
            """
            select status, priority, component, count(*) as count from incident
            where %s
            group by status, priority, component
            """,
            scope)
        .query(Group.class)
        .list();
  }

  /**
   * Returns the median time from the creation to the resolution of the resolved incidents, in
   * seconds, or empty if there are none.
   */
  Optional<Double> medianResolutionSeconds(MetricsScope scope) {
    return inScope(
            """
            select percentile_cont(0.5)
              within group (order by extract(epoch from resolved_at - created_at))
            from incident
            where status = 'RESOLVED' and %s
            """,
            scope)
        .query((row, number) -> Optional.ofNullable(row.getObject(1, Double.class)))
        .single();
  }

  private JdbcClient.StatementSpec inScope(String sql, MetricsScope scope) {
    return jdbc.sql(sql.formatted(IN_SCOPE))
        .param("sources", scope.sources().stream().map(Enum::name).toList())
        .param(
            "createdFrom",
            scope.createdFrom() == null ? null : scope.createdFrom().atOffset(ZoneOffset.UTC),
            Types.TIMESTAMP_WITH_TIMEZONE);
  }

  /** Incidents with the same values. Without priority or component if they are not classified. */
  record Group(
      IncidentStatus status,
      @Nullable IncidentPriority priority,
      @Nullable IncidentComponent component,
      long count) {}
}
