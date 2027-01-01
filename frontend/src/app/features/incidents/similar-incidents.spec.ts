import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';

import { SimilarIncidentResponse, SimilarIncidentsResponse } from '../../api/models';
import {
  AGENT,
  ANA,
  FAILED,
  INCIDENT,
  NO_SUGGESTION,
  problem,
  signIn,
  TestApp,
} from '../../../testing/app';

const URL = '/api/v1/incidents/incident-1';
const PREPARING: SimilarIncidentsResponse = {
  status: 'PREPARING',
  nothingToCompare: false,
  incidents: [],
};
const NOT_PREPARED: SimilarIncidentsResponse = { ...PREPARING, status: 'NOT_PREPARED' };
const IMPORTED: SimilarIncidentResponse = {
  id: 'case-1',
  title: 'Consumer leaves the group',
  source: 'KAFKA_JIRA',
  component: 'CLIENTS',
  similarity: 0.7349,
  resolution: 'Send the heartbeat first',
  jiraKey: 'KAFKA-1',
  jiraUrl: 'https://issues.apache.org/jira/browse/KAFKA-1',
};
const OWN: SimilarIncidentResponse = {
  ...IMPORTED,
  id: 'case-2',
  title: 'Slow consumer',
  source: 'APPLICATION',
  component: null,
  similarity: 0.66,
  resolution: 'Increase the poll interval',
  jiraKey: null,
  jiraUrl: null,
};

function ready(...incidents: SimilarIncidentResponse[]): SimilarIncidentsResponse {
  return { status: 'READY', nothingToCompare: false, incidents };
}

