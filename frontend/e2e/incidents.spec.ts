import { APIRequestContext, Page } from '@playwright/test';

import { expect, logIn, logInAsAdmin, PASSWORD, test, uniqueEmail } from './support';

/** Turns a new account into an AGENT with the ADMIN's own token, without using the interface. */
async function createAgent(page: Page, request: APIRequestContext): Promise<string> {
  const email = uniqueEmail();
  const response = await request.post('/api/v1/users', { data: { email, password: PASSWORD } });
  const { id } = (await response.json()) as { id: string };
  await logInAsAdmin(page);
  const token = await page.evaluate(() => {
    const session = JSON.parse(sessionStorage.getItem('triage-ai.session') ?? '{}') as {
      accessToken: string;
    };
    return session.accessToken;
  });
  const change = await request.put(`/api/v1/users/${id}/role`, {
    headers: { Authorization: `Bearer ${token}` },
    data: { role: 'AGENT' },
  });
  expect(change.ok()).toBe(true);
  return email;
}

test('AC-002-01, AC-002-05, AC-002-08, AC-004-06, AC-005-06, AC-007-06, AC-000-07: from the report to the resolution', async ({
  page,
  browser,
  request,
}) => {
  const adminPage = await browser.newPage();
  const agentEmail = await createAgent(adminPage, request);
  await adminPage.close();
  const reporterEmail = uniqueEmail();
  await request.post('/api/v1/users', { data: { email: reporterEmail, password: PASSWORD } });
  const word = `run${String(Date.now())}`;
  const title = `<b>Consumer</b> stops ${word}`;
  const description = '<img src="x" onerror="document.title = \'hacked\'">\nSecond line';

  await logIn(page, reporterEmail, PASSWORD);
  await page.getByRole('link', { name: 'Report an incident' }).click();
  await page.getByLabel('Title', { exact: true }).fill(title);
  await page.getByLabel('Description').fill(description);
  await page.getByRole('button', { name: 'Report' }).click();

  await expect(page.getByRole('heading', { name: title })).toBeVisible();
  await expect(page.getByText(description)).toBeVisible();
  await expect(page.getByRole('main').locator('img, b')).toHaveCount(0);
  await expect(page).toHaveTitle('Incident · TriageAI');
  const incidentUrl = page.url();

  const agentPage = await browser.newPage();
  await logIn(agentPage, agentEmail, PASSWORD);
  await agentPage.getByLabel('Words in the title or description').fill(`CONSUMER ${word}`);
  await agentPage.keyboard.press('Enter');
  await agentPage.getByRole('combobox', { name: 'Status' }).click();
  await agentPage.getByRole('option', { name: 'Open' }).click();
  await agentPage.getByRole('option', { name: 'In progress' }).click();
  await agentPage.keyboard.press('Escape');
  await expect(agentPage).toHaveURL(/status=OPEN&status=IN_PROGRESS/);

  await agentPage.reload();
  await expect(agentPage.getByLabel('Words in the title or description')).toHaveValue(
    `CONSUMER ${word}`,
  );
  await expect(agentPage.getByRole('combobox', { name: 'Status' })).toContainText(
    'Open, In progress',
  );
  await expect(agentPage.getByRole('table').getByRole('link')).toHaveCount(1);

  await agentPage.getByRole('link', { name: title }).click();
  await expect(agentPage.getByText(reporterEmail)).toBeVisible();

  // No model runs here, so the classification fails and the agent does it by hand.
  await expect(agentPage.getByText('The automatic classification failed.')).toBeVisible({
    timeout: 60_000,
  });
  await agentPage.getByRole('button', { name: 'Fill in by hand' }).click();
  await expect(agentPage.getByRole('combobox', { name: 'Type' })).toBeFocused();
  for (const [label, option] of [
    ['Type', 'Bug'],
    ['Component', 'Clients'],
    ['Priority', 'Minor'],
  ]) {
    await agentPage.getByRole('combobox', { name: label }).click();
    await agentPage.getByRole('option', { name: option }).click();
  }
  await agentPage.getByRole('button', { name: 'Save classification' }).click();
  await expect(agentPage.getByText('The classification is saved.')).toBeVisible();

  // Nor does the search of similar ones, and the rest of the page works.
  await expect(agentPage.getByText('The search is not ready')).toBeVisible();
  await expect(agentPage.getByRole('button', { name: 'Prepare again' })).toBeVisible({
    timeout: 60_000,
  });

  await agentPage.getByRole('button', { name: 'Resolve' }).click();
  await expect(agentPage.getByLabel('How was it solved?')).toBeFocused();
  await agentPage.keyboard.type('Increase the poll interval.');
  await agentPage.getByRole('button', { name: 'Mark as resolved' }).click();
  await expect(agentPage.getByText('The incident is resolved.')).toBeVisible();

  await agentPage.getByRole('link', { name: 'Dashboard' }).click();
  const resolved = agentPage.getByRole('row', { name: /^Resolved/ }).getByRole('link');
  const count = (await resolved.textContent())?.trim() ?? '';
  expect(Number(count)).toBeGreaterThan(0);
  await resolved.click();
  await expect(agentPage).toHaveURL(/status=RESOLVED&source=APPLICATION/);
  await expect(
    agentPage.getByRole('group', { name: 'Pages of incidents' }).getByText(`of ${count}`),
  ).toBeVisible();
  await agentPage.close();

  await page.goto(incidentUrl);
  await expect(page.getByText('Increase the poll interval.')).toBeVisible();
  await expect(page.getByText('Classified by an agent.')).toBeVisible();
  await expect(page.getByRole('link', { name: 'Edit' })).toBeHidden();
});
