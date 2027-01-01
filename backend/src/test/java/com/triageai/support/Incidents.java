package com.triageai.support;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Writes incidents that people cannot create, such as imported ones. */
public final class Incidents {

  private static final AtomicInteger NEXT_KEY = new AtomicInteger(1);

  private final JdbcClient jdbc;

  public Incidents(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Inserts a resolved incident from Kafka and returns its id. */
  public UUID imported(String title, Instant createdAt) {
    UUID id = UUID.randomUUID();
    OffsetDateTime date = createdAt.atOffset(ZoneOffset.UTC);
    jdbc.sql(
            """
            insert into incident
              (id, source, title, description, status, type, component, priority, resolution,
               resolved_at, created_at, updated_at, jira_key, version)
            values
              (:id, 'KAFKA_JIRA', :title, 'Imported description', 'RESOLVED', 'BUG', 'STREAMS',
               'MAJOR', 'Imported resolution', :date, :date, :date, :jiraKey, 0)
            """)
        .param("id", id)
        .param("title", title)
        .param("date", date)
        .param("jiraKey", "KAFKA-" + NEXT_KEY.getAndIncrement())
        .update();
    return id;
  }

  /** Inserts an open incident of the application, with a reporter of its own. */
  public UUID reported(Instant createdAt) {
    UUID reporter = UUID.randomUUID();
    jdbc.sql(
            """
            insert into app_user (id, email, password_hash, role, created_at, updated_at, version)
            values (:id, :email, 'x', 'USER', now(), now(), 0)
            """)
        .param("id", reporter)
        .param("email", reporter + "@example.com")
        .update();
    UUID id = UUID.randomUUID();
    jdbc.sql(
            """
            insert into incident
              (id, source, reporter_id, title, description, status, created_at, updated_at, version)
            values (:id, 'APPLICATION', :reporter, 'Reported', 'Text', 'OPEN', :date, :date, 0)
            """)
        .param("id", id)
        .param("reporter", reporter)
        .param("date", createdAt.atOffset(ZoneOffset.UTC))
        .update();
    return id;
  }

  /** Changes the status without going through its rules. The date is only for a resolved one. */
  public void changeStatus(UUID id, String status, @Nullable Instant resolvedAt) {
    jdbc.sql(
            """
            update incident set status = :status, resolution = 'Solved', resolved_at = :date
            where id = :id
            """)
        .param("status", status)
        .param(
            "date",
            resolvedAt == null ? null : resolvedAt.atOffset(ZoneOffset.UTC),
            Types.TIMESTAMP_WITH_TIMEZONE)
        .param("id", id)
        .update();
  }

  /** Fills in the classification without going through its rules. */
  public void classify(UUID id, String type, String component, String priority) {
    jdbc.sql(
            """
            update incident set type = :type, component = :component, priority = :priority
            where id = :id
            """)
        .param("type", type)
        .param("component", component)
        .param("priority", priority)
        .param("id", id)
        .update();
  }
}
