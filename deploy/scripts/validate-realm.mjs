// Static validator for the Keycloak realm import file (Node built-ins only).
// CLI: node deploy/scripts/validate-realm.mjs [--production] [path]   (default: deploy/keycloak/myaward-realm.json)
// Library: import { validateRealm } from './validate-realm.mjs'; validateRealm(realm, { production }) returns string[].
// --production adds the rules that the local development realm file deliberately does not meet; run it on the realm file
// that a non-local environment imports. See docs/KEYCLOAK-HARDENING.md. The production rules are:
//   verifyEmail true and sslRequired external or all (the local stack has no SMTP server), smtpServer configured, and
//   no enabled identity provider whose clientId or clientSecret is missing, empty, the unset marker or a placeholder
//   whose default is empty or the unset marker (the local file imports Google enabled with the unset default so the
//   local stack starts without credentials; a non-local realm must not carry that state).
// Each rule encodes a trap found in research (01-RESEARCH.md Pitfalls 1 to 4) or a threat in the plan.

import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const ROLES = ['admin', 'company', 'customer', 'shopper'];
const PUBLIC_CLIENTS = ['myaward-ui', 'myaward-customer', 'myaward-shopper'];
const SCOPE_MAPPINGS = { 'myaward-customer': ['customer'], 'myaward-shopper': ['shopper'], 'myaward-ui': ['admin', 'company'] };
const BACKEND_CLIENT = 'myaward-backend';
const MIN_PASSWORD_LENGTH = 12; // equals BootstrapRunner.MIN_PASSWORD_LENGTH
const MAX_SSO_IDLE_SECONDS = 30 * 24 * 3600;
const MAX_SSO_LIFESPAN_SECONDS = 90 * 24 * 3600;
const BACKEND_REALM_MGMT_ROLES = ['manage-users', 'query-users', 'view-realm', 'view-users'];
const SECRET_KEYS = new Set(['secret', 'clientSecret', 'registrationAccessToken', 'password', 'privateKey']);
const PLACEHOLDER = /^\$\{[A-Za-z0-9_.]+(:[^}]*)?\}$/;
const UNSET_MARKER = 'unset';
const ABSOLUTE_URI = /^([a-zA-Z][a-zA-Z0-9+.-]*):\/\/([^/]*)(.*)$/;

const sorted = (list) => [...(list ?? [])].sort();
const same = (a, b) => JSON.stringify(sorted(a)) === JSON.stringify(sorted(b));

/** Why a provider credential is a placeholder rather than a real value, or null when it can be a real one. */
function placeholderCredentialProblem(value) {
  if (typeof value !== 'string') return 'is missing';
  const text = value.trim();
  if (text === '') return 'is empty';
  if (text.toLowerCase() === UNSET_MARKER) return 'is the unset marker';
  if (PLACEHOLDER.test(text)) {
    const separator = text.indexOf(':');
    if (separator >= 0) {
      const fallback = text.slice(separator + 1, -1).trim();
      if (fallback === '') return 'is a placeholder with an empty default';
      if (fallback.toLowerCase() === UNSET_MARKER) return 'is a placeholder with the unset marker as default';
    }
  }
  return null;
}

function redirectErrors(clientId, uri) {
  const match = ABSOLUTE_URI.exec(uri);
  if (!match) return [`${clientId}: redirect URI "${uri}" is not an absolute URI (no relative or bare wildcard URIs)`];
  const [, scheme, host, path] = match;
  const errors = [];
  if (host.includes('*')) errors.push(`${clientId}: redirect URI "${uri}" has a wildcard host`);
  if (!['http', 'https'].includes(scheme.toLowerCase()) && uri.includes('*')) {
    errors.push(`${clientId}: redirect URI "${uri}" of a custom scheme must be exact (no wildcard)`);
  }
  if (path.includes('*') && !path.endsWith('/*')) errors.push(`${clientId}: redirect URI "${uri}" wildcard is allowed only as a trailing /*`);
  return errors;
}

