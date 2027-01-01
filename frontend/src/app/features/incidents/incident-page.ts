import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, input, resource } from '@angular/core';
import { MatButton } from '@angular/material/button';
import { RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { getIncident } from '../../api/functions';
import { AuthStore } from '../../core/auth/auth-store';
import { LoadFailure } from '../../shared/load-failure';
import { classificationOf, SOURCES, STATUSES } from './catalogue';
import { IncidentClassification } from './incident-classification';
import { canEdit } from './incident-rules';
import { IncidentWork } from './incident-work';
import { SimilarIncidents } from './similar-incidents';
import { SuggestedSolution } from './suggested-solution';

@Component({
  selector: 'app-incident-page',
  imports: [
    DatePipe,
    IncidentClassification,
    IncidentWork,
    LoadFailure,
    MatButton,
    RouterLink,
    SimilarIncidents,
    SuggestedSolution,
  ],
  templateUrl: './incident-page.html',
  styleUrl: './incident-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class IncidentPage {
  private readonly api = inject(Api);
  protected readonly auth = inject(AuthStore);

  /** From the address. */
  readonly id = input.required<string>();

  protected readonly incident = resource({
    params: () => ({ id: this.id() }),
    loader: ({ params }) => this.api.invoke(getIncident, params),
  });

  protected readonly statuses = STATUSES;
  protected readonly sources = SOURCES;
  protected readonly classificationOf = classificationOf;
  protected readonly canEdit = canEdit;
}
