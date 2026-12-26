import { computed, inject, Injectable, signal } from '@angular/core';

import { Api } from '../../api/api';
import { login } from '../../api/functions';
import { LoginResponse } from '../../api/models';

const STORAGE_KEY = 'triage-ai.session';

function isSession(value: unknown): value is LoginResponse {
  return (
    typeof value === 'object' &&
    value !== null &&
    'accessToken' in value &&
    typeof value.accessToken === 'string' &&
    'expiresAt' in value &&
    typeof value.expiresAt === 'string' &&
    'account' in value &&
    typeof value.account === 'object' &&
    value.account !== null
  );
}

function restore(): LoginResponse | null {
  try {
    const stored: unknown = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? 'null');
    return isSession(stored) ? stored : null;
  } catch {
    return null;
  }
}

/**
 * Holds the session of this tab. It survives a reload and ends when the tab closes, the user logs
 * out or the token expires.
 */
@Injectable({ providedIn: 'root' })
export class AuthStore {
  private readonly api = inject(Api);
  private readonly session = signal(restore());

  readonly account = computed(() => this.session()?.account ?? null);
  readonly isAdmin = computed(() => this.account()?.role === 'ADMIN');
  /** AGENT and ADMIN work on every incident; a USER only has their own. */
  readonly handlesIncidents = computed(() => this.isAdmin() || this.account()?.role === 'AGENT');

  constructor() {
    this.validToken();
  }

  /** Returns the token, or null after discarding a session that has expired. */
  validToken(): string | null {
    const session = this.session();
    if (session && Date.parse(session.expiresAt) > Date.now()) {
      return session.accessToken;
    }
    this.clear();
    return null;
  }

  async login(email: string, password: string): Promise<void> {
    const session = await this.api.invoke(login, { body: { email, password } });
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    this.session.set(session);
  }

  /** Forgets the session. The server keeps none, so there is nothing to tell it. */
  clear(): void {
    sessionStorage.removeItem(STORAGE_KEY);
    this.session.set(null);
  }
}
