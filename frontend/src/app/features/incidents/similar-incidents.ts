import { PercentPipe } from '@angular/common';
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
import { findSimilarIncidents, retrySimilarIncidents } from '../../api/functions';
import { SimilarIncidentResponse, SimilarIncidentsResponse } from '../../api/models';
import { messageOf } from '../../core/api-problem';
import { LoadFailure } from '../../shared/load-failure';
import { reloadWhile } from '../../shared/reload-while';
import { COMPONENTS, SOURCES } from '../../shared/catalogue';

/** A longer solution shows only its start. About a third of those of Kafka are longer. */
const SHORT_SOLUTION = 500;

/** How similar incidents were solved. Only for an AGENT or an ADMIN. */
@Component({
  selector: 'app-similar-incidents',
  imports: [LoadFailure, MatButton, PercentPipe, RouterLink],
  templateUrl: './similar-incidents.html',
  styleUrl: './similar-incidents.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SimilarIncidents {
  private readonly api = inject(Api);

  readonly incidentId = input.required<string>();

  protected readonly similar = resource({
    params: () => ({ id: this.incidentId() }),
    loader: ({ params }) => this.api.invoke(findSimilarIncidents, params),
  });

  protected readonly isSending = signal(false);
  protected readonly failure = signal<string | null>(null);
  /** Ids of the incidents whose long solution is shown in full. */
  private readonly expanded = signal<ReadonlySet<string>>(new Set());

  /** Screen readers announce it when it changes. */
  protected readonly news = computed(() =>
    this.similar.hasValue()
      ? explanationOf(this.similar.value())
      : 'Looking for similar incidents…',
  );

  protected readonly components = COMPONENTS;
  protected readonly sources = SOURCES;

  constructor() {
    reloadWhile(this.similar, ({ status }) => status === 'PREPARING');
  }

  protected isLong(solution: string): boolean {
    return solution.length > SHORT_SOLUTION;
  }

  protected isExpanded(id: string): boolean {
    return this.expanded().has(id);
  }

  protected toggle(id: string): void {
    this.expanded.update((ids) => {
      const changed = new Set(ids);
      if (!changed.delete(id)) {
        changed.add(id);
      }
      return changed;
    });
  }

  /** The whole solution, or its start. The page keeps its spaces, so the template adds none. */
  protected shown({ id, resolution }: SimilarIncidentResponse): string {
    return this.isExpanded(id) ? resolution : startOf(resolution);
  }

  protected async retry(): Promise<void> {
    this.isSending.set(true);
    this.failure.set(null);
    try {
      this.similar.set(await this.api.invoke(retrySimilarIncidents, { id: this.incidentId() }));
    } catch (error) {
      this.failure.set(messageOf(error));
    } finally {
      this.isSending.set(false);
    }
  }
}

/** Cuts between two words, so it never splits a character either. */
function startOf(solution: string): string {
  const start = solution.slice(0, SHORT_SOLUTION);
  return `${start.replace(/\s+\S*$/, '')}…`;
}

function explanationOf({ status, incidents, nothingToCompare }: SimilarIncidentsResponse): string {
  if (status === 'PREPARING') {
    return 'The search is not ready: the text of this incident is being prepared. The similar ones appear here when it is.';
  }
  if (status === 'NOT_PREPARED') {
    return 'The search is not ready: the text of this incident could not be prepared. It needs the local model in Ollama.';
  }
  if (nothingToCompare) {
    return 'There are no other resolved incidents to compare with yet.';
  }
  switch (incidents.length) {
    case 0:
      return 'No similar case was found.';
    case 1:
      return 'One similar case, and how it was solved.';
    default:
      return `${String(incidents.length)} similar cases, the most similar first, and how each one was solved.`;
  }
}
