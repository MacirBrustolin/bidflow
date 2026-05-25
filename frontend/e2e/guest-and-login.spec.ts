import { expect, test } from '@playwright/test';

test.describe('BidFlow web', () => {
  test('home page loads for guests with ended-auctions messaging', async ({ page }) => {
    await page.goto('/');
    await expect(page.getByRole('heading', { name: 'Live auctions' })).toBeVisible();
    await expect(page.getByText(/guest|Sign in/i).first()).toBeVisible();
  });

  test('login page shows demo users', async ({ page }) => {
    await page.goto('/login');
    await expect(page.getByRole('heading', { name: /sign in/i })).toBeVisible();
    await expect(page.getByText('seller1')).toBeVisible();
    await expect(page.getByText('bidder1')).toBeVisible();
  });
});
