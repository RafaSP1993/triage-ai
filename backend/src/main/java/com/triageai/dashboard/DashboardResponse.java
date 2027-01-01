package com.triageai.dashboard;

import com.triageai.incident.ComponentCountResponse;
import com.triageai.incident.IncidentMetrics;
import com.triageai.incident.PriorityCountResponse;
import com.triageai.incident.StatusCountResponse;
import com.triageai.triage.ClassificationMetricsResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Every figure of the dashboard. The lists have every value, also those with zero. */
public record DashboardResponse(
    List<StatusCountResponse> byStatus,
    List<PriorityCountResponse> unresolvedByPriority,
    List<ComponentCountResponse> unresolvedByComponent,
    @Schema(
            nullable = true,
            description = "From creation to resolution. Null if no incident is resolved")
        @Nullable Long medianResolutionSeconds,
    @Schema(
            nullable = true,
            description = "Only of the application. Null if the sources leave it out")
        @Nullable ClassificationMetricsResponse classification) {

  static DashboardResponse from(
      IncidentMetrics incidents, @Nullable ClassificationMetricsResponse classification) {
    return new DashboardResponse(
        incidents.byStatus(),
        incidents.unresolvedByPriority(),
        incidents.unresolvedByComponent(),
        incidents.medianResolutionSeconds(),
        classification);
  }
}
