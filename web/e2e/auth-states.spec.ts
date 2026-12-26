import { expect, test } from '@playwright/test';

import { signIn, signInAsCustomer, signInButton } from './helpers';

// Credentials come only from E2E_* variables (the bootstrap users of the local stack, plus a self-registered
// customer); nothing is committed. A test whose variables are missing is skipped, never silently passed.
const company = {
  email: process.env.E2E_COMPANY_EMAIL,
  password: process.env.E2E_COMPANY_PASSWORD,
};
const customer = {
  email: process.env.E2E_CUSTOMER_EMAIL,
  password: process.env.E2E_CUSTOMER_PASSWORD,
};
const admin = {
  email: process.env.E2E_ADMIN_EMAIL,
  password: process.env.E2E_ADMIN_PASSWORD,
};

const hasCompany = Boolean(company.email && company.password);
const hasCustomer = Boolean(customer.email && customer.password);
const hasAdmin = Boolean(admin.email && admin.password);

// Catalog text (web/src/i18n/en.json and bs.json).
const en = {
  profileTitle: 'Your profile',
  notAvailable: 'Not available',
  signInError: 'Sign-in did not complete. Please try again.',
  networkError: 'The service could not be reached. Check your connection and try again.',
};

test.describe('role views', () => {
  test('company user signs in and sees the own name, email and the Company role', async ({
    page,
  }) => {
    test.skip(!hasCompany, 'Set E2E_COMPANY_EMAIL and E2E_COMPANY_PASSWORD');
    await signIn(page, company);

    await expect(page.getByRole('heading', { name: en.profileTitle })).toBeVisible();
    await expect(page.getByText(company.email ?? '', { exact: true })).toBeVisible();
    // The Role row shows the Company role and not the Administrator role.
    await expect(page.getByRole('definition').filter({ hasText: /^Company$/ })).toBeVisible();
    await expect(page.getByText('Administrator', { exact: true })).toHaveCount(0);
    // The Name row is filled with something (the account's display name).
    const nameValue = page
      .locator('dt', { hasText: /^Name$/ })
      .locator('xpath=following-sibling::dd[1]');
    await expect(nameValue).not.toBeEmpty();
    expect(new URL(page.url()).search).toBe('');
  });

  test('company and admin see different roles (the role row is not a constant)', async ({
    page,
  }) => {
    test.skip(!hasAdmin, 'Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD');
    await signIn(page, admin);

    await expect(page.getByRole('heading', { name: en.profileTitle })).toBeVisible();
    await expect(page.getByRole('definition').filter({ hasText: /^Administrator$/ })).toBeVisible();
    await expect(page.getByRole('definition').filter({ hasText: /^Company$/ })).toHaveCount(0);
  });

  test('a customer account on the web lands on the not-available page, no profile data', async ({
    page,
  }) => {
    test.skip(!hasCustomer, 'Set E2E_CUSTOMER_EMAIL and E2E_CUSTOMER_PASSWORD');
    await signInAsCustomer(page, customer);

    await expect(page.getByRole('heading', { name: en.notAvailable })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Sign out' })).toBeVisible();
    await expect(page.getByRole('heading', { name: en.profileTitle })).toHaveCount(0);
    await expect(page.getByRole('definition')).toHaveCount(0);
    // The customer's own role label is never rendered as profile data either.
    await expect(page.getByText('Customer', { exact: true })).toHaveCount(0);
  });
});

test.describe('failed sign-in callback', () => {
  test('a clean visit shows no sign-in error', async ({ page }) => {
    await page.goto('/');

    await expect(signInButton(page)).toBeVisible();
    await expect(page.getByRole('alert')).toHaveCount(0);
  });

  test('access_denied callback: params are stripped, the error shows once and is not replayed on reload', async ({
    page,
  }) => {
    await page.goto('/?error=access_denied&error_description=denied&state=not-a-real-state');

    const alert = page.getByRole('alert');
    await expect(alert).toHaveCount(1);
    await expect(alert).toHaveText(en.signInError);
    await expect(signInButton(page)).toBeVisible();
    // WR-01: the error parameters no longer sit in the address bar.
    await expect.poll(() => new URL(page.url()).search).toBe('');

    await page.reload();

    await expect(signInButton(page)).toBeVisible();
    await expect(page.getByRole('alert')).toHaveCount(0);
    expect(new URL(page.url()).search).toBe('');
  });
});

test.describe('profile request failures', () => {
  test('API unreachable: the localized network error shows with a retry button', async ({
    page,
  }) => {
    test.skip(!hasAdmin, 'Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD');
    await page.route('**/api/me', (route) => route.abort('failed'));
    await signIn(page, admin);

    await expect(page.getByRole('alert')).toHaveText(en.networkError);
    await expect(page.getByRole('button', { name: 'Try again' })).toBeVisible();
    await expect(page.getByRole('heading', { name: en.profileTitle })).toHaveCount(0);
    // The server's own text is never shown; the user can still leave.
    await expect(page.getByRole('button', { name: 'Sign out' })).toBeVisible();
  });

  test('retry after the API comes back shows the profile', async ({ page }) => {
    test.skip(!hasAdmin, 'Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD');
    await page.route('**/api/me', (route) => route.abort('failed'));
    await signIn(page, admin);
    await expect(page.getByRole('alert')).toHaveText(en.networkError);

    await page.unroute('**/api/me');
    await page.getByRole('button', { name: 'Try again' }).click();

    await expect(page.getByRole('heading', { name: en.profileTitle })).toBeVisible();
    await expect(page.getByRole('alert')).toHaveCount(0);
  });

  test('a 401 from /api/me returns the user to the sign-in page', async ({ page }) => {
    test.skip(!hasAdmin, 'Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD');
    await page.route('**/api/me', (route) =>
      route.fulfill({ status: 401, contentType: 'application/problem+json', body: '{}' }),
    );
    await signIn(page, admin);

    await expect(signInButton(page)).toBeVisible();
    await expect(page.getByRole('heading', { name: en.profileTitle })).toHaveCount(0);
    // Known gap IN-04 (01-REVIEW-web.md): the app drops the session silently. The sign-in page shows no message
    // that the session ended, so no alert is expected here. If a message is added, change this assertion.
    await expect(page.getByRole('alert')).toHaveCount(0);
    await expect(page.getByText(/session has ended/i)).toHaveCount(0);
  });

  test('a 403 from /api/me shows the forbidden message and keeps the user signed in', async ({
    page,
  }) => {
    test.skip(!hasAdmin, 'Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD');
    await page.route('**/api/me', (route) =>
      route.fulfill({ status: 403, contentType: 'application/problem+json', body: '{}' }),
    );
    await signIn(page, admin);

    await expect(page.getByRole('alert')).toHaveText(
      'Your account is not allowed to view this information.',
    );
    await expect(page.getByRole('button', { name: 'Sign out' })).toBeVisible();
    await expect(signInButton(page)).toHaveCount(0);
  });
});

test.describe('language', () => {
  test('switching to Bosnian shows the Bosnian sign-in strings, switching back restores English', async ({
    page,
  }) => {
    await page.goto('/');
    await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');

    await page.getByRole('button', { name: 'Bosanski' }).click();

    await expect(page.getByRole('heading', { name: 'Prijava' })).toBeVisible();
    await expect(page.getByText('Prijavite se u My Award konzolu.')).toBeVisible();
    await expect(page.getByRole('button', { name: 'Prijava putem Googlea' })).toBeVisible();
    await expect(page.getByRole('group', { name: 'Jezik' })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('lang', 'bs');
    await expect(page.getByText('Sign in to the My Award console.')).toHaveCount(0);

    await page.getByRole('button', { name: 'English' }).click();
    await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();
    await expect(page.getByText('Prijavite se u My Award konzolu.')).toHaveCount(0);
  });

  test('the signed-in profile is shown in Bosnian after the switch', async ({ page }) => {
    test.skip(!hasAdmin, 'Set E2E_ADMIN_EMAIL and E2E_ADMIN_PASSWORD');
    await signIn(page, admin);
    await expect(page.getByRole('heading', { name: en.profileTitle })).toBeVisible();

    await page.getByRole('button', { name: 'Bosanski' }).click();

    await expect(page.getByRole('heading', { name: 'Vaš profil' })).toBeVisible();
    await expect(page.getByText('Uloga', { exact: true })).toBeVisible();
    await expect(page.getByRole('definition').filter({ hasText: /^Administrator$/ })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Odjava' })).toBeVisible();
    await expect(page.getByRole('heading', { name: en.profileTitle })).toHaveCount(0);
  });

  test('a Bosnian browser starts in Bosnian', async ({ browser }) => {
    const context = await browser.newContext({ locale: 'bs-BA' });
    const page = await context.newPage();
    await page.goto('/');

    await expect(page.getByRole('heading', { name: 'Prijava' })).toBeVisible();
    await context.close();
  });
});
