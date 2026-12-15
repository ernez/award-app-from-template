// Mutation tests for validate-realm.mjs: the real realm file must pass, and every rule must bite.
// Run: node --test deploy/scripts/
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { validateRealm } from './validate-realm.mjs';

const realmPath = resolve(dirname(fileURLToPath(import.meta.url)), '../keycloak/myaward-realm.json');
const original = JSON.parse(readFileSync(realmPath, 'utf8'));

function mutate(change) {
  const copy = structuredClone(original);
  change(copy);
  return copy;
}
const client = (realm, id) => realm.clients.find((c) => c.clientId === id);

// Asserts the mutated realm is rejected with an error matching the pattern.
function rejects(name, change, pattern) {
  test(`rejects: ${name}`, () => {
    const errors = validateRealm(mutate(change));
    assert.ok(errors.length > 0, `expected at least one error for "${name}", got none`);
    assert.ok(errors.some((e) => pattern.test(e)), `no error matched ${pattern}; errors were:\n${errors.join('\n')}`);
  });
}

test('accepts: the real realm file has no errors', () => {
  assert.deepEqual(validateRealm(original), []);
});

rejects('wildcard host in a redirect URI', (r) => { client(r, 'myaward-ui').redirectUris.push('http://*/*'); }, /wildcard host/);
rejects('bare wildcard redirect URI', (r) => { client(r, 'myaward-ui').redirectUris = ['*']; }, /not an absolute URI/);
rejects('wildcard in a custom-scheme redirect URI', (r) => { client(r, 'myaward-customer').redirectUris = ['pl.piomin.services.myaward.customer://*']; }, /custom scheme must be exact/);
rejects('fullScopeAllowed true on a public client', (r) => { client(r, 'myaward-shopper').fullScopeAllowed = true; }, /fullScopeAllowed must be false/);
rejects('direct grants on a public client', (r) => { client(r, 'myaward-ui').directAccessGrantsEnabled = true; }, /direct access grants/);
rejects('PKCE method removed', (r) => { delete client(r, 'myaward-customer').attributes['pkce.code.challenge.method']; }, /PKCE method must be S256/);
rejects('audience mapper removed', (r) => { client(r, 'myaward-shopper').protocolMappers = []; }, /oidc-audience-mapper/);
rejects('backend secret placeholder with a default value', (r) => { client(r, 'myaward-backend').secret = '${MYAWARD_BACKEND_CLIENT_SECRET:change-me}'; }, /must not carry a secret field/);
rejects('backend secret placeholder without a default (authenticates as literal text when unset)', (r) => { client(r, 'myaward-backend').secret = '${MYAWARD_BACKEND_CLIENT_SECRET}'; }, /must not carry a secret field/);
rejects('literal backend secret', (r) => { client(r, 'myaward-backend').secret = 'hunter2'; }, /not a literal/);
rejects('literal identity provider secret', (r) => { r.identityProviders[0].config.clientSecret = 'abc123'; }, /not a literal/);
rejects('defaultRole composite present', (r) => { r.defaultRole = { name: 'default-roles-myaward' }; }, /defaultRole composite/);
rejects('defaultRoles changed', (r) => { r.defaultRoles = ['customer', 'shopper']; }, /defaultRoles must be exactly/);
rejects('role named like the default-roles composite', (r) => { r.roles.realm.push({ name: 'default-roles-myaward' }); }, /default-roles-/);
rejects('kc-admin-api scope missing', (r) => { client(r, 'myaward-backend').defaultClientScopes = ['basic', 'roles']; }, /kc-admin-api/);
rejects('realm-management mapping missing', (r) => { delete r.clientScopeMappings['realm-management']; }, /realm-management clientScopeMappings/);
rejects('realm-management mapping too broad', (r) => { r.clientScopeMappings['realm-management'][0].roles.push('realm-admin'); }, /realm-management clientScopeMappings/);
rejects('extra user with credentials', (r) => { r.users.push({ username: 'alice@example.invalid', credentials: [{ type: 'password', value: 'x' }] }); }, /credentials key|must not be in the realm file/);
rejects('fifth realm role', (r) => { r.roles.realm.push({ name: 'auditor' }); }, /realm roles must be exactly/);
rejects('scope mapping widened for the customer client', (r) => { r.scopeMappings.find((m) => m.client === 'myaward-customer').roles.push('shopper'); }, /scopeMappings for myaward-customer/);
rejects('scope mapping missing for the shopper client', (r) => { r.scopeMappings = r.scopeMappings.filter((m) => m.client !== 'myaward-shopper'); }, /scopeMappings for myaward-shopper/);
rejects('brute force protection off', (r) => { r.bruteForceProtected = false; }, /bruteForceProtected/);
rejects('access token lifespan too long', (r) => { r.accessTokenLifespan = 3600; }, /accessTokenLifespan/);
rejects('Facebook identity provider added', (r) => { r.identityProviders.push({ alias: 'facebook', providerId: 'facebook', config: {} }); }, /exactly google/);
rejects('a real host in a redirect URI', (r) => { client(r, 'myaward-ui').redirectUris.push('https://app.example.com/*'); }, /not allowed \(only localhost\)/);
rejects('provisioned marker group removed (the backend would create it, but the file must declare it)', (r) => { delete r.groups; }, /realm groups must be exactly backend-provisioned/);
rejects('an extra realm group', (r) => { r.groups.push({ name: 'admins' }); }, /realm groups must be exactly/);
rejects('the marker group carries a role mapping (membership would then grant a role)', (r) => { r.groups[0].realmRoles = ['admin']; }, /only a marker/);
rejects('refresh token rotation off', (r) => { r.revokeRefreshToken = false; }, /revokeRefreshToken must be true/);
rejects('refresh token rotation absent', (r) => { delete r.revokeRefreshToken; }, /revokeRefreshToken must be true/);
rejects('refresh token reuse allowed', (r) => { r.refreshTokenMaxReuse = 2; }, /refreshTokenMaxReuse must be 0/);
rejects('unbounded session idle timeout', (r) => { r.ssoSessionIdleTimeout = 365 * 24 * 3600; }, /ssoSessionIdleTimeout/);
rejects('session idle timeout absent', (r) => { delete r.ssoSessionIdleTimeout; }, /ssoSessionIdleTimeout/);
rejects('unbounded session lifespan', (r) => { r.ssoSessionMaxLifespan = 365 * 24 * 3600; }, /ssoSessionMaxLifespan/);
rejects('password policy absent', (r) => { delete r.passwordPolicy; }, /passwordPolicy must contain length/);
rejects('password policy shorter than the bootstrap rule', (r) => { r.passwordPolicy = 'length(8) and notUsername and notEmail'; }, /length\(n\) with n of at least 12/);
rejects('password policy without a length clause', (r) => { r.passwordPolicy = 'notUsername and notEmail'; }, /length\(n\)/);
rejects('password policy allows the username', (r) => { r.passwordPolicy = 'length(12) and notEmail'; }, /notUsername/);
rejects('password policy allows the email', (r) => { r.passwordPolicy = 'length(12) and notUsername'; }, /notEmail/);

