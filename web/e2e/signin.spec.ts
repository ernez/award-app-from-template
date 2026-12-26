import { expect, test, type Page } from '@playwright/test';

// Credentials are the bootstrap users of deploy/.env; nothing is committed. Without them every test is skipped.
const admin = {
  email: process.env.E2E_ADMIN_EMAIL,
  password: process.env.E2E_ADMIN_PASSWORD,
};
const shopper = {
  email: process.env.E2E_SHOPPER_EMAIL,
  password: process.env.E2E_SHOPPER_PASSWORD,
};

test.skip(
  !admin.email || !admin.password || !shopper.email || !shopper.password,
  'Set E2E_ADMIN_EMAIL, E2E_ADMIN_PASSWORD, E2E_SHOPPER_EMAIL and E2E_SHOPPER_PASSWORD (bootstrap users of deploy/.env)',
);

async function startSignIn(page: Page) {
  await page.goto('/');
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
}

async function fillKeycloakForm(page: Page, email: string, password: string) {
  await page.locator('#username').fill(email);
  await page.locator('#password').fill(password);
  await page.locator('#kc-login').click();
}

async function signIn(page: Page, user: { email?: string; password?: string }) {
  await startSignIn(page);
  await fillKeycloakForm(page, user.email ?? '', user.password ?? '');
}

test('admin signs in through Keycloak and sees the own name, email and administrator role', async ({
  page,
}) => {
  await signIn(page, admin);

  await expect(page.getByRole('heading', { name: 'Your profile' })).toBeVisible();
  await expect(page.getByText(admin.email ?? '')).toBeVisible();
  await expect(page.getByText('Administrator')).toBeVisible();
  // The one-time code and state are gone from the address bar.
  expect(new URL(page.url()).search).toBe('');
});

test('shopper signs in on the web and sees the not-available page, no profile', async ({
  page,
}) => {
  await signIn(page, shopper);

  await expect(page.getByRole('heading', { name: 'Not available' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Your profile' })).toHaveCount(0);
  await expect(page.getByText(shopper.email ?? '')).toHaveCount(0);
});

test('sign-out returns to the sign-in page', async ({ page }) => {
  await signIn(page, admin);
  await expect(page.getByRole('heading', { name: 'Your profile' })).toBeVisible();

  await page.getByRole('button', { name: 'Sign out' }).click();

  await expect(page.getByRole('button', { name: 'Sign in', exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Your profile' })).toHaveCount(0);
});

test('a wrong password keeps the user on the Keycloak page with its error', async ({ page }) => {
  await startSignIn(page);
  await fillKeycloakForm(page, admin.email ?? '', `${admin.password ?? ''}-wrong`);

  await expect(page.locator('#kc-login')).toBeVisible();
  await expect(page.getByText(/invalid username or password/i)).toBeVisible();
  expect(page.url()).toContain('/realms/myaward/');
  await expect(page.getByRole('heading', { name: 'Your profile' })).toHaveCount(0);
});

test('after a reload the sign-in page shows and one click signs in again without a password', async ({
  page,
}) => {
  await signIn(page, admin);
  await expect(page.getByRole('heading', { name: 'Your profile' })).toBeVisible();

  // Tokens live in memory only, so a reload drops them; the Keycloak SSO cookie completes the next sign-in.
  await page.reload();
  await expect(page.getByRole('button', { name: 'Sign in', exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();

  await expect(page.getByRole('heading', { name: 'Your profile' })).toBeVisible();
  await expect(page.getByText(admin.email ?? '')).toBeVisible();
});
