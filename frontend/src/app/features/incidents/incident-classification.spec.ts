import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatFormFieldHarness } from '@angular/material/form-field/testing';
import { MatSelectHarness } from '@angular/material/select/testing';
import { Router } from '@angular/router';

import { AccountResponse, ClassificationResponse } from '../../api/models';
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
const PENDING: ClassificationResponse = { ...FAILED, status: 'PENDING', version: 0 };
const COMPLETED: ClassificationResponse = {
  status: 'COMPLETED',
  type: 'BUG',
  component: 'STREAMS',
  priority: 'MAJOR',
  proposal: {
    type: 'BUG',
    component: 'STREAMS',
    priority: 'MAJOR',
    provider: 'ollama',
    model: 'granite4.2:3b',
    promptVersion: 'v1',
    createdAt: '2026-01-01T10:00:00Z',
  },
  version: 1,
};
const CONFLICT = { status: 409, statusText: 'Conflict' };

describe('IncidentClassification', () => {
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

  async function answer(classification: ClassificationResponse): Promise<void> {
    server().expectOne(`${URL}/classification`).flush(classification);
    await app.settled();
  }

  async function open(
    account: AccountResponse,
    classification: ClassificationResponse,
  ): Promise<void> {
    signIn(account);
    app = await TestApp.open('/incidents/incident-1');
    server().expectOne(URL).flush(INCIDENT);
    await app.settled();
    if (account.role === 'AGENT') {
      server().expectOne(`${URL}/similar`).flush(NOTHING_SIMILAR);
      server().expectOne(`${URL}/suggestion`).flush(NO_SUGGESTION);
    }
    await answer(classification);
  }

  /** The three seconds pass. */
  async function poll(): Promise<void> {
    polls.pop()?.();
    await app.settled();
  }

  function news(): string | undefined {
    return document.querySelector('app-incident-classification [role=status]')?.textContent.trim();
  }

  /** The value next to a name in the list of the section. */
  function shown(name: string): string | undefined {
    const names = [...document.querySelectorAll('app-incident-classification dt')];
    return names
      .find((term) => term.textContent.trim() === name)
      ?.nextElementSibling?.textContent.trim();
  }

  async function select(label: string): Promise<MatSelectHarness> {
    const field = await app.harness.getHarness(
      MatFormFieldHarness.with({ floatingLabelText: label }),
    );
    const control = await field.getControl(MatSelectHarness);
    if (!control) {
      throw new Error(`${label} is not a select`);
    }
    return control;
  }

  async function choose(label: string, option: string): Promise<void> {
    await (await select(label)).clickOptions({ text: option });
  }

  it('AC-004-01, AC-004-02: asks again while it is pending, and stops with the result', async () => {
    await open(ANA, PENDING);
    expect(news()).toContain('The model is classifying this incident.');

    await poll();
    await answer(PENDING);
    await poll();
    await answer({ ...COMPLETED, proposal: null });

    expect(news()).toBe('Classified automatically.');
    expect(shown('Type')).toBe('Bug');
    expect(shown('Component')).toBe('Streams');
    expect(shown('Priority')).toBe('Major');
    expect(polls).toHaveLength(0);
  });

  it('AC-000-10: stops asking when the page is left', async () => {
    const clear = vi.spyOn(globalThis, 'clearTimeout');
    await open(ANA, PENDING);
    expect(polls).toHaveLength(1);
    clear.mockClear();

    await TestBed.inject(Router).navigateByUrl('/incidents/new');
    await app.settled();

    expect(clear).toHaveBeenCalledWith(0);
  });

  it('AC-000-10: says that it could not be read, and can try again', async () => {
    signIn(ANA);
    app = await TestApp.open('/incidents/incident-1');
    server().expectOne(URL).flush(INCIDENT);
    await app.settled();
    expect(news()).toBe('Loading the classification…');

    server()
      .expectOne(`${URL}/classification`)
      .flush(null, { status: 502, statusText: 'Bad Gateway' });
    await app.settled();
    expect(app.alert()).toContain('The server cannot be reached.');

    await app.click('Try again');
    await answer(COMPLETED);
    expect(shown('Type')).toBe('Bug');
  });

  it('shows a USER the result without the proposal or anything to change', async () => {
    await open(ANA, FAILED);

    expect(news()).toBe('The automatic classification failed.');
    expect(app.text()).not.toContain('Classify again');
    expect(app.text()).not.toContain('Fill in by hand');
    expect(app.text()).not.toContain('Proposal');
  });

  it('AC-004-05: an AGENT asks the model again after a failure', async () => {
    await open(AGENT, FAILED);

    await app.click('Classify again');
    const request = server().expectOne(`${URL}/classification/retry`);
    expect(request.request.method).toBe('POST');
    request.flush(PENDING);
    await app.settled();
    expect(news()).toContain('The model is classifying this incident.');

    await poll();
    await answer(COMPLETED);
    expect(app.text()).toContain('Bug · Streams · Major granite4.2:3b (ollama), instructions v1');
    expect(app.text()).not.toContain('Classify again');
  });

  it('AC-004-05: shows the current state if someone else retried first', async () => {
    await open(AGENT, FAILED);

    await app.click('Classify again');
    server()
      .expectOne(`${URL}/classification/retry`)
      .flush(problem(409, 'CLASSIFICATION_NOT_FAILED', 'Only a failed one.'), CONFLICT);
    await app.settled();
    await answer(COMPLETED);

    expect(app.alert()).toContain('Someone else was faster.');
    expect(shown('Type')).toBe('Bug');
  });

  it('AC-004-06: corrects the values and still shows the proposal', async () => {
    await open(AGENT, COMPLETED);

    await app.click('Correct classification');
    expect(await (await select('Type')).getValueText()).toBe('Bug');
    await choose('Component', 'Tools');
    await app.click('Save classification');
    const request = server().expectOne(`${URL}/classification`);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({
      type: 'BUG',
      component: 'TOOLS',
      priority: 'MAJOR',
      version: 1,
    });
    request.flush({ ...COMPLETED, status: 'CORRECTED', component: 'TOOLS', version: 2 });
    await app.settled();

    expect(news()).toBe('The classification is saved.');
    expect(shown('Component')).toBe('Tools');
    expect(shown('Proposal of the model')).toContain('Bug · Streams · Major');
    expect(app.text()).not.toContain('Save classification');
  });

  it('AC-004-06: needs the three values when filling it in by hand', async () => {
    await open(AGENT, FAILED);

    await app.click('Fill in by hand');
    await choose('Type', 'Task');
    await app.click('Save classification');

    expect(await app.errorsOf('Type')).toEqual([]);
    expect(await app.errorsOf('Component')).toEqual(['Choose a component.']);
    expect(await app.errorsOf('Priority')).toEqual(['Choose a priority.']);
    server().expectNone(`${URL}/classification`);
  });

  it('keeps what the agent chose when the model answers first', async () => {
    await open(AGENT, PENDING);
    await app.click('Fill in by hand');
    await choose('Type', 'Task');
    await choose('Component', 'Tools');
    await choose('Priority', 'Minor');
    await poll();
    await answer(COMPLETED);

    await app.click('Save classification');
    const first = server().expectOne(`${URL}/classification`);
    expect(first.request.body).toMatchObject({ version: 0 });
    first.flush(problem(409, 'CONCURRENT_CHANGE', 'Someone else changed this.'), CONFLICT);
    await app.settled();
    await answer(COMPLETED);

    expect(app.alert()).toContain('The classification changed while you were choosing.');
    expect(shown('Component')).toBe('Streams');
    expect(await (await select('Component')).getValueText()).toBe('Tools');

    await app.click('Save classification');
    expect(server().expectOne(`${URL}/classification`).request.body).toEqual({
      type: 'TASK',
      component: 'TOOLS',
      priority: 'MINOR',
      version: 1,
    });
  });
});