// ---- production profile (review WR-03) --------------------------------------------------------------------------
const productionRealm = () => mutate((r) => {
  r.verifyEmail = true;
  r.smtpServer = { host: 'smtp.invalid', from: 'no-reply@invalid.example' };
  // Real credentials come through placeholders without the unset default (review PR 3, finding 6).
  r.identityProviders[0].config.clientId = '${GOOGLE_CLIENT_ID}';
  r.identityProviders[0].config.clientSecret = '${GOOGLE_CLIENT_SECRET}';
});
const googleErrors = (change) => {
  const realm = productionRealm();
  change(realm.identityProviders[0]);
  return validateRealm(realm, { production: true }).filter((e) => /production: identity provider/.test(e));
};

test('production profile: the local realm file is rejected because verifyEmail is off and there is no SMTP (documented residual risk)', () => {
  const errors = validateRealm(original, { production: true });
  assert.ok(errors.some((e) => /verifyEmail must be true/.test(e)), errors.join('\n'));
  assert.ok(errors.some((e) => /smtpServer must be configured/.test(e)), errors.join('\n'));
  assert.deepEqual(validateRealm(original), [], 'the default profile still accepts the local file');
});

test('production profile: a realm with verifyEmail and an SMTP host passes every rule', () => {
  assert.deepEqual(validateRealm(productionRealm(), { production: true }), []);
});

