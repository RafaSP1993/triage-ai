import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router } from '@angular/router';

import { Api } from '../../api/api';
import { createIncident } from '../../api/functions';
import { IncidentForm, IncidentText } from './incident-form';

@Component({
  selector: 'app-report-page',
  imports: [IncidentForm],
  template: `
    <h1>Report an incident</h1>
    <app-incident-form submitLabel="Report" cancelLink="/incidents" [save]="report" />
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportPage {
  private readonly api = inject(Api);
  private readonly router = inject(Router);

  protected readonly report = async (body: IncidentText): Promise<void> => {
    const incident = await this.api.invoke(createIncident, { body });
    await this.router.navigate(['/incidents', incident.id]);
  };
}
