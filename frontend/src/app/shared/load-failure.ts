import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { MatButton } from '@angular/material/button';

import { messageOf } from '../core/api-problem';

/** The failed state of a view that loads data, with a way to try again. */
@Component({
  selector: 'app-load-failure',
  imports: [MatButton],
  template: `
    <p class="error" role="alert">{{ message() }}</p>
    <button matButton="outlined" type="button" (click)="retry.emit()">Try again</button>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LoadFailure {
  readonly error = input.required<unknown>();
  readonly retry = output();

  protected readonly message = computed(() => messageOf(this.error()));
}
