import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ANA, problem, signIn, TestApp } from '../../../testing/app';

describe('Session', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  it('asks a visitor to log in and remembers the requested page', async () => {
    const app = await TestApp.open('/admin/users');

    expect(app.url).toBe('/login?returnUrl=%2Fadmin%2Fusers');
  });

  it('sends the token to the API', async () => {
    signIn(ANA);
    await TestApp.open('/account');

    const request = TestBed.inject(HttpTestingController).expectOne('/api/v1/users/me');

    expect(request.request.headers.get('Authorization')).toBe('Bearer token-of-USER');
  });

  it('AC-001-05: returns to the login page when the API rejects the token', async () => {
    signIn(ANA);
    const app = await TestApp.open('/account');

    TestBed.inject(HttpTestingController)
      .expectOne('/api/v1/users/me')
      .flush(problem(401, 'UNAUTHENTICATED', 'Log in to continue.'), {
        status: 401,
        statusText: 'Unauthorized',
      });
    await app.settled();

    expect(app.url).toBe('/login?returnUrl=%2Faccount');
    expect(app.text()).toContain('Your session has ended. Log in again.');
    expect(sessionStorage.length).toBe(0);
  });

  it('keeps other roles out of the administration', async () => {
    signIn({ ...ANA, role: 'AGENT' });

    expect((await TestApp.open('/admin/users')).url).toBe('/incidents');
  });

  it('keeps signed-in users out of the login page', async () => {
    signIn(ANA);

    expect((await TestApp.open('/login')).url).toBe('/incidents');
  });
});
