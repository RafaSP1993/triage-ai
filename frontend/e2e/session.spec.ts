import { Locator, Page } from '@playwright/test';

import { expect, PASSWORD, test, uniqueEmail } from './support';

const MAX_TABS = 20;

async function tabTo(page: Page, target: Locator): Promise<void> {
  await expect(target).toBeVisible();
  for (let i = 0; i < MAX_TABS; i++) {
    await page.keyboard.press('Tab');
    if (await target.evaluate((element) => element === document.activeElement)) {
      return;
    }
  }
  throw new Error(`The keyboard cannot reach ${target.toString()}`);
}

test('AC-000-01, AC-000-10: sign up, log in, reload and log out with the keyboard only', async ({
  page,
}) => {
  const email = uniqueEmail();

  await page.goto('/');
  await tabTo(page, page.getByRole('main').getByRole('link', { name: 'Sign up' }));
  await page.keyboard.press('Enter');

  await expect(page.getByRole('heading', { name: 'Sign up' })).toBeVisible();
  await tabTo(page, page.getByLabel('Email'));
  await page.keyboard.type(email);
  await tabTo(page, page.getByLabel('Password'));
  await page.keyboard.type(PASSWORD);
  await page.keyboard.press('Enter');

  await expect(page.getByRole('status')).toContainText('Your account is ready');
  await expect(page.getByLabel('Email')).toHaveValue(email);
  await tabTo(page, page.getByLabel('Password'));
  await page.keyboard.type(PASSWORD);
  await page.keyboard.press('Enter');

  await expect(page.getByRole('heading', { name: 'Incidents' })).toBeVisible();
  await tabTo(page, page.getByRole('link', { name: 'My account' }));
  await page.keyboard.press('Enter');
  await expect(page.getByRole('heading', { name: 'My account' })).toBeVisible();
  await expect(page.getByRole('main')).toContainText(email);
  await expect(page.getByRole('main')).toContainText('USER');

  await page.reload();
  await expect(page.getByRole('main')).toContainText(email);

  await tabTo(page, page.getByRole('button', { name: 'Log out' }));
  await page.keyboard.press('Enter');
  await expect(page.getByRole('heading', { name: 'Log in' })).toBeVisible();

  await page.goto('/account');
  await expect(page.getByRole('heading', { name: 'Log in' })).toBeVisible();
});
