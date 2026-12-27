import { DatePipe, KeyValuePipe } from '@angular/common';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  Injector,
  input,
  resource,
  signal,
} from '@angular/core';
import { form, FormField, FormRoot, required } from '@angular/forms/signals';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';

import { Api } from '../../api/api';
import { correctClassification, getClassification, retryClassification } from '../../api/functions';
import {
  ClassificationResponse,
  ClassificationStatus,
  IncidentComponent,
  IncidentPriority,
  IncidentType,
} from '../../api/models';
import { messageOf, problemOf } from '../../core/api-problem';
import { focusFirstError } from '../../shared/focus-first-error';
import { LoadFailure } from '../../shared/load-failure';
import { classificationOf, COMPONENTS, PRIORITIES, TYPES } from './catalogue';

/** How long to wait before asking again whether the model has answered. */
const POLLING_MS = 3000;

const EXPLANATIONS: Record<ClassificationStatus, string> = {
  PENDING: 'The model is classifying this incident. The result appears here when it is ready.',
  COMPLETED: 'Classified automatically.',
  FAILED: 'The automatic classification failed.',
  CORRECTED: 'Classified by an agent.',
};

interface Choice {
  type: IncidentType | null;
  component: IncidentComponent | null;
  priority: IncidentPriority | null;
}

/** The classification of an incident. An AGENT or an ADMIN can also correct it or ask again. */
@Component({
  selector: 'app-incident-classification',
  imports: [
    DatePipe,
    FormField,
    FormRoot,
    KeyValuePipe,
    LoadFailure,
    MatButton,
    MatFormFieldModule,
    MatSelectModule,
  ],
  templateUrl: './incident-classification.html',
  styleUrl: './incident-classification.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class IncidentClassification {
  private readonly api = inject(Api);
  private readonly injector = inject(Injector);

  readonly incidentId = input.required<string>();
  /** Whether the user is an AGENT or an ADMIN. */
  readonly canCorrect = input.required<boolean>();

  protected readonly classification = resource({
    params: () => ({ id: this.incidentId() }),
    loader: ({ params }) => this.api.invoke(getClassification, params),
  });

  protected readonly isChoosing = signal(false);
  protected readonly isSaving = signal(false);
  protected readonly failure = signal<string | null>(null);
  private readonly isSaved = signal(false);

  /** Screen readers announce it when it changes. */
  protected readonly news = computed(() => {
    if (this.isSaved()) {
      return 'The classification is saved.';
    }
    return this.classification.hasValue()
      ? EXPLANATIONS[this.classification.value().status]
      : 'Loading the classification…';
  });

  protected readonly types = TYPES;
  protected readonly components = COMPONENTS;
  protected readonly priorities = PRIORITIES;
  protected readonly classificationOf = classificationOf;
  protected readonly inOrder = (): number => 0;

  /** The version that the choice is based on. */
  private readonly version = signal(0);
  private readonly choice = signal<Choice>({ type: null, component: null, priority: null });
  protected readonly choiceForm = form(
    this.choice,
    (path) => {
      required(path.type, { message: 'Choose a type.' });
      required(path.component, { message: 'Choose a component.' });
      required(path.priority, { message: 'Choose a priority.' });
    },
    { submission: { action: () => this.save(), onInvalid: focusFirstError } },
  );

  constructor() {
    effect((onCleanup) => {
      if (
        this.classification.hasValue() &&
        this.classification.value().status === 'PENDING' &&
        !this.classification.isLoading()
      ) {
        const timer = setTimeout(() => this.classification.reload(), POLLING_MS);
        onCleanup(() => {
          clearTimeout(timer);
        });
      }
    });
  }

  protected choose({ type, component, priority, version }: ClassificationResponse): void {
    this.choiceForm().reset({ type, component, priority });
    this.version.set(version);
    this.isSaved.set(false);
    this.failure.set(null);
    this.isChoosing.set(true);
    afterNextRender(
      () => {
        this.choiceForm.type().focusBoundControl();
      },
      { injector: this.injector },
    );
  }

  protected cancel(): void {
    this.failure.set(null);
    this.isChoosing.set(false);
  }

  protected async retry(): Promise<void> {
    await this.send(
      () => this.api.invoke(retryClassification, { id: this.incidentId() }),
      'CLASSIFICATION_NOT_FAILED',
      'Someone else was faster. This page now shows the current classification.',
    );
  }

  private async save(): Promise<undefined> {
    const { type, component, priority } = this.choice();
    if (type === null || component === null || priority === null) {
      return;
    }
    const body = { type, component, priority, version: this.version() };
    const saved = await this.send(
      () => this.api.invoke(correctClassification, { id: this.incidentId(), body }),
      'CONCURRENT_CHANGE',
      'The classification changed while you were choosing. This page now shows the current one: check it and save again.',
    );
    if (saved) {
      this.isChoosing.set(false);
      this.isSaved.set(true);
    }
  }

  /**
   * On failure, what the agent chose stays in the form.
   *
   * @param conflict code of the error that means that this page was out of date
   * @returns whether it worked
   */
  private async send(
    call: () => Promise<ClassificationResponse>,
    conflict: string,
    explanation: string,
  ): Promise<boolean> {
    this.isSaving.set(true);
    this.isSaved.set(false);
    this.failure.set(null);
    try {
      this.classification.set(await call());
      return true;
    } catch (error) {
      const isOutdated = problemOf(error)?.code === conflict;
      this.failure.set(isOutdated ? explanation : messageOf(error));
      if (isOutdated) {
        await this.readAgain();
      }
      return false;
    } finally {
      this.isSaving.set(false);
    }
  }

  private async readAgain(): Promise<void> {
    try {
      const current = await this.api.invoke(getClassification, { id: this.incidentId() });
      this.classification.set(current);
      this.version.set(current.version);
    } catch (error) {
      this.failure.set(messageOf(error));
    }
  }
}
