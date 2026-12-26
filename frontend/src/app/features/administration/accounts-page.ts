import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  inject,
  linkedSignal,
  resource,
  signal,
} from '@angular/core';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatPaginator, PageEvent } from '@angular/material/paginator';
import { MatSelect, MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';

import { Api } from '../../api/api';
import { changeRole, listAccounts } from '../../api/functions';
import { AccountResponse, Role } from '../../api/models';
import { messageOf } from '../../core/api-problem';
import { LoadFailure } from '../../shared/load-failure';

@Component({
  selector: 'app-accounts-page',
  imports: [
    DatePipe,
    LoadFailure,
    MatFormFieldModule,
    MatPaginator,
    MatSelectModule,
    MatTableModule,
  ],
  templateUrl: './accounts-page.html',
  styleUrl: './accounts-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AccountsPage {
  private readonly api = inject(Api);

  protected readonly roles: readonly Role[] = ['USER', 'AGENT', 'ADMIN'];
  protected readonly columns = ['email', 'createdAt', 'role'];

  protected readonly request = signal({ page: 0, size: 20 });
  protected readonly accounts = resource({
    params: () => this.request(),
    loader: ({ params }) => this.api.invoke(listAccounts, params),
  });
  /** Keeps the last known total while another page loads, so the paginator does not jump. */
  protected readonly totalItems = linkedSignal<number | undefined, number>({
    source: () => (this.accounts.hasValue() ? this.accounts.value().totalItems : undefined),
    computation: (total, previous) => total ?? previous?.value ?? 0,
  });

  protected readonly savingId = signal<string | null>(null);
  protected readonly confirmation = signal<string | null>(null);
  protected readonly failure = signal<string | null>(null);

  protected openPage(event: PageEvent): void {
    this.confirmation.set(null);
    this.failure.set(null);
    this.request.set({ page: event.pageIndex, size: event.pageSize });
  }

  protected async changeRole(
    account: AccountResponse,
    role: Role,
    select: MatSelect,
  ): Promise<void> {
    this.savingId.set(account.id);
    this.confirmation.set(null);
    this.failure.set(null);
    try {
      const updated = await this.api.invoke(changeRole, { id: account.id, body: { role } });
      this.accounts.update(
        (page) =>
          page && {
            ...page,
            items: page.items.map((item) => (item.id === updated.id ? updated : item)),
          },
      );
      this.confirmation.set(
        `${updated.email} is now ${updated.role}. It applies from their next login.`,
      );
    } catch (error) {
      select.value = account.role;
      this.failure.set(`${account.email} is still ${account.role}. ${messageOf(error)}`);
    } finally {
      this.savingId.set(null);
    }
  }
}
