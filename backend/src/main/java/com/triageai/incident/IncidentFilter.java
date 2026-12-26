package com.triageai.incident;

import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What to look for in a list. An empty filter accepts everything. Within one filter any value
 * matches; different filters must all match.
 */
public record IncidentFilter(
    List<IncidentStatus> status,
    List<IncidentType> type,
    List<IncidentComponent> component,
    List<IncidentPriority> priority,
    List<IncidentSource> source,
    @Parameter(description = "Words that must all appear in the title or the description")
        @Size(max = IncidentLimits.MAX_SEARCH, message = IncidentLimits.TOO_LONG)
        @Pattern(regexp = IncidentLimits.STORABLE, message = IncidentLimits.NOT_STORABLE)
        String text) {

  public IncidentFilter {
    status = orEmpty(status);
    type = orEmpty(type);
    component = orEmpty(component);
    priority = orEmpty(priority);
    source = orEmpty(source);
    text = text == null ? "" : text;
  }

  private static <T> List<T> orEmpty(@Nullable List<T> values) {
    return values == null ? List.of() : List.copyOf(values);
  }
}
