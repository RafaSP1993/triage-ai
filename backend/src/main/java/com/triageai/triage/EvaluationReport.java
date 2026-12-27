package com.triageai.triage;

import com.triageai.incident.IncidentClassification;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * How often a model gives the same values as Jira.
 *
 * @param invalid how many answers were not valid. They count as wrong.
 * @param medianTime half of the incidents took less
 */
public record EvaluationReport(
    int incidents,
    Accuracy type,
    Accuracy component,
    Accuracy priority,
    int invalid,
    Duration medianTime) {

  static EvaluationReport from(List<Result> results) {
    return new EvaluationReport(
        results.size(),
        accuracy(results, values -> values.type().name()),
        accuracy(results, values -> values.component().name()),
        accuracy(results, values -> values.priority().name()),
        (int) results.stream().filter(result -> result.proposed().isEmpty()).count(),
        results.stream().map(Result::time).sorted().toList().get(results.size() / 2));
  }

  private static Accuracy accuracy(
      List<Result> results, Function<IncidentClassification, String> field) {
    long right =
        results.stream()
            .filter(result ->
                result
                    .proposed()
                    .map(field)
                    .filter(field.apply(result.expected())::equals)
                    .isPresent())
            .count();
    Map.Entry<String, Long> mostCommon =
        results.stream()
            .collect(
                Collectors.groupingBy(
                    result -> field.apply(result.expected()), Collectors.counting()))
            .entrySet()
            .stream()
            .max(Map.Entry.comparingByValue())
            .orElseThrow();
    return new Accuracy(
        percentage(right, results.size()),
        mostCommon.getKey(),
        percentage(mostCommon.getValue(), results.size()));
  }

  private static double percentage(long part, int total) {
    return 100.0 * part / total;
  }

  /**
   * One of the three fields.
   *
   * @param model percentage that the model got right
   * @param mostCommon the most common value in Jira
   * @param baseline percentage that would be right by always answering the most common value
   */
  public record Accuracy(double model, String mostCommon, double baseline) {}

  /** One incident. The proposal is empty if the answer was not valid. */
  record Result(
      IncidentClassification expected, Optional<IncidentClassification> proposed, Duration time) {}
}
