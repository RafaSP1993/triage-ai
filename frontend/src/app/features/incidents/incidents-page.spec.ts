import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatPaginatorHarness } from '@angular/material/paginator/testing';
import { MatSelectHarness } from '@angular/material/select/testing';
import { Router } from '@angular/router';

import { IncidentSummaryResponse } from '../../api/models';
import { AGENT, ANA, INCIDENT, problem, signIn, TestApp } from '../../../testing/app';

describe('IncidentsPage', () => {
  let app: TestApp;

  beforeEach(() => {
    sessionStorage.clear();
    signIn(AGENT);
  });

  /** Returns the only pending request, and checks its query. */
  function listRequest(query = 'page=0&size=20'): TestRequest {
    return TestBed.inject(HttpTestingController).expectOne(`/api/v1/incidents?${query}`);
  }

  async function answer(
    request: TestRequest,
    items: IncidentSummaryResponse[],
    totalItems = items.length,
  ): Promise<void> {
    request.flush({ items, page: 0, size: 20, totalItems });
    await app.settled();
  }

  async function select(label: string): Promise<MatSelectHarness> {
    const field = await app.harness.getAllHarnesses(
      MatSelectHarness.with({ ancestor: '.filters' }),
    );
    const labels = ['Status', 'Type', 'Component', 'Priority', 'Source'];
    const harness = field[labels.indexOf(label)];
    if (!harness) {
      throw new Error(`There is no filter ${label}`);
    }
    return harness;
  }

  it('AC-000-10: says that it is loading, then lists the incidents', async () => {
    app = await TestApp.open('/incidents');
    expect(app.text()).toContain('Loading incidents');

    await answer(listRequest(), [
      INCIDENT,
      { ...INCIDENT, id: 'other', type: 'BUG', component: 'KRAFT', priority: 'MAJOR' },
    ]);

    expect(app.text()).not.toContain('Loading');
    expect(app.text()).toContain('Consumer stops');
    expect(app.text()).toContain('Not classified');
    expect(app.text()).toContain('Bug · KRaft · Major');
  });

  it('AC-000-10: says that it failed and can try again', async () => {
    app = await TestApp.open('/incidents');
    listRequest().flush(problem(500, 'INTERNAL_ERROR', 'Something went wrong.'), {
      status: 500,
      statusText: 'Server Error',
    });
    await app.settled();
    expect(app.alert()).toBe('Something went wrong.');

    await app.click('Try again');
    await answer(listRequest(), [INCIDENT]);

    expect(app.text()).toContain('Consumer stops');
  });

  it('AC-000-10: says that there are no incidents yet', async () => {
    signIn(ANA);
    app = await TestApp.open('/incidents');
    await answer(listRequest(), []);

    expect(app.text()).toContain('You have no incidents yet.');
    expect(app.text()).not.toContain('Clear filters');
  });

  it('AC-002-05: applies the filters of the address and shows them', async () => {
    app = await TestApp.open(
      '/incidents?status=OPEN&status=IN_PROGRESS&component=KRAFT&text=null%20pointer&page=2&size=50',
    );
    await answer(
      listRequest(
        'status=OPEN&status=IN_PROGRESS&component=KRAFT&text=null%20pointer&page=2&size=50',
      ),
      [INCIDENT],
      101,
    );

    expect(await (await select('Status')).getValueText()).toBe('Open, In progress');
    expect(await (await select('Component')).getValueText()).toBe('KRaft');
    expect(await app.valueOf('Words in the title or description')).toBe('null pointer');
  });

  it('AC-002-04, AC-002-05: a new filter keeps the others and returns to the first page', async () => {
    app = await TestApp.open('/incidents?status=OPEN&page=2');
    await answer(listRequest('status=OPEN&page=2&size=20'), [INCIDENT], 41);

    const type = await select('Type');
    await type.open();
    await app.act(() => type.clickOptions({ text: 'Bug' }));

    expect(app.url).toBe('/incidents?status=OPEN&type=BUG');
    await answer(listRequest('status=OPEN&type=BUG&page=0&size=20'), [INCIDENT]);
  });

  it('AC-002-04: searches words', async () => {
    app = await TestApp.open('/incidents?page=1');
    await answer(listRequest('page=1&size=20'), [INCIDENT], 21);

    await app.type('Words in the title or description', '  rebalance ');
    await app.click('Search');

    expect(app.url).toBe('/incidents?text=rebalance');
    await answer(listRequest('text=rebalance&page=0&size=20'), [INCIDENT]);
  });

  it('does not search a text over the limit', async () => {
    app = await TestApp.open('/incidents');
    await answer(listRequest(), [INCIDENT]);

    await app.type('Words in the title or description', 'a'.repeat(201));
    await app.click('Search');

    expect(app.url).toBe('/incidents');
    expect(await app.errorsOf('Words in the title or description')).toEqual([
      'Use at most 200 characters.',
    ]);
  });

  it('offers to clear the filters when nothing matches', async () => {
    app = await TestApp.open('/incidents?type=BUG');
    await answer(listRequest('type=BUG&page=0&size=20'), []);
    expect(app.text()).toContain('No incident matches these filters.');
    expect(app.text()).toContain('Clear filters');

    await TestBed.inject(Router).navigateByUrl('/incidents');
    await app.settled();
    await answer(listRequest(), [INCIDENT]);

    expect(app.text()).not.toContain('Clear filters');
    expect(await (await select('Type')).getValueText()).toBe('');
  });

  it('shows the error of an unknown value in the address, and a way out', async () => {
    app = await TestApp.open('/incidents?status=CLOSED');
    listRequest('status=CLOSED&page=0&size=20').flush(
      {
        ...problem(400, 'VALIDATION_ERROR', 'Some fields are not valid.'),
        errors: [{ field: 'status', message: 'is not an accepted value' }],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await app.settled();

    expect(app.alert()).toBe('Some fields are not valid. (status is not an accepted value)');
    expect(app.text()).toContain('Clear filters');
  });

  it('keeps the page in the address', async () => {
    app = await TestApp.open('/incidents');
    await answer(listRequest(), [INCIDENT], 21);

    const paginator = await app.harness.getHarness(MatPaginatorHarness);
    await app.act(() => paginator.goToNextPage());

    expect(app.url).toBe('/incidents?page=1&size=20');
    await answer(listRequest('page=1&size=20'), [INCIDENT], 21);
  });
});
