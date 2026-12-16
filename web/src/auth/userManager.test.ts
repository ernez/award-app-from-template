import { User } from 'oidc-client-ts';
import { afterEach, describe, expect, it } from 'vitest';

import { userManager } from './userManager';

const SECRETS = ['secret-access-token', 'secret-id-token', 'secret-refresh-token'];

function storedText(storage: Storage): string {
  return Object.keys(storage)
    .map((key) => `${key}=${storage.getItem(key) ?? ''}`)
    .join('\n');
}

describe('userManager token storage', () => {
  afterEach(async () => {
    await userManager.removeUser();
    localStorage.clear();
    sessionStorage.clear();
  });

  it('keeps the signed-in user in memory and never writes token material to web storage', async () => {
    const user = new User({
      access_token: SECRETS[0] ?? '',
      id_token: SECRETS[1] ?? '',
      refresh_token: SECRETS[2] ?? '',
      token_type: 'Bearer',
      scope: 'openid profile email',
      profile: {
        sub: 'user-1',
        iss: 'http://idp.test',
        aud: 'test-client',
        exp: 9999999999,
        iat: 1,
      },
      expires_at: 9999999999,
    });

    await userManager.storeUser(user);

    // The session is usable ...
    expect((await userManager.getUser())?.access_token).toBe(SECRETS[0]);
    // ... and no web storage holds any part of it.
    for (const storage of [localStorage, sessionStorage]) {
      const text = storedText(storage);
      for (const secret of SECRETS) {
        expect(text).not.toContain(secret);
      }
      expect(text).not.toContain('user-1');
    }
  });

  it('does not find a user after it was removed', async () => {
    await userManager.removeUser();
    expect(await userManager.getUser()).toBeNull();
  });

  it('is configured for the code flow with the public client and a same-origin redirect', () => {
    expect(userManager.settings.response_type).toBe('code');
    expect(userManager.settings.client_id).toBe('test-client');
    expect(userManager.settings.redirect_uri).toBe(`${window.location.origin}/`);
    expect(userManager.settings.client_secret).toBeUndefined();
  });
});
