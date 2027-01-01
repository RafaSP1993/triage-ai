package com.triageai.triage;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** The suggestions and the status of their last request. */
@Repository
class SuggestionRepository {

  private final JdbcClient jdbc;

  SuggestionRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * Notes the status of a new request, unless another one is being generated. Of two calls at once,
   * only one finds it free.
   *
   * @return whether it was noted
   */
  boolean start(UUID incidentId, SuggestionStatus status, Instant requestedAt) {
    return jdbc.sql(
                """
                insert into incident_suggestion (incident_id, status, requested_at)
                values (:incidentId, :status, :requestedAt)
                on conflict (incident_id) do update
                set status = excluded.status, requested_at = excluded.requested_at
                where incident_suggestion.status <> 'GENERATING'
                """)
            .param("incidentId", incidentId)
            .param("status", status.name())
            .param("requestedAt", requestedAt.atOffset(ZoneOffset.UTC))
            .update()
        == 1;
  }

  /** Ends the request without a suggestion. The earlier one stays. */
  void end(UUID incidentId, SuggestionStatus status) {
    jdbc.sql("update incident_suggestion set status = :status where incident_id = :incidentId")
        .param("status", status.name())
        .param("incidentId", incidentId)
        .update();
  }

  /** Ends the request with a suggestion, in place of the earlier one. */
  @Transactional
  void complete(
      UUID incidentId,
      String textHash,
      SuggestionPort origin,
      List<SuggestedStatement> statements,
      Instant createdAt) {
    jdbc.sql(
            """
            update incident_suggestion
            set status = 'COMPLETED', text_hash = :textHash, provider = :provider, model = :model,
                prompt_version = :promptVersion, created_at = :createdAt
            where incident_id = :incidentId
            """)
        .param("textHash", textHash)
        .param("provider", origin.provider())
        .param("model", origin.model())
        .param("promptVersion", origin.promptVersion())
        .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
        .param("incidentId", incidentId)
        .update();
    jdbc.sql("delete from incident_suggestion_statement where incident_id = :incidentId")
        .param("incidentId", incidentId)
        .update();
    for (int position = 0; position < statements.size(); position++) {
      save(incidentId, position, statements.get(position));
    }
  }

  private void save(UUID incidentId, int position, SuggestedStatement statement) {
    jdbc.sql(
            """
            insert into incident_suggestion_statement (incident_id, position, text)
            values (:incidentId, :position, :text)
            """)
        .param("incidentId", incidentId)
        .param("position", position)
        .param("text", statement.text())
        .update();
    for (UUID caseId : statement.caseIds()) {
      jdbc.sql(
              """
              insert into incident_suggestion_citation (incident_id, position, cited_incident_id)
              values (:incidentId, :position, :caseId)
              """)
          .param("incidentId", incidentId)
          .param("position", position)
          .param("caseId", caseId)
          .update();
    }
  }

  /** Ends as failed what nobody is generating any more, because the application stopped. */
  int failUnfinished() {
    return jdbc.sql("update incident_suggestion set status = 'FAILED' where status = 'GENERATING'")
        .update();
  }

  /** Returns the status of the last request, or {@link SuggestionStatus#NONE} without any. */
  SuggestionStatus status(UUID incidentId) {
    return jdbc.sql("select status from incident_suggestion where incident_id = :incidentId")
        .param("incidentId", incidentId)
        .query(SuggestionStatus.class)
        .optional()
        .orElse(SuggestionStatus.NONE);
  }

  /** Returns the last valid suggestion, with the current titles of its cases. */
  Optional<StoredSuggestion> suggestion(UUID incidentId) {
    return jdbc.sql(
            """
            select text_hash, provider, model, created_at from incident_suggestion
            where incident_id = :incidentId and created_at is not null
            """)
        .param("incidentId", incidentId)
        .query((row, number) ->
            new StoredSuggestion(
                row.getString("text_hash"),
                row.getString("provider"),
                row.getString("model"),
                row.getObject("created_at", OffsetDateTime.class).toInstant(),
                statements(incidentId)))
        .optional();
  }

  private List<SuggestedStatementResponse> statements(UUID incidentId) {
    Map<Integer, SuggestedStatementResponse> statements = new TreeMap<>();
    jdbc.sql(
            """
            select s.position, s.text, i.id, i.title
            from incident_suggestion_statement s
            join incident_suggestion_citation c using (incident_id, position)
            join incident i on i.id = c.cited_incident_id
            where s.incident_id = :incidentId
            order by s.position, i.title, i.id
            """)
        .param("incidentId", incidentId)
        .query((ResultSet row) -> addCitation(statements, row));
    return List.copyOf(statements.values());
  }

  private static void addCitation(
      Map<Integer, SuggestedStatementResponse> statements, ResultSet row) throws SQLException {
    String text = row.getString("text");
    statements
        .computeIfAbsent(
            row.getInt("position"),
            position -> new SuggestedStatementResponse(text, new ArrayList<>()))
        .cases()
        .add(new CitedCaseResponse(row.getObject("id", UUID.class), row.getString("title")));
  }
}
