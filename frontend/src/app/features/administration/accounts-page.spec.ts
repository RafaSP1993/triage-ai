import { HttpTestingController, TestRequest } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatPaginatorHarness } from '@angular/material/paginator/testing';
import { MatSelectHarness } from '@angular/material/select/testing';

import { AccountResponse } from '../../api/models';
import { ANA, problem, signIn, TestApp } from '../../../testing/app';

const ADMIN: AccountResponse = { ...ANA, id: 'admin', email: 'admin@example.com', role: 'ADMIN' };

describe('AccountsPage', () => {
  let app: TestApp;
  let server: HttpTestingController;

  beforeEach(async () => {
    sessionStorage.clear();
    signIn(ADMIN);
    app = await TestApp.open('/admin/users');
    server = TestBed.inject(HttpTestingController);
  });

  function listRequest(page = 0): TestRequest {
    return server.expectOne(`/api/v1/users?page=${String(page)}&size=20`);
  }

  async function showAccounts(items: AccountResponse[], totalItems = items.length): Promise<void> {
    listRequest().flush({ items, page: 0, size: 20, totalItems });
    await app.settled();
  }

  async function chooseRole(row: number, role: string): Promise<MatSelectHarness> {
    const select = (await app.harness.getAllHarnesses(MatSelectHarness.with({ ancestor: 'td' })))[
      row
    ];
    if (!select) {
      throw new Error(`There is no role selector in row ${String(row)}`);
    }
    await select.open();
    await select.clickOptions({ text: role });
    return select;
  }

  it('AC-000-10: says that it is loading, then lists the accounts', async () => {
    expect(app.text()).toContain('Loading accounts');

    await showAccounts([ADMIN, ANA]);

    expect(app.text()).not.toContain('Loading');
    expect(app.text()).toContain('admin@example.com');
    expect(app.text()).toContain('ana@example.com');
  });

  it('AC-000-10: says that there is nothing to show', async () => {
    await showAccounts([]);

    expect(app.text()).toContain('There are no accounts on this page.');
  });

  it('AC-000-10: says that it failed and can try again', async () => {
    listRequest().flush(problem(500, 'INTERNAL_ERROR', 'Something went wrong.'), {
      status: 500,
      statusText: 'Server Error',
    });
    await app.settled();
    expect(app.alert()).toBe('Something went wrong.');

    await app.click('Try again');
    await showAccounts([ANA]);

    expect(app.text()).toContain('ana@example.com');
  });

  it('opens the next page', async () => {
    await showAccounts([ADMIN], 21);

    const paginator = await app.harness.getHarness(MatPaginatorHarness);
    await app.act(() => paginator.goToNextPage());
    listRequest(1).flush({ items: [ANA], page: 1, size: 20, totalItems: 21 });
    await app.settled();

    expect(app.text()).toContain('ana@example.com');
    expect(app.text()).not.toContain('admin@example.com');
  });

  it('AC-001-08: changes a role and says when it applies', async () => {
    await showAccounts([ADMIN, ANA]);

    await chooseRole(1, 'AGENT');
    const request = server.expectOne(`/api/v1/users/${ANA.id}/role`);
    request.flush({ ...ANA, role: 'AGENT' });
    await app.settled();

    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ role: 'AGENT' });
    expect(app.text()).toContain('ana@example.com is now AGENT. It applies from their next login.');
  });

  it('AC-001-09: shows the old role again when the change is rejected', async () => {
    await showAccounts([ADMIN]);

    const select = await chooseRole(0, 'USER');
    server
      .expectOne('/api/v1/users/admin/role')
      .flush(problem(409, 'LAST_ADMIN', 'This is the only administrator.'), {
        status: 409,
        statusText: 'Conflict',
      });
    await app.settled();

    expect(app.alert()).toBe('admin@example.com is still ADMIN. This is the only administrator.');
    expect(await select.getValueText()).toBe('ADMIN');
  });
});
