import { describe, expect, it } from 'vitest';

import { rolesFromAccessToken } from './roles';

function base64url(text: string): string {
  const binary = String.fromCharCode(...new TextEncoder().encode(text));
  return btoa(binary).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '');
}

function tokenWith(payload: unknown): string {
  return `${base64url('{"alg":"none"}')}.${base64url(JSON.stringify(payload))}.signature`;
}

describe('rolesFromAccessToken', () => {
  it('reads a single role', () => {
    expect(rolesFromAccessToken(tokenWith({ realm_access: { roles: ['admin'] } }))).toEqual([
      'admin',
    ]);
  });

  it('reads several roles', () => {
    expect(
      rolesFromAccessToken(tokenWith({ realm_access: { roles: ['admin', 'company'] } })),
    ).toEqual(['admin', 'company']);
  });

  it('drops role names the console does not know and repeated roles', () => {
    expect(
      rolesFromAccessToken(
        tokenWith({ realm_access: { roles: ['offline_access', 'shopper', 'shopper', 'Admin'] } }),
      ),
    ).toEqual(['shopper']);
  });

  it('returns no roles when realm_access is missing', () => {
    expect(rolesFromAccessToken(tokenWith({ sub: 'u1' }))).toEqual([]);
  });

  it('returns no roles when realm_access is not an object', () => {
    expect(rolesFromAccessToken(tokenWith({ realm_access: 'admin' }))).toEqual([]);
    expect(rolesFromAccessToken(tokenWith({ realm_access: null }))).toEqual([]);
  });

  it('returns no roles when roles is not an array', () => {
    expect(rolesFromAccessToken(tokenWith({ realm_access: { roles: 'admin' } }))).toEqual([]);
    expect(rolesFromAccessToken(tokenWith({ realm_access: { roles: { 0: 'admin' } } }))).toEqual(
      [],
    );
  });

  it('keeps only the valid strings of a mixed roles array', () => {
    expect(
      rolesFromAccessToken(
        tokenWith({ realm_access: { roles: [1, null, 'customer', {}, 'company'] } }),
      ),
    ).toEqual(['customer', 'company']);
  });

  it('returns no roles for a payload that is JSON but not an object', () => {
    expect(rolesFromAccessToken(tokenWith(['admin']))).toEqual([]);
    expect(rolesFromAccessToken(tokenWith(null))).toEqual([]);
    expect(rolesFromAccessToken(tokenWith('admin'))).toEqual([]);
  });

  it('decodes a payload whose length needs base64 padding repair', () => {
    for (const filler of ['a', 'ab', 'abc', 'abcd']) {
      const token = tokenWith({ n: filler, realm_access: { roles: ['admin'] } });
      expect(rolesFromAccessToken(token)).toEqual(['admin']);
    }
  });

  it('decodes a payload with non-ASCII text', () => {
    expect(
      rolesFromAccessToken(
        tokenWith({ name: 'Šašavi Đuro', realm_access: { roles: ['company'] } }),
      ),
    ).toEqual(['company']);
  });

  it.each([
    ['too few parts', 'abc.def'],
    ['too many parts', 'a.b.c.d'],
    ['invalid base64url', 'a.%%%.c'],
    ['a payload that is not JSON', `a.${base64url('not json')}.c`],
    ['the empty string', ''],
  ])('returns no roles without throwing for %s', (_label, token) => {
    expect(rolesFromAccessToken(token)).toEqual([]);
  });
});
