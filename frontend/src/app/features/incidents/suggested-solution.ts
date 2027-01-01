import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  resource,
  signal,
} from '@angular/core';
import { MatButton } from '@angular/material/button';
import { RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { getSuggestion, requestSuggestion } from '../../api/functions';
import { SuggestionStatus } from '../../api/models';
import { messageOf, problemOf } from '../../core/api-problem';
import { LoadFailure } from '../../shared/load-failure';
import { reloadWhile } from '../../shared/reload-while';

const EXPLANATIONS: Record<SuggestionStatus, string> = {
  NONE: 'A model can suggest a solution from the similar cases.',
  GENERATING:
    'The model is writing a suggestion. It can take a minute, and appears here when it is ready.',
  COMPLETED: 'The suggestion is ready.',
  NOT_ENOUGH_EVIDENCE: 'There is not enough evidence in the similar cases to suggest a solution.',
  NO_VALID_ANSWER:
    'No valid suggestion was produced: the answer of the model did not cite its cases.',
  FAILED: 'The suggestion failed: the model did not answer. You can ask again.',
};

/** A solution written by a model from the similar cases. Only for an AGENT or an ADMIN. */
@Component({
  selector: 'app-suggested-solution',
  imports: [DatePipe, LoadFailure, MatButton, RouterLink],
  templateUrl: './suggested-solution.html',
  styleUrl: './suggested-solution.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SuggestedSolution {
  private readonly api = inject(Api);

  readonly incidentId = input.required<string>();
  /** A resolved incident only shows the suggestion that it already had. */
  readonly isResolved = input.required<boolean>();

  protected readonly state = resource({
    params: () => ({ id: this.incidentId() }),
    loader: ({ params }) => this.api.invoke(getSuggestion, params),
  });

  protected readonly isSending = signal(false);
  protected readonly failure = signal<string | null>(null);

  /** Screen readers announce it when it changes. */
  protected readonly news = computed(() => {
    if (!this.state.hasValue()) {
      return 'Loading the suggestion…';
    }
    const { status } = this.state.value();
    return status === 'NONE' && this.isResolved()
      ? 'This incident is resolved, so no suggestion is offered.'
      : EXPLANATIONS[status];
  });

  constructor() {
    reloadWhile(this.state, ({ status }) => status === 'GENERATING');
  }

  protected async ask(): Promise<void> {
    this.isSending.set(true);
    this.failure.set(null);
    try {
      this.state.set(await this.api.invoke(requestSuggestion, { id: this.incidentId() }));
    } catch (error) {
      this.explain(error);
    } finally {
      this.isSending.set(false);
    }
  }

  private explain(error: unknown): void {
    switch (problemOf(error)?.code) {
      case 'SUGGESTION_IN_PROGRESS':
        // Another agent was faster, and the answer is for both.
        this.state.reload();
        break;
      case 'SEARCH_NOT_READY':
        this.failure.set(
          'The similar cases are not ready yet. Their section says why, and you can ask again when they are.',
        );
        break;
      default:
        this.failure.set(messageOf(error));
    }
  }
}
