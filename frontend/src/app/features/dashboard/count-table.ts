import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { Params, RouterLink } from '@angular/router';

export interface CountRow {
  label: string;
  count: number;
  /** The filters of the list that show the same incidents, or null if the list has none. */
  filters: Params | null;
}

/** A bar chart that is also a table, so each value can be read as text. */
@Component({
  selector: 'app-count-table',
  imports: [DecimalPipe, RouterLink],
  template: `
    <table>
      <caption>
        <h2>{{ title() }}</h2>
      </caption>
      <thead>
        <tr>
          <th scope="col">{{ category() }}</th>
          <th scope="col">Incidents</th>
        </tr>
      </thead>
      <tbody>
        @for (row of rows(); track row.label) {
          <tr>
            <th scope="row">{{ row.label }}</th>
            <td>
              <span class="value">
                @if (row.filters && row.count > 0) {
                  <a
                    routerLink="/incidents"
                    [queryParams]="row.filters"
                    [attr.aria-label]="(row.count | number) + ' incidents, ' + row.label"
                    >{{ row.count | number }}</a
                  >
                } @else {
                  {{ row.count | number }}
                }
              </span>
              <span class="track" aria-hidden="true">
                <span class="bar" [style.width.%]="(100 * row.count) / largest()"></span>
              </span>
            </td>
          </tr>
        }
      </tbody>
    </table>
  `,
  styleUrls: ['./table.scss', './count-table.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CountTable {
  readonly title = input.required<string>();
  /** What each row is, for example a status. */
  readonly category = input.required<string>();
  readonly rows = input.required<CountRow[]>();

  /** The longest bar fills its space. At least 1, so a table of zeros has no bars. */
  protected readonly largest = computed(() => Math.max(1, ...this.rows().map((row) => row.count)));
}
