import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  linkedSignal,
  resource,
  signal,
} from '@angular/core';
import { MatButton } from '@angular/material/button';
import { Router, RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { getIncident, updateIncident } from '../../api/functions';
import { IncidentResponse } from '../../api/models';
import { messageOf, problemOf } from '../../core/api-problem';
import { AuthStore } from '../../core/auth/auth-store';
import { LoadFailure } from '../../shared/load-failure';
import { IncidentForm, IncidentText } from './incident-form';
import { canEdit } from './incident-rules';

@Component({
  selector: 'app-edit-page',
  imports: [IncidentForm, LoadFailure, MatButton, RouterLink],
  templateUrl: './edit-page.html',
  styleUrl: './incident-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EditPage {
  private readonly api = inject(Api);
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  /** From the address. */
  readonly id = input.required<string>();

  /** The incident as it was when the page opened. The form starts from it. */
  protected readonly incident = resource({
    params: () => ({ id: this.id() }),
    loader: ({ params }) => this.api.invoke(getIncident, params),
  });
  protected readonly link = computed(() => `/incidents/${this.id()}`);

  /** The version that the next save replaces. */
  private readonly version = linkedSignal(() =>
    this.incident.hasValue() ? this.incident.value().version : 0,
  );
  protected readonly isOutdated = signal(false);
  protected readonly current = signal<IncidentResponse | null>(null);
  protected readonly failure = signal<string | null>(null);

  protected isEditable(incident: IncidentResponse): boolean {
    return canEdit(incident, this.auth.handlesIncidents());
  }

  protected readonly save = async (text: IncidentText): Promise<void> => {
    const { id } = this;
    try {
      const body = { ...text, version: this.version() };
      await this.api.invoke(updateIncident, { id: id(), body });
    } catch (error) {
      this.isOutdated.set(problemOf(error)?.code === 'CONCURRENT_CHANGE');
      throw error;
    }
    await this.router.navigateByUrl(this.link());
  };

  /** Shows what the other person saved beside the form. Saving again then replaces it knowingly. */
  protected async showCurrent(): Promise<void> {
    this.failure.set(null);
    try {
      const current = await this.api.invoke(getIncident, { id: this.id() });
      this.current.set(current);
      this.version.set(current.version);
      this.isOutdated.set(false);
    } catch (error) {
      this.failure.set(messageOf(error));
    }
  }
}
