import { ChangeDetectionStrategy, Component, input, linkedSignal, signal } from '@angular/core';
import { form, FormField, FormRoot } from '@angular/forms/signals';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { RouterLink } from '@angular/router';

import { messageOf } from '../../core/api-problem';
import { focusFirstError } from '../../shared/focus-first-error';
import { MAX_LONG_TEXT, MAX_TITLE, requiredText } from './incident-rules';

export interface IncidentText {
  readonly title: string;
  readonly description: string;
}

/** The title and description, to report an incident or to edit one. */
@Component({
  selector: 'app-incident-form',
  imports: [FormField, FormRoot, MatButton, MatFormFieldModule, MatInput, RouterLink],
  template: `
    <form [formRoot]="textForm">
      <mat-form-field>
        <mat-label>Title</mat-label>
        <input matInput autocomplete="off" [formField]="textForm.title" />
        @for (error of textForm.title().errors(); track error.kind) {
          <mat-error>{{ error.message }}</mat-error>
        }
      </mat-form-field>
      <mat-form-field>
        <mat-label>Description</mat-label>
        <textarea matInput rows="12" [formField]="textForm.description"></textarea>
        @for (error of textForm.description().errors(); track error.kind) {
          <mat-error>{{ error.message }}</mat-error>
        }
      </mat-form-field>
      @if (failure(); as message) {
        <p class="error" role="alert">{{ message }}</p>
      }
      <ng-content />
      <div class="actions">
        <button matButton="filled" type="submit" [disabled]="textForm().submitting()">
          {{ submitLabel() }}
        </button>
        <a matButton [routerLink]="cancelLink()">Cancel</a>
      </div>
    </form>
  `,
  styles: `
    form {
      display: flex;
      flex-direction: column;
      gap: 0.75rem;
    }

    .actions {
      display: flex;
      gap: 0.5rem;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class IncidentForm {
  readonly initial = input<IncidentText>({ title: '', description: '' });
  readonly submitLabel = input.required<string>();
  readonly cancelLink = input.required<string>();
  /** Sends the text. If it fails, the form shows why and keeps what was typed. */
  readonly save = input.required<(text: IncidentText) => Promise<unknown>>();

  protected readonly failure = signal<string | null>(null);
  protected readonly textForm = form(
    // Only these two: the initial value can be a whole incident.
    linkedSignal(() => ({
      title: this.initial().title,
      description: this.initial().description,
    })),
    (path) => {
      requiredText(path.title, MAX_TITLE, 'Enter a title.');
      requiredText(path.description, MAX_LONG_TEXT, 'Describe the problem.');
    },
    { submission: { action: () => this.submit(), onInvalid: focusFirstError } },
  );

  private async submit(): Promise<undefined> {
    this.failure.set(null);
    try {
      await this.save()(this.textForm().value());
    } catch (error) {
      this.failure.set(messageOf(error));
    }
  }
}
