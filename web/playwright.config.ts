import { defineConfig, devices } from '@playwright/test';

// The specs run against the local Compose stack (Keycloak) and the running backend; see e2e/signin.spec.ts.
const externalBaseUrl = process.env.E2E_BASE_URL;
const baseURL = externalBaseUrl ?? 'http://localhost:5173';

export default defineConfig({
  testDir: 'e2e',
  fullyParallel: false,
  retries: 0,
  reporter: [['list'], ['html', { open: 'never' }]],
  use: { baseURL, trace: 'on-first-retry' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], locale: 'en-US' } }],
  // Start the dev server only when no external target was named; reuse one that already runs.
  webServer: externalBaseUrl
    ? undefined
    : {
        command: 'npm run dev',
        url: baseURL,
        reuseExistingServer: true,
        env: {
          VITE_OIDC_AUTHORITY:
            process.env.VITE_OIDC_AUTHORITY ?? 'http://localhost:8080/realms/myaward',
          VITE_OIDC_CLIENT_ID: process.env.VITE_OIDC_CLIENT_ID ?? 'myaward-ui',
        },
      },
});
