package com.triageai.triage;

import com.triageai.incident.MetricsScope;
import java.sql.Types;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Compares the proposals of the model with the current values of the incidents. */
@Repository
class ClassificationMetricsRepository {

  private final JdbcClient jdbc;

  ClassificationMetricsRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * An incident that is pending again or failed can keep an older proposal, and one that a person
   * classified by hand can have none. Neither counts as a proposal.
   */
  ClassificationMetricsResponse measure(MetricsScope scope) {
    return jdbc.sql(
            """
            with classified as (
              select c.*, i.type, i.component, i.priority,
                c.status in ('COMPLETED', 'CORRECTED') and c.proposed_at is not null as proposed
              from incident_classification c
              join incident i on i.id = c.incident_id
              where i.source in (:sources)
                and (cast(:createdFrom as timestamptz) is null or i.created_at >= :createdFrom)
            )
            select
              count(*) filter (where status = 'PENDING') as pending,
              count(*) filter (where status = 'FAILED') as failed,
              count(*) filter (where proposed) as proposals,
              count(*) filter (where proposed and type <> proposed_type) as corrected_type,
              count(*) filter (where proposed and component <> proposed_component)
                as corrected_component,
              count(*) filter (where proposed and priority <> proposed_priority)
                as corrected_priority
            from classified
            """)
        .param("sources", scope.sources().stream().map(Enum::name).toList())
        .param(
            "createdFrom",
            scope.createdFrom() == null ? null : scope.createdFrom().atOffset(ZoneOffset.UTC),
            Types.TIMESTAMP_WITH_TIMEZONE)
        .query(ClassificationMetricsResponse.class)
        .single();
  }
}
