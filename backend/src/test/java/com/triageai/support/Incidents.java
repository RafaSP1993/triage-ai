package com.triageai.support;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Writes incidents that the application itself cannot create yet, such as imported ones. */
public final class Incidents {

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
               resolved_at, created_at, updated_at, version)
            values
              (:id, 'KAFKA_JIRA', :title, 'Imported description', 'RESOLVED', 'BUG', 'STREAMS',
               'MAJOR', 'Imported resolution', :date, :date, :date, 0)
            """)
        .param("id", id)
        .param("title", title)
        .param("date", date)
        .update();
    return id;
  }

  /** Fills in the classification, which people cannot do yet. */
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
