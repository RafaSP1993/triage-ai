import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, resource } from '@angular/core';

import { Api } from '../../api/api';
import { ownAccount } from '../../api/functions';
import { LoadFailure } from '../../shared/load-failure';

@Component({
  selector: 'app-account-page',
  imports: [DatePipe, LoadFailure],
  templateUrl: './account-page.html',
  styleUrl: './account-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AccountPage {
  private readonly api = inject(Api);

  protected readonly account = resource({ loader: () => this.api.invoke(ownAccount) });
}
