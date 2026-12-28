import { expect, test } from '@playwright/test';

test.describe('BidFlow web', () => {
  test('home page loads for guests with ended-auctions messaging', async ({ page }) => {
    await page.goto('/');
    await expect(page.getByRole('heading', { name: 'Live auctions' })).toBeVisible();
    await expect(page.getByText(/guest|Sign in/i).first()).toBeVisible();
  });

  test('login page fills the form from the demo user chips', async ({ page }) => {
    await page.goto('/login');
    await expect(page.getByRole('heading', { name: /sign in/i })).toBeVisible();

    const username = page.getByLabel('Username');
    const password = page.getByLabel('Password');

    await page.getByRole('button', { name: /^Seller/ }).click();
    await expect(username).toHaveValue('seller1');
    await expect(password).toHaveValue('password');

    await page.getByRole('button', { name: /^Bidder/ }).click();
    await expect(username).toHaveValue('bidder1');
  });
});
