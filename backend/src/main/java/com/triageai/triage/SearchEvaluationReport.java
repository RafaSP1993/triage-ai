package com.triageai.triage;

import com.triageai.triage.EmbeddingRepository.Neighbour;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * How good the search is with each threshold. The percentages go from 0 to 100.
 *
 * @param incidents how many were compared with the rest
 * @param linkedIncidents how many of them have a link in Jira to another one
 * @param linksLeftOut pairs with an incident that was not imported
 * @param recall percentage of the linked incidents that find a linked one, without a threshold
 * @param rows one for each threshold, from the lowest
 * @param chosenThreshold the lowest one with which no unrelated text finds anything, if any
 */
public record SearchEvaluationReport(
    int incidents,
    int linkedIncidents,
    int linksLeftOut,
    int unrelatedTexts,
    double recall,
    List<Row> rows,
    OptionalDouble chosenThreshold) {

  private static final int LOWEST = 50;
  private static final int HIGHEST = 80;
  private static final int STEP = 5;
  private static final double WHOLE = 100;

  /**
   * Compares the results with what is known.
   *
   * @param results what each incident finds without a threshold
   * @param links the incidents that Jira links to each one
   * @param unrelated what each text about another subject finds without a threshold
   */
  static SearchEvaluationReport from(
      Map<UUID, List<Neighbour>> results,
      Map<UUID, Set<UUID>> links,
      int linksLeftOut,
      List<List<Neighbour>> unrelated) {
    List<Row> rows =
        IntStream.iterate(LOWEST, percent -> percent <= HIGHEST, percent -> percent + STEP)
            .mapToDouble(percent -> percent / WHOLE)
            .mapToObj(threshold ->
                new Row(
                    threshold,
                    recall(results, links, threshold),
                    (int) unrelated.stream().filter(found -> reach(found, threshold) > 0).count(),
                    withCases(results, threshold, 1),
                    withCases(results, threshold, 2),
                    withCases(results, threshold, 3)))
            .toList();
    return new SearchEvaluationReport(
        results.size(),
        links.size(),
        linksLeftOut,
        unrelated.size(),
        recall(results, links, -1),
        rows,
        rows.stream()
            .filter(row -> row.unrelatedWithResults() == 0)
            .mapToDouble(Row::threshold)
            .findFirst());
  }

  private static double recall(
      Map<UUID, List<Neighbour>> results, Map<UUID, Set<UUID>> links, double threshold) {
    long found =
        links.entrySet().stream()
            .filter(linked ->
                results.get(linked.getKey()).stream()
                    .anyMatch(neighbour ->
                        neighbour.similarity() >= threshold
                            && linked.getValue().contains(neighbour.incidentId())))
            .count();
    return WHOLE * found / links.size();
  }

  private static double withCases(Map<UUID, List<Neighbour>> results, double threshold, int cases) {
    long enough =
        results.values().stream().filter(found -> reach(found, threshold) >= cases).count();
    return WHOLE * enough / results.size();
  }

  private static long reach(List<Neighbour> found, double threshold) {
    return found.stream().filter(neighbour -> neighbour.similarity() >= threshold).count();
  }

  /**
   * The search with one threshold.
   *
   * @param unrelatedWithResults how many texts about another subject find something
   * @param withOneCase percentage of the incidents that find one or more, and so on
   */
  public record Row(
      double threshold,
      double recall,
      int unrelatedWithResults,
      double withOneCase,
      double withTwoCases,
      double withThreeCases) {}
}