describe('SimilarIncidents', () => {
  let app: TestApp;
  let polls: (() => void)[];

  beforeEach(() => {
    sessionStorage.clear();
    // Only the wait between two questions is replaced: the rest of the page keeps its clock.
    polls = [];
    const realTimeout = globalThis.setTimeout;
    vi.spyOn(globalThis, 'setTimeout').mockImplementation(((run: () => void, ms?: number) => {
      if (ms === 3000) {
        polls.push(run);
        return 0;
      }
      return realTimeout(run, ms);
    }) as typeof setTimeout);
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  function server(): HttpTestingController {
    return TestBed.inject(HttpTestingController);
  }

  async function answer(similar: SimilarIncidentsResponse): Promise<void> {
    server().expectOne(`${URL}/similar`).flush(similar);
    await app.settled();
  }

  async function openPage(): Promise<void> {
    signIn(AGENT);
    app = await TestApp.open('/incidents/incident-1');
    server().expectOne(URL).flush(INCIDENT);
    await app.settled();
    server().expectOne(`${URL}/classification`).flush(FAILED);
    server().expectOne(`${URL}/suggestion`).flush(NO_SUGGESTION);
    await app.settled();
  }

  async function open(similar: SimilarIncidentsResponse): Promise<void> {
    await openPage();
    await answer(similar);
  }

  /** The three seconds pass. */
  async function poll(): Promise<void> {
    polls.pop()?.();
    await app.settled();
  }

  function news(): string | undefined {
    return document.querySelector('app-similar-incidents [role=status]')?.textContent.trim();
  }

  function cases(): string[] {
    return [...document.querySelectorAll('app-similar-incidents li')].map((item) =>
      item.textContent.replace(/\s+/g, ' ').trim(),
    );
  }

  it('AC-005-01: shows each case with its origin, similarity and solution', async () => {
    await open(ready(IMPORTED, OWN));

    expect(news()).toContain('2 similar cases, the most similar first');
    expect(cases()).toHaveLength(2);
    expect(cases()[0]).toContain('Consumer leaves the group');
    expect(cases()[0]).toContain('Similarity 73% · Apache Kafka · Clients');
    expect(cases()[0]).toContain('Send the heartbeat first');
    expect(cases()[1]).toContain('Similarity 66% · TriageAI Increase the poll interval');

    const links = [...document.querySelectorAll<HTMLAnchorElement>('app-similar-incidents a')];
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      '/incidents/case-1',
      IMPORTED.jiraUrl,
      '/incidents/case-2',
    ]);
    expect(links[1]?.rel).toContain('noopener');
  });

  it('AC-000-03: a USER does not see the section, and nothing is asked', async () => {
    signIn(ANA);
    app = await TestApp.open('/incidents/incident-1');
    server().expectOne(URL).flush(INCIDENT);
    await app.settled();

    expect(app.text()).not.toContain('Similar resolved incidents');
    server().expectNone(`${URL}/similar`);
  });

  it('AC-000-07: shows HTML as plain text', async () => {
    const html = '<img src="x" onerror="alert(1)">';
    await open(ready({ ...OWN, title: html, resolution: html }));

    expect(cases()[0]?.split(html)).toHaveLength(3);
    expect(document.querySelector('main img')).toBeNull();
  });

  it('shortens a long solution, and shows all of it when asked', async () => {
    const resolution = `${'word '.repeat(120)}the end`;
    await open(ready({ ...OWN, resolution }));
    const button = (): Element | null =>
      document.querySelector('app-similar-incidents button[aria-expanded]');

    expect(cases()[0]).toContain('word…');
    expect(document.querySelector('app-similar-incidents .text')?.textContent).toMatch(/^word/);
    expect(cases()[0]).not.toContain('the end');
    expect(button()?.getAttribute('aria-expanded')).toBe('false');

    await app.click('Show the whole solution');
    expect(cases()[0]).toContain('the end');
    expect(button()?.getAttribute('aria-expanded')).toBe('true');

    await app.click('Show less');
    expect(cases()[0]).not.toContain('the end');
  });

  it('AC-005-05: says that no similar case was found', async () => {
    await open(ready());

    expect(news()).toBe('No similar case was found.');
    expect(app.text()).not.toContain('docker compose');
  });

  it('AC-005-05: suggests the import when there is nothing to compare with', async () => {
    await open({ ...ready(), nothingToCompare: true });

    expect(news()).toBe('There are no other resolved incidents to compare with yet.');
    expect(app.text()).toContain('docker compose run --rm import');
  });

  it('AC-005-06: asks again while it is being prepared, and stops with the result', async () => {
    await open(PREPARING);
    expect(news()).toContain('The search is not ready: the text of this incident is being');

    await poll();
    await answer(PREPARING);
    await poll();
    await answer(ready(OWN));

    expect(news()).toBe('One similar case, and how it was solved.');
    expect(polls).toHaveLength(0);
  });

  it('AC-000-10: stops asking when the page is left', async () => {
    const clear = vi.spyOn(globalThis, 'clearTimeout');
    await open(PREPARING);
    expect(polls).toHaveLength(1);
    clear.mockClear();

    await TestBed.inject(Router).navigateByUrl('/incidents/new');
    await app.settled();

    expect(clear).toHaveBeenCalledWith(0);
  });

  it('AC-005-06: prepares it again after a failure', async () => {
    await open(NOT_PREPARED);
    expect(news()).toContain('could not be prepared');
    expect(polls).toHaveLength(0);

    await app.click('Prepare again');
    const request = server().expectOne(`${URL}/similar/retry`);
    expect(request.request.method).toBe('POST');
    request.flush(PREPARING);
    await app.settled();
    expect(app.text()).not.toContain('Prepare again');

    await poll();
    await answer(ready(OWN));
    expect(cases()).toHaveLength(1);
  });

  it('says why it could not ask again', async () => {
    await open(NOT_PREPARED);

    await app.click('Prepare again');
    server()
      .expectOne(`${URL}/similar/retry`)
      .flush(problem(403, 'ACCESS_DENIED', 'You may not do this.'), {
        status: 403,
        statusText: 'Forbidden',
      });
    await app.settled();

    expect(app.alert()).toBe('You may not do this.');
    expect(app.text()).toContain('Prepare again');
  });

  it('AC-000-10: says that it is searching, then that it failed, and can try again', async () => {
    await openPage();
    expect(news()).toBe('Looking for similar incidents…');

    server().expectOne(`${URL}/similar`).flush(null, { status: 502, statusText: 'Bad Gateway' });
    await app.settled();
    expect(app.alert()).toContain('The server cannot be reached.');

    await app.click('Try again');
    await answer(ready(OWN));
    expect(cases()).toHaveLength(1);
  });
});
