package com.triageai.triage;

import com.triageai.incident.IncidentSource;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The vectors. Uses SQL because JPA has no type for them. */
@Repository
class EmbeddingRepository {

  /** The cosine distance goes from 0, the same direction, to 2. The id breaks ties. */
  private static final String NEAREST =
      """
      select e.incident_id, 1 - (e.embedding <=> target.embedding) as similarity
      from (%s) target
      join incident_embedding e on e.model = :model
      join incident i on i.id = e.incident_id and i.status = 'RESOLVED'
      where e.incident_id is distinct from target.incident_id and i.source in (:sources)
      order by e.embedding <=> target.embedding, e.incident_id
      limit :limit
      """;

  private static final String NEAREST_TO_INCIDENT =
      NEAREST.formatted(
          """
          select incident_id, embedding from incident_embedding
          where incident_id = :incidentId and model = :model
          """);

  private static final String NEAREST_TO_VECTOR =
      NEAREST.formatted(
          "select cast(null as uuid) as incident_id, cast(:vector as vector) as embedding");

  private static final List<String> IMPORTED = List.of(IncidentSource.KAFKA_JIRA.name());
  private static final List<String> EVERY_SOURCE =
      Arrays.stream(IncidentSource.values()).map(Enum::name).toList();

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

  /** Returns the hash of the text of one incident that the model has prepared, if it has. */
  Optional<String> hash(UUID incidentId, String model) {
    return jdbc.sql(
            """
            select text_hash from incident_embedding
            where incident_id = :incidentId and model = :model
            """)
        .param("incidentId", incidentId)
        .param("model", model)
        .query(String.class)
        .optional();
  }

  /** Returns the incidents of the application without a vector of the model, the oldest first. */
  List<UUID> missing(String model) {
    return jdbc.sql(
            """
            select i.id from incident i
            where i.source = 'APPLICATION' and not exists (
              select 1 from incident_embedding e where e.incident_id = i.id and e.model = :model)
            order by i.created_at, i.id
            """)
        .param("model", model)
        .query(UUID.class)
        .list();
  }

  /**
   * Returns the resolved incidents most similar to another one, the best first. Compares only the
   * vectors of the model. Empty if the incident has none.
   */
  List<Neighbour> nearest(UUID incidentId, String model, int limit) {
    return nearest(incidentId, model, limit, EVERY_SOURCE);
  }

  /** The same, but only among the imported ones, so an evaluation always gives the same result. */
  List<Neighbour> nearestImported(UUID incidentId, String model, int limit) {
    return nearest(incidentId, model, limit, IMPORTED);
  }

  private List<Neighbour> nearest(UUID incidentId, String model, int limit, List<String> sources) {
    return jdbc.sql(NEAREST_TO_INCIDENT)
        .param("incidentId", incidentId)
        .param("model", model)
        .param("sources", sources)
        .param("limit", limit)
        .query(Neighbour.class)
        .list();
  }

  /** The same for a text that is not an incident, by its vector. */
  List<Neighbour> nearestImported(float[] vector, String model, int limit) {
    return jdbc.sql(NEAREST_TO_VECTOR)
        .param("vector", Arrays.toString(vector))
        .param("model", model)
        .param("sources", IMPORTED)
        .param("limit", limit)
        .query(Neighbour.class)
        .list();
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

  void delete(UUID incidentId) {
    jdbc.sql("delete from incident_embedding where incident_id = :incidentId")
        .param("incidentId", incidentId)
        .update();
  }

  /** An incident and its similarity: 1 is the same text. */
  record Neighbour(UUID incidentId, double similarity) {}
}
