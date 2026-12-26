package com.triageai.triage;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The vectors. Uses SQL because JPA has no type for them. */
@Repository
class EmbeddingRepository {

  private final JdbcClient jdbc;

  EmbeddingRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** Returns, by incident, the hash of the text that the model has already prepared. */
  Map<UUID, String> hashes(String model) {
    return jdbc
        .sql("select incident_id, text_hash from incident_embedding where model = :model")
        .param("model", model)
        .query((row, number) ->
            Map.entry(row.getObject("incident_id", UUID.class), row.getString("text_hash")))
        .stream()
        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
  }

  /** Stores the vector of an incident in place of the one it had. */
  void save(UUID incidentId, String model, String textHash, float[] embedding, Instant createdAt) {
    jdbc.sql(
            """
            insert into incident_embedding (incident_id, model, text_hash, embedding, created_at)
            values (:incidentId, :model, :textHash, cast(:embedding as vector), :createdAt)
            on conflict (incident_id) do update
            set model = excluded.model, text_hash = excluded.text_hash,
                embedding = excluded.embedding, created_at = excluded.created_at
            """)
        .param("incidentId", incidentId)
        .param("model", model)
        .param("textHash", textHash)
        .param("embedding", Arrays.toString(embedding))
        .param("createdAt", createdAt.atOffset(ZoneOffset.UTC))
        .update();
  }
}
