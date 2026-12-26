import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ANA, problem, TestApp } from '../../../testing/app';

describe('SignUpPage', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  async function submit(password: string): Promise<TestApp> {
    const app = await TestApp.open('/signup');
    await app.type('Email', 'ana@example.com');
    await app.type('Password', password);
    await app.click('Sign up');
    return app;
  }

  it('AC-001-01: creates the account and continues to the login page', async () => {
    const app = await submit('correct horse battery');

    const request = TestBed.inject(HttpTestingController).expectOne('/api/v1/users');
    request.flush(ANA, { status: 201, statusText: 'Created' });
    await app.settled();

    expect(request.request.body).toEqual({
      email: 'ana@example.com',
      password: 'correct horse battery',
    });
    expect(app.url).toBe('/login');
    expect(app.text()).toContain('Your account is ready.');
    expect(await app.valueOf('Email')).toBe('ana@example.com');
  });

  it('shows an email in use next to its field', async () => {
    const app = await submit('correct horse battery');

    TestBed.inject(HttpTestingController)
      .expectOne('/api/v1/users')
      .flush(problem(409, 'EMAIL_ALREADY_USED', 'An account with this email already exists.'), {
        status: 409,
        statusText: 'Conflict',
      });
    await app.settled();

    expect(await app.errorsOf('Email')).toEqual(['An account with this email already exists.']);
  });

  it.each([11, 65])('rejects a password of %i characters, without cutting it', async (length) => {
    const app = await submit('a'.repeat(length));

    expect(await app.errorsOf('Password')).toEqual(['Use between 12 and 64 characters.']);
    expect(await app.valueOf('Password')).toHaveLength(length);
    TestBed.inject(HttpTestingController).verify();
  });

  it.each([12, 64])('accepts a password of %i characters', async (length) => {
    await submit('a'.repeat(length));

    TestBed.inject(HttpTestingController).expectOne('/api/v1/users');
  });
});
