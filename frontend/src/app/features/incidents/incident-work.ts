import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  inject,
  Injector,
  input,
  output,
  signal,
} from '@angular/core';
import { form, FormField, FormRoot } from '@angular/forms/signals';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';

import { Api } from '../../api/api';
import { changeStatus, correctResolution } from '../../api/functions';
import { IncidentResponse } from '../../api/models';
import { messageOf, problemOf } from '../../core/api-problem';
import { focusFirstError } from '../../shared/focus-first-error';
import { MAX_LONG_TEXT, requiredText } from './incident-rules';

type Writing = 'resolve' | 'correct';

/** What an AGENT or an ADMIN can do with an incident: start, resolve, reopen and correct it. */
@Component({
  selector: 'app-incident-work',
  imports: [FormField, FormRoot, MatButton, MatFormFieldModule, MatInput],
  templateUrl: './incident-work.html',
  styleUrl: './incident-work.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class IncidentWork {
  private readonly api = inject(Api);
  private readonly injector = inject(Injector);

  readonly incident = input.required<IncidentResponse>();
  /** The incident after a change. */
  readonly changed = output<IncidentResponse>();
  /** Someone else changed the incident first, so it has to be read again. */
  readonly outdated = output();

  protected readonly writing = signal<Writing | null>(null);
  protected readonly isSaving = signal(false);
  protected readonly confirmation = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);

  private readonly model = signal({ resolution: '' });
  protected readonly resolutionForm = form(
    this.model,
    (path) => {
      requiredText(path.resolution, MAX_LONG_TEXT, 'Say how it was solved.');
    },
    { submission: { action: () => this.saveResolution(), onInvalid: focusFirstError } },
  );

  protected write(writing: Writing): void {
    this.resolutionForm().reset({ resolution: this.incident().resolution ?? '' });
    this.confirmation.set(null);
    this.failure.set(null);
    this.writing.set(writing);
    afterNextRender(
      () => {
        this.resolutionForm.resolution().focusBoundControl();
      },
      { injector: this.injector },
    );
  }

  protected cancel(): void {
    this.failure.set(null);
    this.writing.set(null);
  }

  /** Starts the work or reopens the incident. */
  protected async start(): Promise<void> {
    const { id, version, status } = this.incident();
    await this.send(
      () => this.api.invoke(changeStatus, { id, body: { status: 'IN_PROGRESS', version } }),
      status === 'RESOLVED' ? 'The incident is open again.' : 'The work has started.',
    );
  }

  private async saveResolution(): Promise<undefined> {
    const { id, version } = this.incident();
    const { resolution } = this.model();
    if (this.writing() === 'resolve') {
      const body = { status: 'RESOLVED', resolution, version } as const;
      await this.send(
        () => this.api.invoke(changeStatus, { id, body }),
        'The incident is resolved.',
      );
    } else {
      const body = { resolution, version };
      await this.send(
        () => this.api.invoke(correctResolution, { id, body }),
        'The resolution is corrected.',
      );
    }
  }

  /** On failure, the resolution being written stays in the form. */
  private async send(call: () => Promise<IncidentResponse>, done: string): Promise<void> {
    this.isSaving.set(true);
    this.confirmation.set(null);
    this.failure.set(null);
    try {
      this.changed.emit(await call());
      this.writing.set(null);
      this.confirmation.set(done);
    } catch (error) {
      if (problemOf(error)?.code === 'CONCURRENT_CHANGE') {
        this.failure.set(
          'Someone else changed this incident first. This page now shows the current version: check it and try again.',
        );
        this.outdated.emit();
      } else {
        this.failure.set(messageOf(error));
      }
    } finally {
      this.isSaving.set(false);
    }
  }
}
