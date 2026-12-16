// Sets the secret of the confidential client myaward-backend after the realm import.
// Why: the realm file carries NO secret. With the placeholder ${MYAWARD_BACKEND_CLIENT_SECRET} an unset
// variable leaves the literal text as the secret and it authenticates (T-01-08, smoke-unset-secret.mjs),
// so the secret comes from the environment through the admin API instead.
// Run: node --env-file=deploy/.env deploy/scripts/set-backend-secret.mjs
// Env: MYAWARD_BACKEND_CLIENT_SECRET, KC_BOOTSTRAP_ADMIN_USERNAME, KC_BOOTSTRAP_ADMIN_PASSWORD, KEYCLOAK_BASE_URL (default http://localhost:8080)
// The secret value is never printed.

import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export async function setBackendSecret({ base, adminUser, adminPassword, secret, realm = 'myaward' }) {
  if (!secret || secret.length < 8) throw new Error('MYAWARD_BACKEND_CLIENT_SECRET must be set (at least 8 characters)');
  if (secret.includes('${')) throw new Error('MYAWARD_BACKEND_CLIENT_SECRET looks like an unresolved placeholder');

  const tokenRes = await fetch(`${base}/realms/master/protocol/openid-connect/token`, {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'password', client_id: 'admin-cli', username: adminUser, password: adminPassword }).toString(),
  });
  if (!tokenRes.ok) throw new Error(`master admin login failed: HTTP ${tokenRes.status}`);
  const { access_token: token } = await tokenRes.json();
  const headers = { authorization: `Bearer ${token}`, 'content-type': 'application/json' };

  const listRes = await fetch(`${base}/admin/realms/${realm}/clients?clientId=myaward-backend`, { headers });
  if (!listRes.ok) throw new Error(`client lookup failed: HTTP ${listRes.status}`);
  const [client] = await listRes.json();
  if (!client) throw new Error('client myaward-backend not found (was the realm imported?)');

  const putRes = await fetch(`${base}/admin/realms/${realm}/clients/${client.id}`, {
    method: 'PUT',
    headers,
    body: JSON.stringify({ ...client, secret }),
  });
  if (putRes.status !== 204) throw new Error(`client update failed: HTTP ${putRes.status}`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    await setBackendSecret({
      base: process.env.KEYCLOAK_BASE_URL ?? 'http://localhost:8080',
      adminUser: process.env.KC_BOOTSTRAP_ADMIN_USERNAME,
      adminPassword: process.env.KC_BOOTSTRAP_ADMIN_PASSWORD,
      secret: process.env.MYAWARD_BACKEND_CLIENT_SECRET,
    });
    console.log('PASS backend client secret set from MYAWARD_BACKEND_CLIENT_SECRET');
  } catch (error) {
    console.error(`FAIL ${error.message}`);
    process.exit(1);
  }
}
