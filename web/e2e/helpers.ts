import { expect, type Page } from '@playwright/test';

export type Credentials = { email?: string; password?: string };

export const signInButton = (page: Page) =>
  page.getByRole('button', { name: 'Sign in', exact: true });

export async function startSignIn(page: Page) {
  await page.goto('/');
  await signInButton(page).click();
}

export async function fillKeycloakForm(page: Page, email: string, password: string) {
  await page.locator('#username').fill(email);
  await page.locator('#password').fill(password);
  await page.locator('#kc-login').click();
}

export async function signIn(page: Page, user: Credentials) {
  await startSignIn(page);
  await fillKeycloakForm(page, user.email ?? '', user.password ?? '');
}

/**
 * A Customer has no bootstrap account: customers register themselves on the Keycloak login page. The helper signs in
 * with the E2E_CUSTOMER_* account and, when Keycloak does not know it yet, registers it through the public Register
 * form first. Credentials come only from the environment; nothing about the account is committed.
 */
export async function signInAsCustomer(page: Page, user: Credentials) {
  const email = user.email ?? '';
  const password = user.password ?? '';
  await startSignIn(page);
  await fillKeycloakForm(page, email, password);

  const notAvailable = page.getByRole('heading', { name: 'Not available' });
  const rejected = page.getByText(/invalid username or password/i);
  await expect(notAvailable.or(rejected)).toBeVisible();
  if (await notAvailable.isVisible()) {
    return;
  }

  await page.getByRole('link', { name: 'Register' }).click();
  await page.locator('#firstName').fill('E2E');
  await page.locator('#lastName').fill('Customer');
  await page.locator('#email').fill(email);
  await page.locator('#password').fill(password);
  await page.locator('#password-confirm').fill(password);
  await page.getByRole('button', { name: 'Register' }).click();
}
