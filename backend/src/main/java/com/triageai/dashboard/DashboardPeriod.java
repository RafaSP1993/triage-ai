package com.triageai.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** When the incidents of the dashboard were created. A day is 24 hours. */
@Schema(enumAsRef = true)
public enum DashboardPeriod {
  ALL(null),
  LAST_7_DAYS(Duration.ofDays(7)),
  LAST_30_DAYS(Duration.ofDays(30)),
  LAST_90_DAYS(Duration.ofDays(90));

  private final @Nullable Duration length;

  DashboardPeriod(@Nullable Duration length) {
    this.length = length;
  }

  /** Returns the first moment of the period, or null if it has no beginning. */
  @Nullable Instant startingFrom(Instant now) {
    return length == null ? null : now.minus(length);
  }
}
