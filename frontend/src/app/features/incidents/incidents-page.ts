import { DatePipe, KeyValuePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  linkedSignal,
  resource,
} from '@angular/core';
import { form, FormField, FormRoot } from '@angular/forms/signals';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { MatPaginator, PageEvent } from '@angular/material/paginator';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { ActivatedRoute, Params, Router, RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { listIncidents } from '../../api/functions';
import {
  IncidentComponent,
  IncidentPriority,
  IncidentSource,
  IncidentStatus,
  IncidentSummaryResponse,
  IncidentType,
} from '../../api/models';
import { AuthStore } from '../../core/auth/auth-store';
import { focusFirstError } from '../../shared/focus-first-error';
import { LoadFailure } from '../../shared/load-failure';
import {
  classificationOf,
  COMPONENTS,
  PRIORITIES,
  SOURCES,
  STATUSES,
  TYPES,
} from '../../shared/catalogue';
import { MAX_SEARCH, textLimit } from './incident-rules';

type QueryParam = string | string[] | undefined;

/** The address can hold any text. Unknown values go to the API, which rejects them by name. */
function valuesOf<T extends string>(value: QueryParam): T[] {
  return (value === undefined ? [] : [value].flat()) as T[];
}

function firstOf(value: QueryParam): string {
  return valuesOf(value)[0] ?? '';
}

/**
 * Lists and filters incidents. The filters and the page live only in the address, so reloading,
 * sharing it and the back button work without any other state.
 */
@Component({
  selector: 'app-incidents-page',
  imports: [
    DatePipe,
    FormField,
    FormRoot,
    KeyValuePipe,
    LoadFailure,
    MatButton,
    MatFormFieldModule,
    MatInput,
    MatPaginator,
    MatSelectModule,
    MatTableModule,
    RouterLink,
  ],
  templateUrl: './incidents-page.html',
  styleUrl: './incidents-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class IncidentsPage {
  private readonly api = inject(Api);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthStore);

  // Bound by the router to the query string.
  readonly status = input([], { transform: valuesOf<IncidentStatus> });
  readonly type = input([], { transform: valuesOf<IncidentType> });
  readonly component = input([], { transform: valuesOf<IncidentComponent> });
  readonly priority = input([], { transform: valuesOf<IncidentPriority> });
  readonly source = input([], { transform: valuesOf<IncidentSource> });
  readonly text = input('', { transform: firstOf });
  readonly page = input(0, { transform: (value: QueryParam) => Number(firstOf(value)) });
  readonly size = input(20, { transform: (value: QueryParam) => Number(firstOf(value) || 20) });

  protected readonly selects = computed(() => [
    { name: 'status', label: 'Status', options: STATUSES, value: this.status() },
    { name: 'type', label: 'Type', options: TYPES, value: this.type() },
    { name: 'component', label: 'Component', options: COMPONENTS, value: this.component() },
    { name: 'priority', label: 'Priority', options: PRIORITIES, value: this.priority() },
    { name: 'source', label: 'Source', options: SOURCES, value: this.source() },
  ]);
  protected readonly isFiltered = computed(
    () => this.text() !== '' || this.selects().some((select) => select.value.length > 0),
  );

  protected readonly columns = ['title', 'status', 'classification', 'source', 'createdAt'];
  protected readonly statusOf = (incident: IncidentSummaryResponse): string =>
    STATUSES[incident.status];
  protected readonly sourceOf = (incident: IncidentSummaryResponse): string =>
    SOURCES[incident.source];
  protected readonly classificationOf = classificationOf;

  protected readonly incidents = resource({
    params: () => ({
      status: this.status(),
      type: this.type(),
      component: this.component(),
      priority: this.priority(),
      source: this.source(),
      text: this.text() || undefined,
      page: this.page(),
      size: this.size(),
    }),
    loader: ({ params }) => this.api.invoke(listIncidents, params),
  });
  /** Keeps the last known total while another page loads, so the paginator does not jump. */
  protected readonly totalItems = linkedSignal<number | undefined, number>({
    source: () => (this.incidents.hasValue() ? this.incidents.value().totalItems : undefined),
    computation: (total, previous) => total ?? previous?.value ?? 0,
  });

  protected readonly searchForm = form(
    linkedSignal(() => ({ text: this.text() })),
    (path) => {
      textLimit(path.text, MAX_SEARCH);
    },
    {
      submission: {
        action: async () => {
          await this.filter('text', this.searchForm().value().text.trim() || null);
        },
        onInvalid: focusFirstError,
      },
    },
  );

  /** Keeps the catalogue in its own order, not in alphabetical order. */
  protected readonly inOrder = (): number => 0;

  /** Changes one filter, keeps the others and returns to the first page. */
  protected async filter(name: string, value: string | string[] | null): Promise<void> {
    await this.goTo({ [name]: value, page: null });
  }

  protected async openPage(event: PageEvent): Promise<void> {
    await this.goTo({ page: event.pageIndex || null, size: event.pageSize });
  }

  private async goTo(queryParams: Params): Promise<void> {
    await this.router.navigate([], {
      relativeTo: this.route,
      queryParams,
      queryParamsHandling: 'merge',
    });
  }
}
