package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.triage.EmbeddingRepository.Neighbour;
import com.triageai.triage.SearchEvaluationReport.Row;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SearchEvaluationReportTest {

  private static final UUID A = UUID.randomUUID();
  private static final UUID B = UUID.randomUUID();
  private static final UUID C = UUID.randomUUID();
  private static final UUID D = UUID.randomUUID();

  /** A and B are linked and only A finds the other one. */
  private static final Map<UUID, List<Neighbour>> RESULTS =
      Map.of(
          A, List.of(near(C, 0.9), near(B, 0.7), near(D, 0.6)),
          B, List.of(near(C, 0.72), near(D, 0.4)),
          C, List.of(near(A, 0.9)),
          D, List.of());

  private static final Map<UUID, Set<UUID>> LINKS = Map.of(A, Set.of(B), B, Set.of(A));

  @Test
  @DisplayName("AC-005-09: recall and cases with each threshold")
  void measuresEachThreshold() {
    var report = SearchEvaluationReport.from(RESULTS, LINKS, 3, List.of(List.of(near(A, 0.6))));

    assertThat(report.incidents()).isEqualTo(4);
    assertThat(report.linkedIncidents()).isEqualTo(2);
    assertThat(report.linksLeftOut()).isEqualTo(3);
    assertThat(report.unrelatedTexts()).isEqualTo(1);
    assertThat(report.recall()).isEqualTo(50);
    assertThat(report.rows())
        .extracting(Row::threshold)
        .containsExactly(0.5, 0.55, 0.6, 0.65, 0.7, 0.75, 0.8);
    // Exactly on the threshold counts, as in the search.
    assertThat(report.rows().get(2)).isEqualTo(new Row(0.6, 50, 1, 75, 25, 25));
    assertThat(report.rows().get(4)).isEqualTo(new Row(0.7, 50, 0, 75, 25, 0));
    assertThat(report.rows().get(5)).isEqualTo(new Row(0.75, 0, 0, 50, 0, 0));
  }

  @Test
  @DisplayName("AC-005-09: chooses the lowest threshold that no unrelated text reaches")
  void choosesTheLowestThreshold() {
    assertThat(chosenWith(List.of(near(A, 0.6)), List.of(near(A, 0.3)))).hasValue(0.65);
    assertThat(chosenWith(List.of())).hasValue(0.5);
    assertThat(chosenWith(List.of(near(A, 0.85)))).isEmpty();
  }

  @SafeVarargs
  private static OptionalDouble chosenWith(List<Neighbour>... unrelated) {
    return SearchEvaluationReport.from(RESULTS, LINKS, 0, List.of(unrelated)).chosenThreshold();
  }

  private static Neighbour near(UUID id, double similarity) {
    return new Neighbour(id, similarity);
  }
}
