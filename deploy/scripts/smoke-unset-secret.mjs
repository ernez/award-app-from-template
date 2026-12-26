// Checks T-01-08: when MYAWARD_BACKEND_CLIENT_SECRET is NOT set at import time, the literal
// placeholder text must not authenticate the backend client (or the import must fail outright).
// Run: node --env-file=deploy/.env.example deploy/scripts/smoke-unset-secret.mjs
// Starts one throwaway Keycloak container on port 18080 and always removes it.

import { spawnSync } from 'node:child_process';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const NAME = 'myaward-unset-secret-smoke';
const PORT = 18080;
const IMAGE = 'quay.io/keycloak/keycloak:26.8.2';
const LITERAL = '${MYAWARD_BACKEND_CLIENT_SECRET}';
const realmFile = resolve(dirname(fileURLToPath(import.meta.url)), '../keycloak/myaward-realm.json');

function docker(args) {
  return spawnSync('docker', args, { encoding: 'utf8' });
}

function cleanup() {
  docker(['rm', '-f', NAME]);
}

function done(ok, message) {
  cleanup();
  console.log(`${ok ? 'PASS' : 'FAIL'} ${message}`);
  process.exit(ok ? 0 : 1);
}

async function tokenStatus(secret) {
  const res = await fetch(`http://localhost:${PORT}/realms/myaward/protocol/openid-connect/token`, {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'client_credentials', client_id: 'myaward-backend', client_secret: secret }).toString(),
  });
  return res.status;
}

cleanup();
// The secret variable is deliberately absent. MSYS_NO_PATHCONV keeps Git Bash from rewriting the mount path.
const run = spawnSync(
  'docker',
  [
    'run', '-d', '--name', NAME, '-p', `${PORT}:8080`,
    '-e', 'KC_BOOTSTRAP_ADMIN_USERNAME=admin', '-e', 'KC_BOOTSTRAP_ADMIN_PASSWORD=local-dev-only-change-me',
    '-v', `${realmFile}:/opt/keycloak/data/import/myaward-realm.json:ro`,
    IMAGE, 'start-dev', '--import-realm',
  ],
  { encoding: 'utf8', env: { ...process.env, MSYS_NO_PATHCONV: '1' } },
);
if (run.status !== 0) done(false, `could not start the container: ${run.stderr}`);

const deadline = Date.now() + 150_000;
let ready = false;
while (Date.now() < deadline) {
  try {
    const res = await fetch(`http://localhost:${PORT}/realms/myaward/.well-known/openid-configuration`);
    if (res.ok) { ready = true; break; }
    if (res.status === 404) {
      // The server may be up with no realm: the import may have failed (acceptable outcome).
      const logs = docker(['logs', NAME]);
      if (/Realm 'myaward' imported|Import finished/.test(logs.stdout + logs.stderr)) break;
    }
  } catch {
    // not up yet
  }
  const state = docker(['inspect', '-f', '{{.State.Running}}', NAME]).stdout.trim();
  if (state !== 'true') break; // container exited: import failed outright
  await new Promise((r) => setTimeout(r, 2000));
}

if (!ready) {
  const state = docker(['inspect', '-f', '{{.State.Running}}', NAME]).stdout.trim();
  const logs = docker(['logs', '--tail', '15', NAME]);
  if (state !== 'true') done(true, 'import failed outright without the secret variable (acceptable, nothing authenticates)');
  console.log((logs.stdout + logs.stderr).split('\n').slice(-15).join('\n'));
  done(false, 'realm never became reachable and the container is still running; cannot decide');
}

const literalStatus = await tokenStatus(LITERAL);
const emptyStatus = await tokenStatus('');
console.log(`INFO literal placeholder status ${literalStatus}, empty secret status ${emptyStatus}`);
if (literalStatus === 200) done(false, 'the unresolved placeholder text AUTHENTICATED the backend client (T-01-08 violated)');
done(literalStatus === 401 || literalStatus === 400, `unresolved placeholder rejected with HTTP ${literalStatus}`);
