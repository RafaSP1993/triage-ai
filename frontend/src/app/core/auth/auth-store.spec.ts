import { TestBed } from '@angular/core/testing';

import { ANA, signIn } from '../../../testing/app';
import { AuthStore } from './auth-store';

describe('AuthStore', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('restores the session after a reload', () => {
    signIn(ANA);

    const auth = TestBed.inject(AuthStore);

    expect(auth.account()).toEqual(ANA);
    expect(auth.validToken()).toBe('token-of-USER');
  });

  it('discards a stored session that has expired', () => {
    signIn(ANA, 0);

    expect(TestBed.inject(AuthStore).account()).toBeNull();
    expect(sessionStorage.length).toBe(0);
  });

  it('discards the session when it expires while the page is open', () => {
    signIn(ANA, 60);
    const auth = TestBed.inject(AuthStore);

    vi.useFakeTimers({ toFake: ['Date'], now: Date.now() + 60 * 60_000 });

    expect(auth.validToken()).toBeNull();
    expect(auth.account()).toBeNull();
  });

  it.each(['not json', '{}', '{"accessToken": 1}', 'null'])(
    'ignores a damaged stored session: %s',
    (stored) => {
      sessionStorage.setItem('triage-ai.session', stored);

      expect(TestBed.inject(AuthStore).validToken()).toBeNull();
    },
  );
});
