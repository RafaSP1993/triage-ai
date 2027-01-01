import { DecimalPipe, KeyValuePipe, PercentPipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  resource,
} from '@angular/core';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { ActivatedRoute, Params, Router, RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { getDashboard } from '../../api/functions';
import { DashboardPeriod, IncidentSource, IncidentStatus } from '../../api/models';
import { COMPONENTS, PRIORITIES, SOURCES, STATUSES } from '../../shared/catalogue';
import { LoadFailure } from '../../shared/load-failure';
import { CountRow, CountTable } from './count-table';
import { durationOf } from './duration';

const PERIODS: Record<DashboardPeriod, string> = {
  ALL: 'Any time',
  LAST_7_DAYS: 'Last 7 days',
  LAST_30_DAYS: 'Last 30 days',
  LAST_90_DAYS: 'Last 90 days',
};

const BOTH = 'BOTH';
const EVERY_SOURCE: IncidentSource[] = ['APPLICATION', 'KAFKA_JIRA'];
const UNRESOLVED: IncidentStatus[] = ['OPEN', 'IN_PROGRESS'];
const NOT_CLASSIFIED = 'Not classified';

/** The address can hold any text. Unknown values go to the API, which rejects them by name. */
function sourcesOf(value: string | string[] | undefined): IncidentSource[] {
  const sources = [value ?? []].flat() as IncidentSource[];
  return sources.length > 0 ? sources : ['APPLICATION'];
}

/**
 * Shows how much work is waiting and how the classification is going. Like the list, it keeps its
 * filters only in the address.
 */
@Component({
  selector: 'app-dashboard-page',
  imports: [
    CountTable,
    DecimalPipe,
    KeyValuePipe,
    LoadFailure,
    MatFormFieldModule,
    MatSelectModule,
    PercentPipe,
    RouterLink,
  ],
  templateUrl: './dashboard-page.html',
  styleUrls: ['./table.scss', './dashboard-page.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DashboardPage {
  private readonly api = inject(Api);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  // Bound by the router to the query string.
  readonly source = input(sourcesOf(undefined), { transform: sourcesOf });
  readonly period = input('ALL', {
    transform: (value: string | string[] | undefined) =>
      ([value].flat()[0] ?? 'ALL') as DashboardPeriod,
  });

  protected readonly sourceOptions = { ...SOURCES, [BOTH]: 'Both' };
  protected readonly periodOptions = PERIODS;
  protected readonly selectedSource = computed(() =>
    EVERY_SOURCE.every((source) => this.source().includes(source)) ? BOTH : this.source()[0],
  );
  protected readonly isDefault = computed(
    () => this.selectedSource() === 'APPLICATION' && this.period() === 'ALL',
  );

  protected readonly dashboard = resource({
    params: () => ({ source: this.source(), period: this.period() }),
    loader: ({ params }) => this.api.invoke(getDashboard, params),
  });
  private readonly figures = computed(() =>
    this.dashboard.hasValue() ? this.dashboard.value() : undefined,
  );

  protected readonly byStatus = computed<CountRow[]>(() =>
    (this.figures()?.byStatus ?? []).map(({ status, count }) => ({
      label: STATUSES[status],
      count,
      filters: this.listFilters({ status }),
    })),
  );
  protected readonly byPriority = computed<CountRow[]>(() =>
    (this.figures()?.unresolvedByPriority ?? []).map(({ priority, count }) => ({
      label: priority ? PRIORITIES[priority] : NOT_CLASSIFIED,
      count,
      filters: priority && this.listFilters({ status: UNRESOLVED, priority }),
    })),
  );
  protected readonly byComponent = computed<CountRow[]>(() =>
    (this.figures()?.unresolvedByComponent ?? []).map(({ component, count }) => ({
      label: component ? COMPONENTS[component] : NOT_CLASSIFIED,
      count,
      filters: component && this.listFilters({ status: UNRESOLVED, component }),
    })),
  );
  protected readonly median = computed(() => {
    const seconds = this.figures()?.medianResolutionSeconds ?? null;
    return seconds === null ? 'no data' : durationOf(seconds);
  });
  protected readonly corrections = computed(() => {
    const classification = this.figures()?.classification;
    return classification
      ? [
          { field: 'Type', corrected: classification.correctedType },
          { field: 'Component', corrected: classification.correctedComponent },
          { field: 'Priority', corrected: classification.correctedPriority },
        ]
      : [];
  });

  /** Keeps the options in their own order, not in alphabetical order. */
  protected readonly inOrder = (): number => 0;

  protected async chooseSource(source: string): Promise<void> {
    await this.goTo({
      source: source === BOTH ? EVERY_SOURCE : source === 'APPLICATION' ? null : source,
    });
  }

  protected async choosePeriod(period: DashboardPeriod): Promise<void> {
    await this.goTo({ period: period === 'ALL' ? null : period });
  }

  /** The list has no filter by date, so with a period it would show other incidents. */
  private listFilters(filters: Params): Params | null {
    return this.period() === 'ALL' ? { ...filters, source: this.source() } : null;
  }

  private async goTo(queryParams: Params): Promise<void> {
    await this.router.navigate([], {
      relativeTo: this.route,
      queryParams,
      queryParamsHandling: 'merge',
    });
  }
}
