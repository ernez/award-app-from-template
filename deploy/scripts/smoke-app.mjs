// Smoke test for the Compose `app` profile: the packaged backend (port 8081) and the packaged web image (port 8082)
// beside Postgres and Keycloak.
// Run: node --env-file=deploy/.env.example deploy/scripts/smoke-app.mjs
// Prints one PASS or FAIL line per check and exits 1 on any FAIL. Node 22 built-ins only. No secret is printed.
// Env: MYAWARD_BACKEND_CLIENT_SECRET, MYAWARD_BOOTSTRAP_{ADMIN,COMPANY,SHOPPER}_EMAIL,
//      optional BACKEND_BASE_URL (default http://localhost:8081), WEB_BASE_URL (default http://localhost:8082),
//      KEYCLOAK_BASE_URL (default http://localhost:8080).

const BACKEND = process.env.BACKEND_BASE_URL ?? 'http://localhost:8081';
const WEB = process.env.WEB_BASE_URL ?? 'http://localhost:8082';
const KC = process.env.KEYCLOAK_BASE_URL ?? 'http://localhost:8080';
const REALM = 'myaward';
const APP_ROLES = ['admin', 'company', 'customer', 'shopper'];
const MALFORMED_TOKEN = 'not.a.jwt';

let failures = 0;
function report(ok, name, detail = '') {
  if (!ok) failures += 1;
  console.log(`${ok ? 'PASS' : 'FAIL'} ${name}${detail ? ` (${detail})` : ''}`);
}

async function waitFor(url, accept, timeoutMs = 180_000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    try {
      const res = await fetch(url);
      if (accept(res)) return true;
    } catch {
      // not up yet
    }
    await new Promise((r) => setTimeout(r, 2000));
  }
  return false;
}

async function get(url, token) {
  return fetch(url, { headers: token ? { authorization: `Bearer ${token}` } : {}, redirect: 'manual' });
}

async function backendChecks() {
  const ready = await get(`${BACKEND}/actuator/health/readiness`);
  const body = await ready.json().catch(() => ({}));
  report(ready.status === 200 && body.status === 'UP', 'backend readiness is UP', `HTTP ${ready.status}`);
  report(Boolean(body.components?.db), 'backend readiness lists the db component', Object.keys(body.components ?? {}).join(','));

  const none = await get(`${BACKEND}/api/me`);
  report(none.status === 401, 'backend /api/me without a token is 401', `HTTP ${none.status}`);
  const bad = await get(`${BACKEND}/api/me`, MALFORMED_TOKEN);
  report(bad.status === 401, 'backend /api/me with a malformed bearer token is 401', `HTTP ${bad.status}`);

  const env = await get(`${BACKEND}/actuator/env`);
  report(env.status === 401 || env.status === 404, 'backend /actuator/env is not exposed', `HTTP ${env.status}`);
}

async function bootstrapUserChecks() {
  const secret = process.env.MYAWARD_BACKEND_CLIENT_SECRET;
  const tokenRes = await fetch(`${KC}/realms/${REALM}/protocol/openid-connect/token`, {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'client_credentials', client_id: 'myaward-backend', client_secret: secret ?? '' }).toString(),
  });
  report(tokenRes.status === 200, 'backend service-account token for the admin API', `HTTP ${tokenRes.status}`);
  if (tokenRes.status !== 200) return;
  const { access_token: token } = await tokenRes.json();

  const wanted = [
    ['admin', process.env.MYAWARD_BOOTSTRAP_ADMIN_EMAIL],
    ['company', process.env.MYAWARD_BOOTSTRAP_COMPANY_EMAIL],
    ['shopper', process.env.MYAWARD_BOOTSTRAP_SHOPPER_EMAIL],
  ];
  for (const [role, email] of wanted) {
    if (!email) {
      report(false, `bootstrap ${role} user is configured`, 'email variable is not set');
      continue;
    }
    const found = await get(`${KC}/admin/realms/${REALM}/users?email=${encodeURIComponent(email)}&exact=true`, token);
    const users = found.status === 200 ? await found.json() : [];
    report(users.length === 1, `bootstrap ${role} user exists exactly once`, `HTTP ${found.status}, ${users.length} found`);
    if (users.length !== 1) continue;
    const mapped = await get(`${KC}/admin/realms/${REALM}/users/${users[0].id}/role-mappings/realm/composite`, token);
    const roles = mapped.status === 200 ? (await mapped.json()).map((r) => r.name) : [];
    const appRoles = roles.filter((n) => APP_ROLES.includes(n)).sort();
    report(JSON.stringify(appRoles) === JSON.stringify([role]), `bootstrap ${role} user has exactly the ${role} role`, appRoles.join(',') || 'none');
    report(!roles.includes('customer'), `bootstrap ${role} user has no customer role`);
  }
}

if (!(await waitFor(`${BACKEND}/actuator/health/readiness`, (res) => res.status === 200))) {
  report(false, 'backend readiness', 'not reachable within 180 s');
} else {
  try {
    await backendChecks();
    await bootstrapUserChecks();
  } catch (error) {
    report(false, 'unexpected error', String(error?.message ?? error));
  }
}

process.exit(failures === 0 ? 0 : 1);
