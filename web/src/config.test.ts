import { afterEach, describe, expect, it, vi } from 'vitest';

describe('config', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.resetModules();
  });

  it('exports the public OIDC settings from the environment', async () => {
    vi.stubEnv('VITE_OIDC_AUTHORITY', 'http://idp.example/realms/r');
    vi.stubEnv('VITE_OIDC_CLIENT_ID', 'web-client');
    vi.resetModules();

    const config = await import('./config');

    expect(config.oidcAuthority).toBe('http://idp.example/realms/r');
    expect(config.oidcClientId).toBe('web-client');
  });

  it.each(['VITE_OIDC_AUTHORITY', 'VITE_OIDC_CLIENT_ID'])(
    'fails at startup with a clear message when %s is missing',
    async (name) => {
      vi.stubEnv('VITE_OIDC_AUTHORITY', 'http://idp.example/realms/r');
      vi.stubEnv('VITE_OIDC_CLIENT_ID', 'web-client');
      vi.stubEnv(name, '');
      vi.resetModules();

      await expect(import('./config')).rejects.toThrow(`Missing ${name}`);
    },
  );
});
