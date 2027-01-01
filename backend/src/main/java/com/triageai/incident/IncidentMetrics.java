package com.triageai.incident;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** The figures of a group of incidents. The lists have every value, also those with zero. */
public record IncidentMetrics(
    List<StatusCountResponse> byStatus,
    List<PriorityCountResponse> unresolvedByPriority,
    List<ComponentCountResponse> unresolvedByComponent,
    @Nullable Long medianResolutionSeconds) {}
