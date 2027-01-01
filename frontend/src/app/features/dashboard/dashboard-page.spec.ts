import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatSelectHarness } from '@angular/material/select/testing';

import { DashboardResponse } from '../../api/models';
import { AGENT, ANA, problem, signIn, TestApp } from '../../../testing/app';

const FIGURES: DashboardResponse = {
  byStatus: [
    { status: 'OPEN', count: 4 },
    { status: 'IN_PROGRESS', count: 0 },
    { status: 'RESOLVED', count: 1200 },
  ],
  unresolvedByPriority: [
    { priority: 'MAJOR', count: 3 },
    { priority: null, count: 1 },
  ],
  unresolvedByComponent: [
    { component: 'KRAFT', count: 2 },
    { component: null, count: 2 },
  ],
  medianResolutionSeconds: 3 * 86_400 + 4 * 3600,
  classification: {
    pending: 6,
    failed: 7,
    proposals: 10,
    correctedType: 0,
    correctedComponent: 0,
    correctedPriority: 2,
  },
};

describe('DashboardPage', () => {
  let app: TestApp;

  beforeEach(() => {
    sessionStorage.clear();
    signIn(AGENT);
  });

  function request(query = 'source=APPLICATION&period=ALL'): TestRequest {
    return TestBed.inject(HttpTestingController).expectOne(`/api/v1/dashboard?${query}`);
  }

  async function show(
    address: string,
    query: string,
    figures: DashboardResponse = FIGURES,
  ): Promise<void> {
    app = await TestApp.open(address);
    request(query).flush(figures);
    await app.settled();
  }

  function main(): HTMLElement {
    const element = document.querySelector('main');
    if (!element) {
      throw new Error('There is no main');
    }
    return element;
  }

  /** Returns the rows of a table, found by its name, as a screen reader would read them. */
  function rowsOf(name: string): string[] {
    const table = [...main().querySelectorAll('table')].find(
      (candidate) =>
        (candidate.getAttribute('aria-label') ?? candidate.caption?.textContent.trim()) === name,
    );
    return [...(table?.tBodies[0]?.rows ?? [])].map((row) =>
      [...row.cells].map((cell) => cell.textContent.trim().replace(/\s+/g, ' ')).join(': '),
    );
  }

  function links(): Record<string, string | null> {
    return Object.fromEntries(
      [...main().querySelectorAll('table a')].map((link) => [
        link.getAttribute('aria-label') ?? '',
        link.getAttribute('href'),
      ]),
    );
  }

  async function choose(label: string, option: string): Promise<void> {
    const selects = await app.harness.getAllHarnesses(
      MatSelectHarness.with({ ancestor: '.filters' }),
    );
    const select = selects[['Source', 'Created'].indexOf(label)];
    if (!select) {
      throw new Error(`There is no filter ${label}`);
    }
    await select.open();
    await app.act(() => select.clickOptions({ text: option }));
  }

  it('AC-007-01, AC-007-08: shows every value as the text of a named table', async () => {
    await show('/dashboard', 'source=APPLICATION&period=ALL');

    expect(rowsOf('Incidents by status')).toEqual(['Open: 4', 'In progress: 0', 'Resolved: 1,200']);
    expect(rowsOf('Unresolved by priority')).toEqual(['Major: 3', 'Not classified: 1']);
    expect(rowsOf('Unresolved by component')).toEqual(['KRaft: 2', 'Not classified: 2']);
    expect(app.text()).toContain('3 days 4 hours');
    expect(app.text()).toContain('Pending6');
    expect(app.text()).toContain('Failed7');
  });

  it('AC-007-08: hides the bars from screen readers, because they repeat the value', async () => {
    await show('/dashboard', 'source=APPLICATION&period=ALL');

    const bars = [...main().querySelectorAll<HTMLElement>('.bar')];
    expect(bars.slice(0, 3).map((bar) => Math.round(parseFloat(bar.style.width)))).toEqual([
      0, 0, 100,
    ]);
    expect(bars.every((bar) => bar.closest('[aria-hidden=true]') !== null)).toBe(true);
  });

  it('AC-007-05: shows the correction rate of each field', async () => {
    await show('/dashboard', 'source=APPLICATION&period=ALL');

    expect(rowsOf('Proposals corrected by agents')).toEqual([
      'Type: 0% (0 of 10)',
      'Component: 0% (0 of 10)',
      'Priority: 20% (2 of 10)',
    ]);
  });

  it('AC-007-06: each count opens the list with its filters', async () => {
    await show('/dashboard', 'source=APPLICATION&period=ALL');

    // Neither a zero nor the not classified, which the list cannot filter.
    expect(links()).toEqual({
      '4 incidents, Open': '/incidents?status=OPEN&source=APPLICATION',
      '1,200 incidents, Resolved': '/incidents?status=RESOLVED&source=APPLICATION',
      '3 incidents, Major':
        '/incidents?status=OPEN&status=IN_PROGRESS&priority=MAJOR&source=APPLICATION',
      '2 incidents, KRaft':
        '/incidents?status=OPEN&status=IN_PROGRESS&component=KRAFT&source=APPLICATION',
    });
  });

  it('AC-007-02: switches to both sources', async () => {
    await show('/dashboard', 'source=APPLICATION&period=ALL');

    await choose('Source', 'Both');

    expect(app.url).toBe('/dashboard?source=APPLICATION&source=KAFKA_JIRA');
    request('source=APPLICATION&source=KAFKA_JIRA&period=ALL').flush(FIGURES);
    await app.settled();
    expect(links()['4 incidents, Open']).toBe(
      '/incidents?status=OPEN&source=APPLICATION&source=KAFKA_JIRA',
    );
  });

  it('AC-007-03: with a date range no count is a link, and the page says why', async () => {
    await show('/dashboard?source=KAFKA_JIRA', 'source=KAFKA_JIRA&period=ALL');

    await choose('Created', 'Last 30 days');

    expect(app.url).toBe('/dashboard?source=KAFKA_JIRA&period=LAST_30_DAYS');
    request('source=KAFKA_JIRA&period=LAST_30_DAYS').flush(FIGURES);
    await app.settled();
    expect(links()).toEqual({});
    expect(app.text()).toContain('the list has no filter by date');

    await choose('Created', 'Any time');
    expect(app.url).toBe('/dashboard?source=KAFKA_JIRA');
  });

  it('says that there is no data instead of showing zero', async () => {
    await show('/dashboard', 'source=APPLICATION&period=ALL', {
      ...FIGURES,
      medianResolutionSeconds: null,
      classification: {
        pending: 0,
        failed: 0,
        proposals: 0,
        correctedType: 0,
        correctedComponent: 0,
        correctedPriority: 0,
      },
    });

    expect(app.text()).toContain('Median time to resolutionno data');
    expect(rowsOf('Proposals corrected by agents')).toEqual([
      'Type: no data',
      'Component: no data',
      'Priority: no data',
    ]);
  });

  it('says that imported incidents have no classification to measure', async () => {
    await show('/dashboard?source=KAFKA_JIRA', 'source=KAFKA_JIRA&period=ALL', {
      ...FIGURES,
      classification: null,
    });

    expect(app.text()).toContain('Automatic classificationno data');
    expect(app.text()).not.toContain('Pending');
  });

  it('AC-000-10: says that it is loading, and that it failed and can try again', async () => {
    app = await TestApp.open('/dashboard');
    expect(app.text()).toContain('Loading the dashboard');

    request().flush(problem(500, 'INTERNAL_ERROR', 'Something went wrong.'), {
      status: 500,
      statusText: 'Server Error',
    });
    await app.settled();
    expect(app.alert()).toBe('Something went wrong.');
    expect(app.text()).not.toContain('Show the default view');

    await app.click('Try again');
    request().flush(FIGURES);
    await app.settled();
    expect(app.text()).toContain('3 days 4 hours');
  });

  it('shows the error of an unknown value in the address, and a way out', async () => {
    app = await TestApp.open('/dashboard?period=YESTERDAY');
    request('source=APPLICATION&period=YESTERDAY').flush(
      problem(400, 'VALIDATION_ERROR', 'Some fields are not valid.'),
      { status: 400, statusText: 'Bad Request' },
    );
    await app.settled();

    expect(app.alert()).toBe('Some fields are not valid.');
    expect(app.text()).toContain('Show the default view');
  });

  it('AC-007-07: sends a USER to the incidents', async () => {
    signIn(ANA);
    app = await TestApp.open('/dashboard');

    expect(app.url).toBe('/incidents');
  });
});
