package com.triageai.triage;

import static org.assertj.core.api.Assertions.assertThat;

import com.triageai.incident.IncidentClassification;
import com.triageai.incident.IncidentComponent;
import com.triageai.incident.IncidentPriority;
import com.triageai.incident.IncidentType;
import com.triageai.triage.EvaluationReport.Accuracy;
import com.triageai.triage.EvaluationReport.Result;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EvaluationReportTest {

  @Test
  @DisplayName("AC-004-11: compares each field with Jira and with the most common value")
  void comparesEachField() {
    var bug = values(IncidentType.BUG, IncidentPriority.MAJOR);
    var minorBug = values(IncidentType.BUG, IncidentPriority.MINOR);
    var task = values(IncidentType.TASK, IncidentPriority.MAJOR);

    var report =
        EvaluationReport.from(
            List.of(
                result(bug, bug, 1),
                result(bug, minorBug, 9),
                result(bug, task, 2),
                new Result(task, Optional.empty(), Duration.ofSeconds(3))));

    assertThat(report.incidents()).isEqualTo(4);
    assertThat(report.type()).isEqualTo(new Accuracy(50, "BUG", 75));
    assertThat(report.component()).isEqualTo(new Accuracy(75, "TOOLS", 100));
    assertThat(report.priority()).isEqualTo(new Accuracy(50, "MAJOR", 100));
    assertThat(report.invalid()).isEqualTo(1);
    assertThat(report.medianTime()).isEqualTo(Duration.ofSeconds(3));
  }

  private static Result result(
      IncidentClassification expected, IncidentClassification proposed, int seconds) {
    return new Result(expected, Optional.of(proposed), Duration.ofSeconds(seconds));
  }

  private static IncidentClassification values(IncidentType type, IncidentPriority priority) {
    return new IncidentClassification(type, IncidentComponent.TOOLS, priority);
  }
}
