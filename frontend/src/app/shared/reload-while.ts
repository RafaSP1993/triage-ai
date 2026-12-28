import { effect, ResourceRef } from '@angular/core';

/** How long to wait before asking the server again. */
const WAIT_MS = 3000;

/**
 * Reads the data again every few seconds while the server is still working on it. Stops when that
 * changes or the component is destroyed. Call it from a constructor.
 */
export function reloadWhile<T>(
  data: ResourceRef<T | undefined>,
  isWaiting: (value: T) => boolean,
): void {
  effect((onCleanup) => {
    const value = data.hasValue() ? data.value() : undefined;
    if (value !== undefined && isWaiting(value) && !data.isLoading()) {
      const timer = setTimeout(() => data.reload(), WAIT_MS);
      onCleanup(() => {
        clearTimeout(timer);
      });
    }
  });
}
