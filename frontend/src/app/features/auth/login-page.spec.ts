import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ANA, problem, sessionOf, TestApp } from '../../../testing/app';

describe('LoginPage', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  async function submit(app: TestApp): Promise<TestRequest> {
    await app.type('Email', ' ana@example.com ');
    await app.type('Password', 'correct horse battery');
    await app.click('Log in');
    return TestBed.inject(HttpTestingController).expectOne('/api/v1/auth/login');
  }

  it('AC-001-03: logs in and opens the page that was requested', async () => {
    const app = await TestApp.open('/account?tab=1');

    const request = await submit(app);
    request.flush(sessionOf(ANA));
    await app.settled();

    expect(request.request.body).toEqual({
      email: 'ana@example.com',
      password: 'correct horse battery',
    });
    expect(request.request.headers.has('Authorization')).toBe(false);
    await vi.waitFor(() => {
      expect(app.url).toBe('/account?tab=1');
    });
  });

  it('AC-001-04: shows the answer of the API and stays on the page', async () => {
    const app = await TestApp.open('/login');

    (await submit(app)).flush(
      problem(401, 'INVALID_CREDENTIALS', 'The email or the password is wrong.'),
      { status: 401, statusText: 'Unauthorized' },
    );
    await app.settled();

    expect(app.alert()).toBe('The email or the password is wrong.');
    expect(app.url).toBe('/login');
  });

  it('explains that the server cannot be reached', async () => {
    const app = await TestApp.open('/login');

    (await submit(app)).flush('<html>', { status: 502, statusText: 'Bad Gateway' });
    await app.settled();

    expect(app.alert()).toContain('cannot be reached');
  });

  it('never leaves the application after the login', async () => {
    const app = await TestApp.open('/login?returnUrl=https:%2F%2Fevil.example');

    (await submit(app)).flush(sessionOf(ANA));
    await app.settled();

    await vi.waitFor(() => {
      expect(app.url).toBe('/incidents');
    });
  });

  it('asks for the missing fields without calling the API', async () => {
    const app = await TestApp.open('/login');

    await app.click('Log in');

    expect(await app.errorsOf('Email')).toEqual(['Enter your email.']);
    expect(await app.errorsOf('Password')).toEqual(['Enter your password.']);
    TestBed.inject(HttpTestingController).verify();
  });
});
