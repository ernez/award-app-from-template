export const ROLES = ['admin', 'company', 'shopper', 'customer'] as const;
export type Role = (typeof ROLES)[number];

function isRole(value: unknown): value is Role {
  return typeof value === 'string' && (ROLES as readonly string[]).includes(value);
}

function decodePayload(token: string): unknown {
  const parts = token.split('.');
  if (parts.length !== 3) {
    return undefined;
  }
  try {
    const base64 = (parts[1] ?? '').replaceAll('-', '+').replaceAll('_', '/');
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
    const bytes = Uint8Array.from(atob(padded), (char) => char.charCodeAt(0));
    return JSON.parse(new TextDecoder().decode(bytes));
  } catch {
    return undefined;
  }
}

/**
 * Reads `realm_access.roles` from the payload of an access token and keeps the roles this product knows.
 *
 * The signature is NOT verified here: the result decides only which screen to show. Every API call is
 * authorised by the server from the validated token, so a forged token gains nothing but a different page.
 * Any token that cannot be read gives an empty list.
 */
export function rolesFromAccessToken(token: string): Role[] {
  const payload = decodePayload(token);
  if (typeof payload !== 'object' || payload === null) {
    return [];
  }
  const realmAccess = (payload as { realm_access?: unknown }).realm_access;
  if (typeof realmAccess !== 'object' || realmAccess === null) {
    return [];
  }
  const roles = (realmAccess as { roles?: unknown }).roles;
  if (!Array.isArray(roles)) {
    return [];
  }
  return [...new Set(roles.filter(isRole))];
}
