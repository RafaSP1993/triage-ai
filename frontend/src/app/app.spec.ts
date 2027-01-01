import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatButtonHarness } from '@angular/material/button/testing';

import { AGENT, ANA, signIn, TestApp } from '../testing/app';
import { AccountResponse } from './api/models';

describe('App', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  async function openAccountOf(account: AccountResponse): Promise<TestApp> {
    signIn(account);
    const app = await TestApp.open('/account');
    TestBed.inject(HttpTestingController).expectOne('/api/v1/users/me').flush(account);
    await app.settled();
    return app;
  }

  async function menu(app: TestApp): Promise<string[]> {
    const items = await app.harness.getAllHarnesses(MatButtonHarness.with({ ancestor: 'nav' }));
    return Promise.all(items.map((item) => item.getText()));
  }

  it('offers visitors to log in or sign up', async () => {
    expect(await menu(await TestApp.open('/'))).toEqual(['Log in', 'Sign up']);
  });

  it('AC-007-07: shows the administration only to an ADMIN, and the dashboard also to an AGENT', async () => {
    expect(await menu(await openAccountOf({ ...ANA, role: 'ADMIN' }))).toEqual([
      'Incidents',
      'Dashboard',
      'Accounts',
      'My account',
      'Log out',
    ]);
    TestBed.resetTestingModule();
    expect(await menu(await openAccountOf(AGENT))).toEqual([
      'Incidents',
      'Dashboard',
      'My account',
      'Log out',
    ]);
    TestBed.resetTestingModule();
    expect(await menu(await openAccountOf(ANA))).toEqual(['Incidents', 'My account', 'Log out']);
  });

  it('forgets the session on logout', async () => {
    const app = await openAccountOf(ANA);

    const logOut = await app.harness.getHarness(MatButtonHarness.with({ text: 'Log out' }));
    await logOut.click();
    await app.settled();

    expect(app.url).toBe('/login');
    expect(sessionStorage.length).toBe(0);
  });
});