test('production profile: each production rule bites', () => {
  const noVerify = productionRealm(); noVerify.verifyEmail = false;
  const noSmtp = productionRealm(); delete noSmtp.smtpServer;
  const noTls = productionRealm(); noTls.sslRequired = 'none';
  assert.ok(validateRealm(noVerify, { production: true }).some((e) => /verifyEmail must be true/.test(e)));
  assert.ok(validateRealm(noSmtp, { production: true }).some((e) => /smtpServer must be configured/.test(e)));
  assert.ok(validateRealm(noTls, { production: true }).some((e) => /sslRequired/.test(e)));
});

test('production profile: google credentials with the unset default, the literal unset marker, an empty value or no value are rejected, naming the provider and the key', () => {
  const cases = [
    ['clientId', '${GOOGLE_CLIENT_ID:unset}', /identity provider google: config\.clientId is a placeholder with the unset marker/],
    ['clientSecret', '${GOOGLE_CLIENT_SECRET:unset}', /identity provider google: config\.clientSecret is a placeholder with the unset marker/],
    ['clientId', '${GOOGLE_CLIENT_ID:UNSET}', /config\.clientId is a placeholder with the unset marker/],
    ['clientSecret', 'unset', /config\.clientSecret is the unset marker/],
    ['clientId', '  Unset ', /config\.clientId is the unset marker/],
    ['clientId', '${GOOGLE_CLIENT_ID:}', /config\.clientId is a placeholder with an empty default/],
    ['clientSecret', '', /config\.clientSecret is empty/],
    ['clientSecret', '   ', /config\.clientSecret is empty/],
    ['clientId', undefined, /config\.clientId is missing/],
    ['clientSecret', 42, /config\.clientSecret is missing/],
  ];
  for (const [key, value, pattern] of cases) {
    const errors = googleErrors((provider) => {
      if (value === undefined) delete provider.config[key]; else provider.config[key] = value;
    });
    assert.equal(errors.length, 1, `${key}=${JSON.stringify(value)}: ${errors.join('\n')}`);
    assert.match(errors[0], pattern, `${key}=${JSON.stringify(value)}`);
  }
});

test('production profile: google credentials as placeholders without a default or with a real-looking default are accepted', () => {
  assert.deepEqual(googleErrors(() => {}), []);
  assert.deepEqual(googleErrors((provider) => { provider.config.clientId = '${GOOGLE_CLIENT_ID:123456.apps.example}'; }), []);
  assert.deepEqual(googleErrors((provider) => { provider.config.clientSecret = '${GOOGLE_CLIENT_SECRET:from-the-secret-store}'; }), []);
});

test('production profile: google is not checked when the provider is imported disabled, whatever its values', () => {
  assert.deepEqual(googleErrors((provider) => {
    provider.enabled = false;
    provider.config.clientId = '${GOOGLE_CLIENT_ID:unset}';
    provider.config.clientSecret = '';
  }), []);
  // Not explicitly disabled means enabled: an absent flag is checked too.
  assert.equal(googleErrors((provider) => { delete provider.enabled; provider.config.clientId = 'unset'; }).length, 1);
});

test('production profile: google rule fails the local realm file on top of verifyEmail and SMTP, while the default profile stays clean', () => {
  const errors = validateRealm(original, { production: true });
  assert.ok(errors.some((e) => /production: identity provider google: config\.clientId/.test(e)), errors.join('\n'));
  assert.ok(errors.some((e) => /production: identity provider google: config\.clientSecret/.test(e)), errors.join('\n'));
  assert.deepEqual(validateRealm(original), [], 'the default profile accepts the local file');
});

test('production profile: the CLI prints the google rule for the local realm file', () => {
  const script = resolve(dirname(fileURLToPath(import.meta.url)), 'validate-realm.mjs');
  const production = spawnSync(process.execPath, [script, '--production'], { encoding: 'utf8' });
  assert.equal(production.status, 1);
  assert.match(production.stderr, /FAIL production: identity provider google: config\.clientId/);
  assert.match(production.stderr, /FAIL production: identity provider google: config\.clientSecret/);
});

test('production profile: the CLI flag fails on the local realm file and passes without the flag', () => {
  const script = resolve(dirname(fileURLToPath(import.meta.url)), 'validate-realm.mjs');
  const local = spawnSync(process.execPath, [script], { encoding: 'utf8' });
  assert.equal(local.status, 0, local.stderr);
  const production = spawnSync(process.execPath, [script, '--production'], { encoding: 'utf8' });
  assert.equal(production.status, 1);
  assert.match(production.stderr, /verifyEmail must be true/);
});
