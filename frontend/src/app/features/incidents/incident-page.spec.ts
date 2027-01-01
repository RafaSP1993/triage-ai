import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { AccountResponse, IncidentResponse } from '../../api/models';
import {
  AGENT,
  ANA,
  FAILED,
  INCIDENT,
  NO_SUGGESTION,
  NOTHING_SIMILAR,
  problem,
  signIn,
  TestApp,
} from '../../../testing/app';

const URL = '/api/v1/incidents/incident-1';
const RESOLUTION = 'How was it solved?';
const RESOLVED: IncidentResponse = {
  ...INCIDENT,
  status: 'RESOLVED',
  resolution: 'Increase the poll interval',
  resolvedAt: '2026-01-02T10:00:00Z',
};

describe('IncidentPage', () => {
  let app: TestApp;

  beforeEach(() => {
    sessionStorage.clear();
  });

  function server(): HttpTestingController {
    return TestBed.inject(HttpTestingController);
  }

  async function open(account: AccountResponse, incident: IncidentResponse): Promise<void> {
    signIn(account);
    app = await TestApp.open('/incidents/incident-1');
    server().expectOne(URL).flush(incident);
    await app.settled();
    if (account.role === 'AGENT') {
      server().expectOne(`${URL}/similar`).flush(NOTHING_SIMILAR);
      if (incident.source === 'APPLICATION') {
        server().expectOne(`${URL}/suggestion`).flush(NO_SUGGESTION);
      } else {
        server().expectNone(`${URL}/suggestion`);
      }
    }
    if (incident.source === 'APPLICATION') {
      server().expectOne(`${URL}/classification`).flush(FAILED);
      await app.settled();
    } else {
      server().expectNone(`${URL}/classification`);
      await app.settled();
    }
  }

  /** Checks what was sent to the API and answers with the changed incident. */
  async function expectChange(
    path: string,
    body: object,
    changed: IncidentResponse,
  ): Promise<void> {
    const request = server().expectOne(URL + path);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual(body);
    request.flush(changed);
    await app.settled();
  }

  it('AC-000-10: says that it is loading, then that it failed, and can try again', async () => {
    signIn(ANA);
    app = await TestApp.open('/incidents/incident-1');
    expect(app.text()).toContain('Loading the incident');

    server()
      .expectOne(URL)
      .flush(problem(404, 'INCIDENT_NOT_FOUND', 'This incident does not exist.'), {
        status: 404,
        statusText: 'Not Found',
      });
    await app.settled();
    expect(app.alert()).toBe('This incident does not exist.');

    await app.click('Try again');
    server().expectOne(URL).flush(INCIDENT);
    await app.settled();
    expect(app.heading()).toBe('Consumer stops');
  });

  it('AC-000-07: shows HTML as plain text', async () => {
    const html = '<img src="x" onerror="alert(1)">';
    await open(ANA, { ...RESOLVED, title: html, description: html, resolution: html });

    expect(app.heading()).toBe(html);
    expect(app.text().split(html)).toHaveLength(4);
    expect(document.querySelector('main img')).toBeNull();
  });

  it('shows a USER the resolution, and nothing to work with', async () => {
    await open(ANA, RESOLVED);

    expect(app.text()).toContain('Increase the poll interval');
    expect(app.text()).not.toContain('Work on this incident');
    expect(app.text()).not.toContain('Edit');
    expect(app.text()).not.toContain('Reported by');
  });

  it('AC-002-14: shows an AGENT who reported it', async () => {
    await open(AGENT, { ...INCIDENT, reporterEmail: 'ana@example.com' });

    expect(app.text()).toContain('ana@example.com');
  });

  it('AC-002-12: offers no change on an imported incident', async () => {
    await open(AGENT, {
      ...RESOLVED,
      source: 'KAFKA_JIRA',
      type: 'BUG',
      component: 'KRAFT',
      priority: 'MAJOR',
    });

    expect(app.text()).toContain('Bug · KRaft · Major');

    expect(app.text()).toContain('Imported incidents cannot be changed.');
    expect(app.text()).not.toContain('Reopen');
    expect(app.text()).not.toContain('Edit');
  });

  it('AC-003-01: links an imported incident to the original, and only that one', async () => {
    const jiraUrl = 'https://issues.apache.org/jira/browse/KAFKA-1';
    await open(AGENT, { ...RESOLVED, source: 'KAFKA_JIRA', jiraKey: 'KAFKA-1', jiraUrl });

    const link = document.querySelector<HTMLAnchorElement>('dl a');
    expect(link?.href).toBe(jiraUrl);
    expect(link?.textContent).toContain('KAFKA-1 in Jira');
    expect(link?.rel).toContain('noopener');
  });

  it('shows no link to Jira on an incident of the application', async () => {
    await open(AGENT, RESOLVED);

    expect(document.querySelector('dl a')).toBeNull();
  });

  it('starts the work', async () => {
    await open(AGENT, INCIDENT);

    await app.click('Start work');
    await expectChange(
      '/status',
      { status: 'IN_PROGRESS', version: 3 },
      { ...INCIDENT, status: 'IN_PROGRESS', version: 4 },
    );

    expect(app.text()).toContain('The work has started.');
    expect(app.text()).toContain('In progress');
  });

  it('AC-002-08: resolves with a resolution', async () => {
    await open(AGENT, INCIDENT);

    await app.click('Resolve');
    await app.type(RESOLUTION, 'Increase the poll interval');
    await app.click('Mark as resolved');
    await expectChange(
      '/status',
      { status: 'RESOLVED', resolution: 'Increase the poll interval', version: 3 },
      RESOLVED,
    );

    expect(app.text()).toContain('The incident is resolved.');
    expect(app.text()).toContain('Reopen');
  });

  it('AC-002-09: does not resolve without a resolution', async () => {
    await open(AGENT, INCIDENT);

    await app.click('Resolve');
    await app.click('Mark as resolved');

    expect(await app.errorsOf(RESOLUTION)).toEqual(['Say how it was solved.']);
    server().expectNone(`${URL}/status`);
  });

  it('AC-002-10: reopens, and offers the previous resolution when resolving again', async () => {
    await open(AGENT, RESOLVED);

    await app.click('Reopen');
    await expectChange(
      '/status',
      { status: 'IN_PROGRESS', version: 3 },
      { ...RESOLVED, status: 'IN_PROGRESS', resolvedAt: null, version: 4 },
    );
    expect(app.text()).toContain('Previous resolution');

    await app.click('Resolve');
    expect(await app.valueOf(RESOLUTION)).toBe('Increase the poll interval');
  });

  it('AC-002-13: corrects the resolution', async () => {
    await open(AGENT, RESOLVED);

    await app.click('Correct resolution');
    await app.type(RESOLUTION, 'Better');
    await app.click('Save resolution');
    await expectChange(
      '/resolution',
      { resolution: 'Better', version: 3 },
      { ...RESOLVED, resolution: 'Better', version: 4 },
    );

    expect(app.text()).toContain('The resolution is corrected.');
    expect(app.text()).toContain('Better');
  });

  it('AC-002-11: keeps the resolution being written when someone else saved first', async () => {
    await open(AGENT, INCIDENT);
    await app.click('Resolve');
    await app.type(RESOLUTION, 'Mine');
    await app.click('Mark as resolved');
    server()
      .expectOne(`${URL}/status`)
      .flush(problem(409, 'CONCURRENT_CHANGE', 'Someone else changed this.'), {
        status: 409,
        statusText: 'Conflict',
      });
    await app.settled();
    server()
      .expectOne(URL)
      .flush({ ...INCIDENT, title: 'New title', version: 5 });
    await app.settled();

    expect(app.alert()).toContain('Someone else changed this incident first.');
    expect(app.heading()).toBe('New title');
    expect(await app.valueOf(RESOLUTION)).toBe('Mine');

    await app.click('Mark as resolved');
    expect(server().expectOne(`${URL}/status`).request.body).toMatchObject({ version: 5 });
  });
});
