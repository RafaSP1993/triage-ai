import { test as base, expect, Page } from '@playwright/test';

export { expect };

// The only part of Node.js used here, so its type definitions are not a dependency.
declare const process: { env: Record<string, string | undefined> };

export const PASSWORD = 'correct horse battery';

/** Fails any journey in which the page breaks its own Content Security Policy. */
export const test = base.extend<{ contentSecurityPolicy: undefined }>({
  contentSecurityPolicy: [
    async ({ page }, use) => {
      const violations: string[] = [];
      page.on('console', (message) => {
        if (message.text().includes('Content Security Policy')) {
          violations.push(message.text());
        }
      });
      await use(undefined);
      expect(violations).toEqual([]);
    },
    { auto: true },
  ],
});

/** Every run creates its own accounts, so journeys can be repeated on the same database. */
export function uniqueEmail(): string {
  return `e2e-${String(Date.now())}-${String(Math.floor(Math.random() * 1e6))}@example.com`;
}

export async function logIn(page: Page, email: string, password: string): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('main').getByRole('button', { name: 'Log in' }).click();
  await expect(page.getByRole('heading', { name: 'Incidents' })).toBeVisible();
}

export async function logInAsAdmin(page: Page): Promise<void> {
  const { ADMIN_EMAIL, ADMIN_PASSWORD } = process.env;
  if (!ADMIN_EMAIL || !ADMIN_PASSWORD) {
    throw new Error('Set ADMIN_EMAIL and ADMIN_PASSWORD, as when starting the application.');
  }
  await logIn(page, ADMIN_EMAIL, ADMIN_PASSWORD);
}
