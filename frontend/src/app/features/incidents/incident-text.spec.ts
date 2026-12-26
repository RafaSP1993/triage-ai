import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { IncidentResponse } from '../../api/models';
import { AGENT, ANA, INCIDENT, problem, signIn, TestApp } from '../../../testing/app';

const URL = '/api/v1/incidents/incident-1';
const CONFLICT = { status: 409, statusText: 'Conflict' };

describe('Reporting and editing an incident', () => {
  let app: TestApp;

  beforeEach(() => {
    sessionStorage.clear();
    signIn(ANA);
  });

  function server(): HttpTestingController {
    return TestBed.inject(HttpTestingController);
  }

  async function openEditor(incident: IncidentResponse): Promise<void> {
    app = await TestApp.open('/incidents/incident-1/edit');
    server().expectOne(URL).flush(incident);
    await app.settled();
  }

  it('AC-002-01: reports an incident and opens it', async () => {
    app = await TestApp.open('/incidents/new');
    await app.type('Title', 'Consumer stops');
    await app.type('Description', 'After a rebalance');
    await app.click('Report');

    const request = server().expectOne('/api/v1/incidents');
    expect(request.request.body).toEqual({
      title: 'Consumer stops',
      description: 'After a rebalance',
    });
    request.flush(INCIDENT);
    await vi.waitFor(() => {
      expect(app.url).toBe('/incidents/incident-1');
    });
  });

  it('explains what is wrong before sending anything', async () => {
    app = await TestApp.open('/incidents/new');
    await app.type('Title', 'a'.repeat(256));
    await app.type('Description', '   ');
    await app.click('Report');

    expect(await app.errorsOf('Title')).toEqual(['Use at most 255 characters.']);
    expect(await app.errorsOf('Description')).toEqual(['Describe the problem.']);
    server().expectNone('/api/v1/incidents');
  });

  it('keeps the text when the report fails', async () => {
    app = await TestApp.open('/incidents/new');
    await app.type('Title', 'Consumer stops');
    await app.type('Description', 'After a rebalance');
    await app.click('Report');
    server()
      .expectOne('/api/v1/incidents')
      .flush(problem(500, 'INTERNAL_ERROR', 'Something went wrong.'), {
        status: 500,
        statusText: 'Server Error',
      });
    await app.settled();

    expect(app.alert()).toBe('Something went wrong.');
    expect(await app.valueOf('Description')).toBe('After a rebalance');
  });

  it('AC-002-06: edits an incident, based on the version that was read', async () => {
    await openEditor(INCIDENT);
    expect(await app.valueOf('Title')).toBe('Consumer stops');

    await app.type('Title', 'Consumer stops often');
    await app.click('Save');

    const request = server().expectOne(URL);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({
      title: 'Consumer stops often',
      description: 'After a rebalance',
      version: 3,
    });
    request.flush({ ...INCIDENT, title: 'Consumer stops often', version: 4 });
    await app.settled();
    expect(app.url).toBe('/incidents/incident-1');
  });

  it('AC-002-11: keeps the text when someone else saved first, and shows their version', async () => {
    await openEditor(INCIDENT);
    await app.type('Title', 'Mine');
    await app.click('Save');
    server()
      .expectOne(URL)
      .flush(problem(409, 'CONCURRENT_CHANGE', 'Someone else changed this.'), CONFLICT);
    await app.settled();
    expect(app.alert()).toBe('Someone else changed this.');

    await app.click('Show the current version');
    server()
      .expectOne(URL)
      .flush({ ...INCIDENT, title: 'Theirs', version: 7 });
    await app.settled();
    expect(app.text()).toContain('Theirs');
    expect(await app.valueOf('Title')).toBe('Mine');

    await app.click('Save');
    expect(server().expectOne(URL).request.body).toMatchObject({ title: 'Mine', version: 7 });
  });

  it('AC-002-07: does not offer the form once the work has started', async () => {
    await openEditor({ ...INCIDENT, status: 'IN_PROGRESS' });

    expect(app.text()).toContain('This incident can no longer be edited.');
    expect(app.text()).not.toContain('Save');
  });

  it('lets an AGENT edit in any status, but not an imported incident', async () => {
    signIn(AGENT);
    await openEditor({ ...INCIDENT, status: 'RESOLVED' });
    expect(app.text()).toContain('Save');

    TestBed.resetTestingModule();
    await openEditor({ ...INCIDENT, source: 'KAFKA_JIRA' });
    expect(app.text()).not.toContain('Save');
  });
});
