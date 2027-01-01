package com.triageai.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.triageai.incident.IncidentMetrics;
import com.triageai.incident.IncidentMetricsService;
import com.triageai.incident.IncidentSource;
import com.triageai.incident.MetricsScope;
import com.triageai.triage.ClassificationMetricsService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

  private static final Instant NOW = Instant.parse("2026-04-01T10:00:00Z");

  @Mock private IncidentMetricsService incidentMetricsService;
  @Mock private ClassificationMetricsService classificationMetricsService;

  @ParameterizedTest
  @CsvSource({
    "ALL, ",
    "LAST_7_DAYS, 2026-03-25T10:00:00Z",
    "LAST_30_DAYS, 2026-03-02T10:00:00Z",
    "LAST_90_DAYS, 2026-01-01T10:00:00Z"
  })
  @DisplayName("AC-007-03: every metric uses the same first moment")
  void everyMetricUsesTheSamePeriod(DashboardPeriod period, Instant createdFrom) {
    given(incidentMetricsService.measure(any()))
        .willReturn(new IncidentMetrics(List.of(), List.of(), List.of(), null));
    given(classificationMetricsService.measure(any())).willReturn(Optional.empty());
    var service =
        new DashboardService(
            incidentMetricsService, classificationMetricsService, Clock.fixed(NOW, ZoneOffset.UTC));
    var scope = new MetricsScope(Set.of(IncidentSource.KAFKA_JIRA), createdFrom);

    DashboardResponse response = service.measure(Set.of(IncidentSource.KAFKA_JIRA), period);

    verify(incidentMetricsService).measure(scope);
    verify(classificationMetricsService).measure(scope);
    assertThat(response.classification()).isNull();
  }
}
