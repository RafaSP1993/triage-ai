package com.triageai.triage;

import com.triageai.incident.ImportedIncidentService;
import com.triageai.triage.EmbeddingRepository.Neighbour;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Measures the search of similar incidents with the incidents that Jira links to each other, and
 * with invented ones about other subjects, which should find nothing.
 */
@Service
@Profile(SearchEvaluationCommand.PROFILE)
public class SearchEvaluationService {

  private static final Logger log = LoggerFactory.getLogger(SearchEvaluationService.class);

  private static final String LINKED = "evaluation/linked-incidents.csv";
  private static final String UNRELATED = "evaluation/unrelated-incidents.json";

  private final ImportedIncidentService incidents;
  private final EmbeddingRepository embeddings;
  private final Embedder embedder;
  private final EmbeddingPort model;

  SearchEvaluationService(
      ImportedIncidentService incidents,
      EmbeddingRepository embeddings,
      Embedder embedder,
      EmbeddingPort model) {
    this.incidents = incidents;
    this.embeddings = embeddings;
    this.embedder = embedder;
    this.model = model;
  }

  /**
   * Searches from every imported incident that the active model prepared, among the other ones.
   * Stores nothing, and only sends the invented texts to the model.
   *
   * @return the result, or empty if no linked incidents are prepared
   * @throws ModelFailureException if the model cannot be used
   */
  public Optional<SearchEvaluationReport> evaluate() {
    Map<String, UUID> prepared = preparedByKey();
    List<String[]> pairs = linkedPairs();
    Map<UUID, Set<UUID>> links = new HashMap<>();
    int leftOut = 0;
    for (String[] pair : pairs) {
      UUID first = prepared.get(pair[0]);
      UUID second = prepared.get(pair[1]);
      if (first == null || second == null) {
        leftOut++;
      } else {
        links.computeIfAbsent(first, id -> new HashSet<>()).add(second);
        links.computeIfAbsent(second, id -> new HashSet<>()).add(first);
      }
    }
    if (links.isEmpty()) {
      return Optional.empty();
    }
    log.info("Searching from {} incidents, model {}.", prepared.size(), model.model());
    List<List<Neighbour>> unrelated =
        embedder.vectors(unrelatedTexts()).stream()
            .map(vector ->
                embeddings.nearestImported(vector, model.model(), SimilarIncidentService.LIMIT))
            .toList();
    Map<UUID, List<Neighbour>> results = new HashMap<>();
    for (UUID incidentId : prepared.values()) {
      results.put(
          incidentId,
          embeddings.nearestImported(incidentId, model.model(), SimilarIncidentService.LIMIT));
    }
    return Optional.of(SearchEvaluationReport.from(results, links, leftOut, unrelated));
  }

  private Map<String, UUID> preparedByKey() {
    Map<String, UUID> byKey = new HashMap<>(incidents.idsByJiraKey());
    byKey.values().retainAll(embeddings.hashes(model.model()).keySet());
    return byKey;
  }

  /** After the header, each line has two Jira keys. */
  private static List<String[]> linkedPairs() {
    return read(LINKED).lines().skip(1).map(line -> line.split(",")).toList();
  }

  private static List<String> unrelatedTexts() {
    return JsonMapper.shared()
        .readValue(read(UNRELATED), new TypeReference<List<UnrelatedText>>() {})
        .stream()
        .map(text -> PreparedText.join(text.title(), text.description()))
        .toList();
  }

  private static String read(String file) {
    try {
      return new ClassPathResource(file).getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private record UnrelatedText(String title, String description) {}
}
