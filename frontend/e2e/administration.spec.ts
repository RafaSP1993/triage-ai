import { expect, logIn, PASSWORD, test } from './support';

// The only part of Node.js used here, so its type definitions are not a dependency.
declare const process: { env: Record<string, string | undefined> };

const { ADMIN_EMAIL, ADMIN_PASSWORD } = process.env;

test('AC-001-08: an ADMIN turns a USER into an AGENT', async ({ page, browser, request }) => {
  if (!ADMIN_EMAIL || !ADMIN_PASSWORD) {
    throw new Error('Set ADMIN_EMAIL and ADMIN_PASSWORD, as when starting the application.');
  }
  // Accounts are listed by email: this one comes first, before those of earlier runs.
  const email = `0-${String(Number.MAX_SAFE_INTEGER - Date.now())}@example.com`;
  await request.post('/api/v1/users', { data: { email, password: PASSWORD } });

  await logIn(page, ADMIN_EMAIL, ADMIN_PASSWORD);
  await page.getByRole('link', { name: 'Accounts' }).click();
  await page.getByRole('combobox', { name: `Role of ${email}` }).click();
  await page.getByRole('option', { name: 'AGENT' }).click();
  await expect(page.getByText(`${email} is now AGENT`)).toBeVisible();

  const agentPage = await browser.newPage();
  await logIn(agentPage, email, PASSWORD);
  await expect(agentPage.getByRole('main')).toContainText('AGENT');
  await expect(agentPage.getByRole('link', { name: 'Accounts' })).toBeHidden();
  await agentPage.close();
});
