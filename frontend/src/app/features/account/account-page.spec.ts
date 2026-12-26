import { HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { ANA, problem, signIn, TestApp } from '../../../testing/app';

describe('AccountPage', () => {
  let app: TestApp;
  let server: HttpTestingController;

  beforeEach(async () => {
    sessionStorage.clear();
    signIn(ANA);
    app = await TestApp.open('/account');
    server = TestBed.inject(HttpTestingController);
  });

  it('AC-000-10: says that it is loading, then shows the account', async () => {
    expect(app.text()).toContain('Loading your account');

    server.expectOne('/api/v1/users/me').flush(ANA);
    await app.settled();

    expect(app.text()).not.toContain('Loading');
    expect(app.text()).toContain('ana@example.com');
    expect(app.text()).toContain('January 1, 2026');
  });

  it('AC-000-10: says that it failed and can try again', async () => {
    server
      .expectOne('/api/v1/users/me')
      .flush(problem(500, 'INTERNAL_ERROR', 'Something went wrong. Try again later.'), {
        status: 500,
        statusText: 'Server Error',
      });
    await app.settled();
    expect(app.alert()).toBe('Something went wrong. Try again later.');

    await app.click('Try again');
    server.expectOne('/api/v1/users/me').flush(ANA);
    await app.settled();

    expect(app.alert()).toBeUndefined();
    expect(app.text()).toContain('ana@example.com');
  });
});
