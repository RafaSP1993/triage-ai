package com.triageai.triage;

import com.triageai.triage.ModelFailureException.Kind;
import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;

/** Repeats a call to a model while its failure looks temporary. */
final class Attempts {

  private Attempts() {}

  /**
   * Returns the first answer. There are as many new attempts as delays.
   *
   * @throws ModelFailureException the last failure, or the first one that is not temporary
   */
  static <T> T insist(List<Duration> retryDelays, Supplier<T> call) {
    Iterator<Duration> delays = retryDelays.iterator();
    while (true) {
      try {
        return call.get();
      } catch (ModelFailureException e) {
        if (e.kind() != Kind.UNAVAILABLE || !delays.hasNext()) {
          throw e;
        }
        pause(delays.next());
      }
    }
  }

  private static void pause(Duration delay) {
    try {
      Thread.sleep(delay);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ModelFailureException(Kind.INTERRUPTED);
    }
  }
}
