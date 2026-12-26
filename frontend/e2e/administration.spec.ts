import { expect, logIn, logInAsAdmin, PASSWORD, test } from './support';

test('AC-001-08: an ADMIN turns a USER into an AGENT', async ({ page, browser, request }) => {
  // Accounts are listed by email: this one comes first, before those of earlier runs.
  const email = `0-${String(Number.MAX_SAFE_INTEGER - Date.now())}@example.com`;
  await request.post('/api/v1/users', { data: { email, password: PASSWORD } });

  await logInAsAdmin(page);
  await page.getByRole('link', { name: 'Accounts' }).click();
  await page.getByRole('combobox', { name: `Role of ${email}` }).click();
  await page.getByRole('option', { name: 'AGENT' }).click();
  await expect(page.getByText(`${email} is now AGENT`)).toBeVisible();

  const agentPage = await browser.newPage();
  await logIn(agentPage, email, PASSWORD);
  await agentPage.getByRole('link', { name: 'My account' }).click();
  await expect(agentPage.getByRole('main')).toContainText('AGENT');
  await expect(agentPage.getByRole('link', { name: 'Accounts' })).toBeHidden();
  await agentPage.close();
});