function checkPublicClient(client, errors) {
  const id = client.clientId;
  const expect = (cond, msg) => { if (!cond) errors.push(`${id}: ${msg}`); };
  expect(client.publicClient === true, 'must be a public client');
  expect(client.standardFlowEnabled === true, 'standard flow must be enabled');
  expect(client.implicitFlowEnabled !== true, 'implicit flow must be disabled');
  expect(client.directAccessGrantsEnabled !== true, 'direct access grants (password grant) must be disabled');
  expect(client.serviceAccountsEnabled !== true, 'service accounts must be disabled on a public client');
  expect(client.fullScopeAllowed === false, 'fullScopeAllowed must be false');
  expect(client.attributes?.['pkce.code.challenge.method'] === 'S256', 'PKCE method must be S256');
  const audience = (client.protocolMappers ?? []).find(
    (m) => m.protocolMapper === 'oidc-audience-mapper' && m.config?.['included.custom.audience'] === 'myaward-api'
      && m.config?.['access.token.claim'] === 'true',
  );
  expect(Boolean(audience), 'missing oidc-audience-mapper for myaward-api on the access token');
  expect(Array.isArray(client.redirectUris) && client.redirectUris.length > 0, 'redirectUris must not be empty');
  for (const uri of client.redirectUris ?? []) errors.push(...redirectErrors(id, uri));
  for (const origin of client.webOrigins ?? []) {
    if (origin === '*') errors.push(`${id}: webOrigins must not be "*"`);
  }
  const logout = client.attributes?.['post.logout.redirect.uris'];
  if (logout) for (const uri of logout.split('##')) errors.push(...redirectErrors(id, uri));
}

function checkBackendClient(realm, client, errors) {
  const expect = (cond, msg) => { if (!cond) errors.push(`${BACKEND_CLIENT}: ${msg}`); };
  expect(client.publicClient === false, 'must be a confidential client');
  expect(client.serviceAccountsEnabled === true, 'service accounts must be enabled');
  expect(client.standardFlowEnabled !== true, 'standard flow must be disabled');
  expect(client.directAccessGrantsEnabled !== true, 'direct access grants must be disabled');
  expect(client.fullScopeAllowed === false, 'fullScopeAllowed must be false');
  expect((client.defaultClientScopes ?? []).includes('kc-admin-api'), 'defaultClientScopes must contain kc-admin-api (Keycloak 26.8.2 admin API returns 401 without it)');
  // Deviation (smoke-unset-secret.mjs): with the variable unset, Keycloak keeps the placeholder text as the
  // secret and it authenticates. So the file carries no secret at all; set-backend-secret.mjs sets it after import.
  expect(!('secret' in client), 'must not carry a secret field (the placeholder text authenticates when the variable is unset); set it after import');
  const mgmt = (realm.clientScopeMappings?.['realm-management'] ?? []).filter((m) => m.client === BACKEND_CLIENT);
  const granted = mgmt.flatMap((m) => m.roles ?? []);
  expect(same(granted, BACKEND_REALM_MGMT_ROLES), `realm-management clientScopeMappings must be exactly ${BACKEND_REALM_MGMT_ROLES.join(', ')} (403 from the admin API without them), found [${sorted(granted).join(', ')}]`);
}

function walk(node, path, visit) {
  visit(node, path);
  if (Array.isArray(node)) node.forEach((item, i) => walk(item, `${path}[${i}]`, visit));
  else if (node && typeof node === 'object') for (const [k, v] of Object.entries(node)) walk(v, `${path}.${k}`, visit);
}

