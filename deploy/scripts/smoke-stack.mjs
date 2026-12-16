// Smoke test for the local identity stack (Keycloak realm import).
// Run: node --env-file=deploy/.env.example deploy/scripts/smoke-stack.mjs
// Prints one PASS or FAIL line per check and exits 1 on any FAIL. Node 22 built-ins only.
// The realm file carries no backend secret; this script first sets it through the admin API (set-backend-secret.mjs).

import { setBackendSecret } from './set-backend-secret.mjs';

const KC = process.env.KEYCLOAK_BASE_URL ?? 'http://localhost:8080';
const REALM = 'myaward';
const ISSUER = `${KC}/realms/${REALM}`;
const TOKEN_URL = `${ISSUER}/protocol/openid-connect/token`;
const AUTH_URL = `${ISSUER}/protocol/openid-connect/auth`;
const APP_ROLES = ['admin', 'company', 'customer', 'shopper'];

let failures = 0;
function report(ok, name, detail = '') {
  if (!ok) failures += 1;
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ` (${detail})` : ''}`);
}

async function waitReady(timeoutMs = 120_000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const res = await fetch(`${ISSUER}/.well-known/openid-configuration`);
      if (res.ok) return true;
    } catch {
      // not up yet
    }
    await new Promise((r) => setTimeout(r, 2000));
  }
  return false;
}

function form(params) {
  return new URLSearchParams(params).toString();
}

async function clientCredentials(secret) {
  return fetch(TOKEN_URL, {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: form({ grant_type: 'client_credentials', client_id: 'myaward-backend', client_secret: secret }),
  });
}

async function positiveChecks() {
  try {
    await setBackendSecret({
      base: KC,
      adminUser: process.env.KC_BOOTSTRAP_ADMIN_USERNAME,
      adminPassword: process.env.KC_BOOTSTRAP_ADMIN_PASSWORD,
      secret: process.env.MYAWARD_BACKEND_CLIENT_SECRET,
    });
    report(true, 'backend client secret set through the admin API');
  } catch (error) {
    report(false, 'backend client secret set through the admin API', error.message);
    return;
  }
  const discovery = await (await fetch(`${ISSUER}/.well-known/openid-configuration`)).json();
  report(discovery.issuer === ISSUER, 'discovery issuer', discovery.issuer);

  const secret = process.env.MYAWARD_BACKEND_CLIENT_SECRET;
  const tokenRes = await clientCredentials(secret);
  report(tokenRes.status === 200, 'backend client-credentials token', `HTTP ${tokenRes.status}`);
  if (tokenRes.status !== 200) return;
  const { access_token: token } = await tokenRes.json();

  const rolesRes = await fetch(`${KC}/admin/realms/${REALM}/roles`, {
    headers: { authorization: `Bearer ${token}` },
  });
  report(rolesRes.status === 200, 'admin API roles list returns 200', `HTTP ${rolesRes.status}`);
  if (rolesRes.status !== 200) return;
  const roles = (await rolesRes.json()).map((r) => r.name);
  // Keycloak adds its own built-ins (offline_access, uma_authorization, default-roles-myaward);
  // the check is on the application roles: exactly these four, nothing else of ours.
  const builtIn = new Set(['offline_access', 'uma_authorization', `default-roles-${REALM}`]);
  const ours = roles.filter((n) => !builtIn.has(n)).sort();
  report(JSON.stringify(ours) === JSON.stringify(APP_ROLES), 'admin API lists exactly the four roles', ours.join(','));

  const defaultsRes = await fetch(`${KC}/admin/realms/${REALM}/roles/default-roles-${REALM}/composites`, {
    headers: { authorization: `Bearer ${token}` },
  });
  const composites = defaultsRes.status === 200 ? (await defaultsRes.json()).map((r) => r.name) : [];
  report(composites.includes('customer'), 'customer is a realm default role', composites.join(','));
}

async function negativeChecks() {
  // Wrong secret and the unresolved placeholder literal must both fail (T-01-08).
  const wrong = await clientCredentials('definitely-not-the-secret');
  report(wrong.status === 401, 'wrong client secret rejected', `HTTP ${wrong.status}`);
  const literal = await clientCredentials('${MYAWARD_BACKEND_CLIENT_SECRET}');
  report(literal.status === 401, 'literal placeholder text rejected as secret', `HTTP ${literal.status}`);

  // A direct password grant on the public web client is refused (no direct grants).
  const direct = await fetch(TOKEN_URL, {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: form({ grant_type: 'password', client_id: 'myaward-ui', username: 'nobody@example.invalid', password: 'x' }),
  });
  const directBody = await direct.json().catch(() => ({}));
  report(
    direct.status === 400 && directBody.error === 'unauthorized_client',
    'direct password grant on myaward-ui refused',
    `HTTP ${direct.status} ${directBody.error ?? ''}`,
  );

  // An authorization request with an unregistered redirect_uri is answered with the invalid-redirect page (400).
  for (const uri of ['http://localhost:9999/callback', 'http://localhost:5173.evil.invalid/', 'https://evil.invalid/']) {
    const q = form({ client_id: 'myaward-ui', response_type: 'code', scope: 'openid', redirect_uri: uri, code_challenge: 'x'.repeat(43), code_challenge_method: 'S256' });
    const res = await fetch(`${AUTH_URL}?${q}`, { redirect: 'manual' });
    const text = await res.text();
    report(res.status === 400 && /Invalid parameter: redirect_uri/i.test(text), `unregistered redirect_uri rejected: ${uri}`, `HTTP ${res.status}`);
  }

  // A registered redirect_uri is accepted (positive control: the 400 above is about the URI, not the request shape).
  const okQuery = form({ client_id: 'myaward-ui', response_type: 'code', scope: 'openid', redirect_uri: 'http://localhost:5173/', code_challenge: 'x'.repeat(43), code_challenge_method: 'S256' });
  const ok = await fetch(`${AUTH_URL}?${okQuery}`, { redirect: 'manual' });
  report(ok.status === 200, 'registered redirect_uri shows the login page', `HTTP ${ok.status}`);
}

if (!(await waitReady())) {
  report(false, 'keycloak readiness', 'discovery document not reachable within 120 s');
} else {
  report(true, 'keycloak readiness');
  try {
    await positiveChecks();
    await negativeChecks();
  } catch (error) {
    report(false, 'unexpected error', String(error?.message ?? error));
  }
}

process.exit(failures === 0 ? 0 : 1);
