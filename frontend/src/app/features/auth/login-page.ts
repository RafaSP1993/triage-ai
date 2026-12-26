import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { form, FormField, FormRoot, required } from '@angular/forms/signals';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';

import { messageOf } from '../../core/api-problem';
import { AuthStore } from '../../core/auth/auth-store';
import { LoginState } from '../../core/auth/login-state';
import { focusFirstError } from '../../shared/focus-first-error';

@Component({
  selector: 'app-login-page',
  imports: [FormField, FormRoot, MatButton, MatFormFieldModule, MatInput, RouterLink],
  templateUrl: './login-page.html',
  styleUrl: './auth-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class LoginPage {
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);
  private readonly state = this.router.currentNavigation()?.extras.state as LoginState | undefined;

  /** The page that asked for the login, from the query string. */
  readonly returnUrl = input<string>();

  protected readonly notice = this.state?.notice;
  protected readonly failure = signal<string | null>(null);
  protected readonly loginForm = form(
    signal({ email: this.state?.email ?? '', password: '' }),
    (path) => {
      required(path.email, { message: 'Enter your email.' });
      required(path.password, { message: 'Enter your password.' });
    },
    { submission: { action: () => this.login(), onInvalid: focusFirstError } },
  );

  private async login(): Promise<undefined> {
    const { email, password } = this.loginForm().value();
    this.failure.set(null);
    try {
      await this.auth.login(email.trim(), password);
    } catch (error) {
      this.failure.set(messageOf(error));
      return;
    }
    // Anyone can write the query string, so only paths of this application are followed.
    const returnUrl = this.returnUrl();
    await this.router.navigateByUrl(returnUrl?.startsWith('/') ? returnUrl : '/');
  }
}
