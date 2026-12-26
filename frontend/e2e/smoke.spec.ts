import { expect, test } from '@playwright/test';

test('the page loads without breaking its Content Security Policy', async ({ page }) => {
  const errors: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error') {
      errors.push(message.text());
    }
  });

  await page.goto('/');

  await expect(page.getByRole('link', { name: 'TriageAI' })).toBeVisible();
  expect(errors).toEqual([]);
});
