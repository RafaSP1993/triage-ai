import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import {
  email,
  form,
  FormField,
  FormRoot,
  maxLength,
  minLength,
  required,
  TreeValidationResult,
  validate,
} from '@angular/forms/signals';
import { MatButton } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { signUp } from '../../api/functions';
import { messageOf, problemOf } from '../../core/api-problem';
import { LoginState } from '../../core/auth/login-state';
import { focusFirstError } from '../../shared/focus-first-error';

const MIN_PASSWORD = 12;
const MAX_PASSWORD = 64;
const PASSWORD_LENGTH = `Use between ${String(MIN_PASSWORD)} and ${String(MAX_PASSWORD)} characters.`;

@Component({
  selector: 'app-sign-up-page',
  imports: [FormField, FormRoot, MatButton, MatFormFieldModule, MatInput, RouterLink],
  templateUrl: './sign-up-page.html',
  styleUrl: './auth-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SignUpPage {
  private readonly api = inject(Api);
  private readonly router = inject(Router);

  protected readonly passwordHint = PASSWORD_LENGTH;
  protected readonly failure = signal<string | null>(null);
  protected readonly signUpForm = form(
    signal({ email: '', password: '' }),
    (path) => {
      required(path.email, { message: 'Enter your email.' });
      email(path.email, { message: 'Enter a valid email address.' });
      maxLength(path.email, 254, { message: 'Use at most 254 characters.' });
      required(path.password, { message: 'Enter a password.' });
      minLength(path.password, MIN_PASSWORD, { message: PASSWORD_LENGTH });
      // Not maxLength(): it would limit the input itself, and the browser would cut a longer
      // pasted password without telling the user.
      validate(path.password, ({ value }) =>
        value().length > MAX_PASSWORD ? { kind: 'tooLong', message: PASSWORD_LENGTH } : undefined,
      );
    },
    { submission: { action: () => this.signUp(), onInvalid: focusFirstError } },
  );

  private async signUp(): Promise<TreeValidationResult> {
    const body = this.signUpForm().value();
    this.failure.set(null);
    try {
      await this.api.invoke(signUp, { body });
    } catch (error) {
      if (problemOf(error)?.code === 'EMAIL_ALREADY_USED') {
        return {
          kind: 'emailAlreadyUsed',
          message: messageOf(error),
          fieldTree: this.signUpForm.email,
        };
      }
      this.failure.set(messageOf(error));
      return undefined;
    }
    const state: LoginState = {
      notice: 'Your account is ready. Log in to start.',
      email: body.email,
    };
    await this.router.navigate(['/login'], { queryParamsHandling: 'preserve', state });
    return undefined;
  }
}
