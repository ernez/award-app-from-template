import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach, vi } from 'vitest';

import '../i18n';

// Public OIDC settings that src/config.ts requires; the values are test fixtures, not real endpoints.
vi.stubEnv('VITE_OIDC_AUTHORITY', 'http://idp.test/realms/test');
vi.stubEnv('VITE_OIDC_CLIENT_ID', 'test-client');

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});
