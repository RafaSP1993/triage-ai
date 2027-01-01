package com.triageai.incident;

import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Which incidents a metric counts.
 *
 * @param createdFrom the first moment of creation that counts, or null to count all of them
 */
public record MetricsScope(Set<IncidentSource> sources, @Nullable Instant createdFrom) {

  public MetricsScope {
    sources = Set.copyOf(sources);
  }
}