export function validateRealm(realm, { production = false } = {}) {
  const errors = [];
  const err = (msg) => errors.push(msg);

  // Production only (review WR-03): with open self-registration and no email proof, anyone can pre-claim an address and
  // the account is later linked to the real owner's Google sign-in. The local file keeps verifyEmail false because the
  // local stack has no SMTP server, so a self-registered user could never finish signing in.
  if (production) {
    if (realm.verifyEmail !== true) err('production: verifyEmail must be true (configure SMTP for the realm first)');
    if (!['external', 'all'].includes(realm.sslRequired)) err('production: sslRequired must be external or all');
    if (!realm.smtpServer || typeof realm.smtpServer !== 'object' || !realm.smtpServer.host) {
      err('production: smtpServer must be configured, otherwise verifyEmail locks every new customer out');
    }
    // The local file imports Google enabled with `${GOOGLE_CLIENT_ID:unset}`: the local stack starts without credentials
    // and the sign-in button reaches a Google error page. In a non-local realm that is a live provider that cannot work.
    for (const provider of realm.identityProviders ?? []) {
      if (provider.enabled === false) continue;
      for (const key of ['clientId', 'clientSecret']) {
        const problem = placeholderCredentialProblem(provider.config?.[key]);
        if (problem) {
          err(`production: identity provider ${provider.alias}: config.${key} ${problem}; it must not be empty or the unset marker (real credentials come through a placeholder without that default, or import the provider disabled)`);
        }
      }
    }
  }

  if (realm.realm !== 'myaward') err(`realm must be "myaward", found "${realm.realm}"`);
  if (realm.bruteForceProtected !== true) err('bruteForceProtected must be true');
  if (!(typeof realm.accessTokenLifespan === 'number' && realm.accessTokenLifespan <= 900)) err('accessTokenLifespan must be at most 900 seconds');

  // Refresh tokens of the public clients rotate on every use and cannot be replayed (review WR-01); sessions are bounded.
  if (realm.revokeRefreshToken !== true) err('revokeRefreshToken must be true (public clients: a stolen refresh token must not be reusable)');
  if (realm.refreshTokenMaxReuse !== 0) err('refreshTokenMaxReuse must be 0');
  if (!(typeof realm.ssoSessionIdleTimeout === 'number' && realm.ssoSessionIdleTimeout > 0 && realm.ssoSessionIdleTimeout <= MAX_SSO_IDLE_SECONDS)) {
    err(`ssoSessionIdleTimeout must be set and at most ${MAX_SSO_IDLE_SECONDS} seconds`);
  }
  if (!(typeof realm.ssoSessionMaxLifespan === 'number' && realm.ssoSessionMaxLifespan > 0 && realm.ssoSessionMaxLifespan <= MAX_SSO_LIFESPAN_SECONDS)) {
    err(`ssoSessionMaxLifespan must be set and at most ${MAX_SSO_LIFESPAN_SECONDS} seconds`);
  }

  // Password policy for the open self-registration (review WR-02): at least as strict as the bootstrap rule
  // (BootstrapRunner.MIN_PASSWORD_LENGTH = 12), and never the username or the email.
  const policy = typeof realm.passwordPolicy === 'string' ? realm.passwordPolicy : '';
  const length = /(?:^|\s)length\((\d+)\)/.exec(policy);
  if (!length || Number(length[1]) < MIN_PASSWORD_LENGTH) err(`passwordPolicy must contain length(n) with n of at least ${MIN_PASSWORD_LENGTH}`);
  for (const clause of ['notUsername', 'notEmail']) {
    if (!new RegExp(`(?:^|\\s)${clause}(?:\\(|\\s|$)`).test(policy)) err(`passwordPolicy must contain ${clause}`);
  }

  // Roles and the default role (Pitfall 2)
  const roleNames = (realm.roles?.realm ?? []).map((r) => r.name);
  if (!same(roleNames, ROLES)) err(`realm roles must be exactly ${ROLES.join(', ')}, found [${sorted(roleNames).join(', ')}]`);
  if (roleNames.some((n) => n.startsWith('default-roles-'))) err('realm must not declare a role named default-roles-* (import renames it)');
  if (!Array.isArray(realm.defaultRoles) || !same(realm.defaultRoles, ['customer'])) err('defaultRoles must be exactly ["customer"] (legacy field)');
  if ('defaultRole' in realm) err('the defaultRole composite must not be used (import drops customer silently)');

  // Accounts created by the backend are marked by membership of this group; the backend reconciles roles only for
  // members, so an account it did not create (a pre-registration of a staff email) is never elevated (review CR-02).
  const groupNames = (realm.groups ?? []).map((g) => g.name);
  if (!same(groupNames, ['backend-provisioned'])) err(`realm groups must be exactly backend-provisioned, found [${sorted(groupNames).join(', ')}]`);
  for (const g of realm.groups ?? []) {
    if ((g.realmRoles ?? []).length > 0 || (g.subGroups ?? []).length > 0) err(`group ${g.name} must carry no role mapping and no subgroup (it is only a marker)`);
  }

  // Clients
  const clients = realm.clients ?? [];
  const byId = Object.fromEntries(clients.map((c) => [c.clientId, c]));
  const expectedIds = [...PUBLIC_CLIENTS, BACKEND_CLIENT];
  if (!same(clients.map((c) => c.clientId), expectedIds)) err(`clients must be exactly ${expectedIds.join(', ')}`);
  for (const id of PUBLIC_CLIENTS) if (byId[id]) checkPublicClient(byId[id], errors);
  if (byId[BACKEND_CLIENT]) checkBackendClient(realm, byId[BACKEND_CLIENT], errors);

  // Scope mappings (D-02 role isolation)
  const scopeMappings = realm.scopeMappings ?? [];
  for (const [client, roles] of Object.entries(SCOPE_MAPPINGS)) {
    const granted = scopeMappings.filter((m) => m.client === client).flatMap((m) => m.roles ?? []);
    if (!same(granted, roles)) err(`scopeMappings for ${client} must be exactly [${roles.join(', ')}], found [${sorted(granted).join(', ')}]`);
  }
  for (const m of scopeMappings) if (!(m.client in SCOPE_MAPPINGS)) err(`unexpected scopeMappings entry for ${m.client ?? m.clientScope}`);

  // Users: only the service account, no credentials (D-05)
  const users = realm.users ?? [];
  for (const u of users) {
    if (u.username !== 'service-account-myaward-backend') err(`user "${u.username}" must not be in the realm file (only the service account)`);
  }
  if (!users.some((u) => u.username === 'service-account-myaward-backend')) err('service account user service-account-myaward-backend is missing');

  // Identity providers (D-04): Google only
  const idps = realm.identityProviders ?? [];
  if (!same(idps.map((p) => p.alias), ['google'])) err('identityProviders must contain exactly google (Facebook and Apple are deferred)');
  for (const p of idps) {
    if (p.trustEmail === true) err(`identity provider ${p.alias}: trustEmail must be false`);
  }

  // Secrets, credentials and hosts anywhere in the file
  walk(realm, '$', (node, path) => {
    if (node && typeof node === 'object' && !Array.isArray(node)) {
      if ('credentials' in node) err(`${path}: a credentials key must not appear in the realm file`);
      for (const [k, v] of Object.entries(node)) {
        if (SECRET_KEYS.has(k) && typeof v === 'string' && !PLACEHOLDER.test(v)) err(`${path}.${k}: a secret must be a \${...} placeholder, not a literal`);
        if (SECRET_KEYS.has(k) && typeof v !== 'string') err(`${path}.${k}: a secret must be a \${...} placeholder string`);
      }
    }
    if (typeof node === 'string') {
      for (const m of node.matchAll(/https?:\/\/([^/\s#:]+)/g)) {
        if (m[1] !== 'localhost') err(`${path}: host "${m[1]}" is not allowed (only localhost)`);
      }
    }
  });

  return errors;
}

const isMain = process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
  const defaultPath = resolve(dirname(fileURLToPath(import.meta.url)), '../keycloak/myaward-realm.json');
  const args = process.argv.slice(2);
  const production = args.includes('--production');
  const positional = args.find((a) => !a.startsWith('--'));
  const path = positional ? resolve(positional) : defaultPath;
  let realm;
  try {
    realm = JSON.parse(readFileSync(path, 'utf8'));
  } catch (error) {
    console.error(`cannot read realm file ${path}: ${error.message}`);
    process.exit(1);
  }
  const errors = validateRealm(realm, { production });
  if (errors.length > 0) {
    for (const e of errors) console.error(`FAIL ${e}`);
    process.exit(1);
  }
  console.log(`PASS realm file ${path} satisfies every ${production ? 'production ' : ''}rule`);
}
