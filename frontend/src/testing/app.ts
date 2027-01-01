import { HarnessLoader, manualChangeDetection } from '@angular/cdk/testing';
import { TestbedHarnessEnvironment } from '@angular/cdk/testing/testbed';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatButtonHarness } from '@angular/material/button/testing';
import { MatFormFieldHarness } from '@angular/material/form-field/testing';
import { MatInputHarness } from '@angular/material/input/testing';
import { Router } from '@angular/router';

import {
  AccountResponse,
  ClassificationResponse,
  IncidentResponse,
  LoginResponse,
  Problem,
  SimilarIncidentsResponse,
  SuggestionResponse,
} from '../app/api/models';
import { App } from '../app/app';
import { appConfig } from '../app/app.config';

export const ANA: AccountResponse = {
  id: '7f0c1a52-0000-4000-8000-000000000001',
  email: 'ana@example.com',
  role: 'USER',
  createdAt: '2026-01-01T10:00:00Z',
};

export const AGENT: AccountResponse = {
  ...ANA,
  id: '7f0c1a52-0000-4000-8000-000000000002',
  email: 'agent@example.com',
  role: 'AGENT',
};

export const INCIDENT: IncidentResponse = {
  id: 'incident-1',
  title: 'Consumer stops',
  description: 'After a rebalance',
  status: 'OPEN',
  type: null,
  component: null,
  priority: null,
  source: 'APPLICATION',
  reporterEmail: null,
  resolution: null,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-01T10:00:00Z',
  resolvedAt: null,
  jiraKey: null,
  jiraUrl: null,
  version: 3,
};

export const FAILED: ClassificationResponse = {
  status: 'FAILED',
  type: null,
  component: null,
  priority: null,
  proposal: null,
  version: 1,
};

export const NOTHING_SIMILAR: SimilarIncidentsResponse = {
  status: 'READY',
  nothingToCompare: false,
  incidents: [],
};

export const NO_SUGGESTION: SuggestionResponse = { status: 'NONE', suggestion: null };

export function sessionOf(account: AccountResponse, minutesLeft = 60): LoginResponse {
  const expiresAt = new Date(Date.now() + minutesLeft * 60_000).toISOString();
  return { accessToken: `token-of-${account.role}`, expiresAt, account };
}

/** Stores a session as an earlier login in this tab would have done. */
export function signIn(account: AccountResponse, minutesLeft = 60): void {
  sessionStorage.setItem('triage-ai.session', JSON.stringify(sessionOf(account, minutesLeft)));
}

export function problem(status: number, code: string, detail: string): Problem {
  return { title: 'Error', status, code, detail };
}

/** The real application, with its routes and interceptor, and only the server replaced. */
export class TestApp {
  private constructor(
    private readonly root: HTMLElement,
    private readonly loader: HarnessLoader,
    private readonly settle: () => Promise<unknown>,
  ) {}

  static async open(url: string): Promise<TestApp> {
    TestBed.configureTestingModule({
      providers: [...appConfig.providers, provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(App);
    await TestBed.inject(Router).navigateByUrl(url);
    fixture.detectChanges();
    return new TestApp(
      fixture.nativeElement as HTMLElement,
      TestbedHarnessEnvironment.documentRootLoader(fixture),
      // A pending request keeps whenStable() waiting, so this only lets promises finish.
      async () => {
        await new Promise((resolve) => setTimeout(resolve));
        fixture.detectChanges();
      },
    );
  }

  get url(): string {
    return TestBed.inject(Router).url;
  }

  get harness(): HarnessLoader {
    return this.loader;
  }

  heading(): string | undefined {
    return this.root.querySelector('h1')?.textContent.trim();
  }

  text(): string {
    return this.root.textContent.replace(/\s+/g, ' ');
  }

  alert(): string | undefined {
    return this.root.querySelector('[role=alert]')?.textContent.trim();
  }

  /** Waits until the promises of the last answer have reached the page. */
  async settled(): Promise<void> {
    await this.settle();
    await this.settle();
  }

  async type(label: string, value: string): Promise<void> {
    const input = await (await this.field(label)).getControl(MatInputHarness);
    await input?.setValue(value);
  }

  async valueOf(label: string): Promise<string | undefined> {
    return (await (await this.field(label)).getControl(MatInputHarness))?.getValue();
  }

  async errorsOf(label: string): Promise<string[]> {
    return (await this.field(label)).getTextErrors();
  }

  /** Clicks a button of the page itself, not of the header. */
  async click(text: string): Promise<void> {
    const main = await this.loader.getChildLoader('main');
    const button = await main.getHarness(MatButtonHarness.with({ text }));
    await this.act(() => button.click());
  }

  /** Runs an action that calls the server. Harnesses would wait for an answer not given yet. */
  async act(action: () => Promise<void>): Promise<void> {
    await manualChangeDetection(action);
    await this.settled();
  }

  private field(label: string): Promise<MatFormFieldHarness> {
    return this.loader.getHarness(MatFormFieldHarness.with({ floatingLabelText: label }));
  }
}
