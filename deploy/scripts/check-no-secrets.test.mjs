// Tests for check-no-secrets.mjs. Every rule must bite, every documented placeholder must pass, and the repository as
// committed must be clean. No real credential is ever written to disk: every secret-shaped string below is assembled
// from fragments in memory, so this file itself does not trip the scan it tests.
// Run: node --test deploy/scripts/
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { ALLOWED_LITERALS, ALLOWED_VALUE_PREFIXES, checkPaths, scanFiles, scanText } from './check-no-secrets.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const repoRoot = resolve(here, '../..');

// Fragments, joined at run time.
const DASHES = '-----';
const privateKeyHeader = (kind = 'RSA ') => `${DASHES}BEGIN ${kind}PRIVATE KEY${DASHES}`;
const awsKey = () => 'AK' + 'IA' + 'ABCDEFGHIJKLMNOP';
const googleKey = () => 'AI' + 'za' + 'SyA-1234567890abcdefghijklmnopqrstu';
const googleSecret = () => 'GOC' + 'SPX-' + 'abcdefghijklmnopqrstuvwxyz12';
const literal = () => 'Xk9' + 'mP2q' + 'LzR8';

const git = spawnSync('git', ['--version'], { encoding: 'utf8' });
const rules = (findings) => findings.map((f) => f.rule);

// ---- positive cases: each rule bites --------------------------------------------------------------------------

test('flags a private key block header, for every key kind', () => {
  for (const kind of ['RSA ', 'EC ', 'OPENSSH ', '', 'ENCRYPTED ']) {
    const findings = scanText('keys/x.txt', `line one\n${privateKeyHeader(kind)}\nMIIB...`);
    assert.deepEqual(rules(findings), ['private-key'], `kind "${kind}"`);
    assert.equal(findings[0].line, 2);
  }
});

test('flags an AWS-style access key id', () => {
  assert.deepEqual(rules(scanText('notes.txt', `key ${awsKey()} here`)), ['aws-access-key']);
});

test('flags a Google API key', () => {
  assert.deepEqual(rules(scanText('web/src/x.ts', `const k = '${googleKey()}';`)), ['google-api-key']);
});

test('flags a Google OAuth client secret prefix', () => {
  // The literal also trips the assignment rule; both findings are expected.
  assert.ok(rules(scanText('deploy/x.env', `GOOGLE_CLIENT_SECRET=${googleSecret()}`)).includes('google-oauth-secret'));
  assert.deepEqual(rules(scanText('notes.txt', `client ${googleSecret()}`)), ['google-oauth-secret']);
});

test('flags a literal password, secret or token assignment in YAML, properties, JSON, env and source', () => {
  const v = literal();
  const cases = [
    ['backend/src/main/resources/application.yml', `spring:\n  datasource:\n    password: ${v}`],
    ['backend/src/main/resources/app.properties', `spring.datasource.password=${v}`],
    ['deploy/keycloak/realm.json', `{ "clientSecret": "${v}" }`],
    ['deploy/some.env', `DB_PASSWORD=${v}`],
    ['shared/src/commonMain/kotlin/A.kt', `val apiToken = "${v}"`],
    ['backend/src/main/java/A.java', `private static final String secret = "${v}";`],
    ['web/src/a.ts', `const clientSecret = "${v}";`],
  ];
  for (const [path, text] of cases) {
    const findings = scanText(path, text);
    assert.deepEqual(rules(findings), ['secret-assignment'], path);
  }
});

test('never puts the matched secret value into a finding', () => {
  const v = literal();
  const texts = [`password: ${v}`, `${privateKeyHeader()}\n${v}`, `k=${awsKey()}`, `k=${googleKey()}`, `s=${googleSecret()}`];
  for (const text of texts) {
    for (const f of scanText('a.yml', text)) {
      const printed = JSON.stringify(f);
      for (const secret of [v, awsKey(), googleKey(), googleSecret()]) {
        assert.ok(!printed.includes(secret), `finding leaked the value: ${printed}`);
      }
    }
  }
});

// ---- negative cases: placeholders and documented local values are not findings --------------------------------

test('ignores ${VAR} and ${VAR:default} placeholders and empty values', () => {
  const clean = [
    'password: ${DB_PASSWORD:}',
    'password: ${DB_PASSWORD}',
    'client-secret: ${KEYCLOAK_ADMIN_CLIENT_SECRET:}',
    '"clientSecret": "${GOOGLE_CLIENT_SECRET:unset}"',
    'DB_PASSWORD=',
    'password: ""',
    'MYAWARD_BACKEND_CLIENT_SECRET: ${MYAWARD_BACKEND_CLIENT_SECRET:?set MYAWARD_BACKEND_CLIENT_SECRET}',
  ];
  for (const line of clean) assert.deepEqual(scanText('deploy/x.yml', line), [], line);
});

test('ignores the documented local-only marker used by deploy/.env.example', () => {
  const text = 'POSTGRES_PASSWORD=local-dev-only-change-me\nKC_BOOTSTRAP_ADMIN_PASSWORD=local-dev-only-change-me';
  assert.deepEqual(scanText('deploy/.env.example', text), []);
});

test('ignores short values and code that merely names a secret-like variable', () => {
  const clean = [
    'password: short',
    'val tokenStore = TokenStore(storage)',
    'const token = await getAccessToken(user);',
    'secret = process.env.MYAWARD_BACKEND_CLIENT_SECRET',
    'String password = generatePassword();',
  ];
  for (const line of clean) assert.deepEqual(scanText('src/A.java', line), [], line);
});

test('ignores a password generated at run time in test sources', () => {
  const text = 'String password = "pw-" + UUID.randomUUID();\nval token = "t-" + Random.nextLong()';
  assert.deepEqual(scanText('backend/src/test/java/AIT.java', text), []);
});

test('does not apply the assignment rule to lockfiles, but still applies the key patterns', () => {
  const text = `"integrity": "sha512-abcdefghijklmnop", "token": "${literal()}"`;
  assert.deepEqual(scanText('web/package-lock.json', text), []);
  assert.deepEqual(rules(scanText('web/package-lock.json', `x ${awsKey()}`)), ['aws-access-key']);
});

test('every allowlist entry carries a reason, and the literal entries are exact', () => {
  for (const entry of [...ALLOWED_VALUE_PREFIXES, ...ALLOWED_LITERALS]) {
    assert.equal(typeof entry.reason, 'string');
    assert.ok(entry.reason.length >= 20, 'a reason must say why the entry is safe: ' + JSON.stringify(entry));
  }
  for (const entry of ALLOWED_LITERALS) {
    assert.ok(readFileSync(resolve(repoRoot, entry.path), 'utf8').includes(entry.value), 'stale allowlist entry: ' + entry.path);
    assert.deepEqual(scanText(entry.path, `const t = { access_token: '${entry.value}' };`), [], 'allowed in its own file');
    assert.equal(scanText('other/file.ts', `const t = { access_token: '${entry.value}' };`).length, 1, 'but not in another file');
  }
});

test('a credential-shaped literal in source is flagged, a quoted sentence or an expression is not', () => {
  assert.equal(scanText('a/B.java', `String token = "${literal()}";`).length, 1);
  assert.deepEqual(scanText('a/B.java', 'String form = "&password=" + enc(password) + "&x=";'), []);
  assert.deepEqual(scanText('a/B.kt', 'val secret = "stack trace at com.internal.Secret"'), []);
  assert.deepEqual(scanText('deploy/x.sh', 'export DB_PASSWORD="$POSTGRES_PASSWORD"'), []);
});

// ---- forbidden tracked files -----------------------------------------------------------------------------------

test('flags tracked forbidden file names', () => {
  const forbidden = [
    '.env',
    'deploy/.env',
    'web/.env.local',
    'androidApp-shopper/google-services.json',
    'iosApp-shopper/GoogleService-Info.plist',
    'androidApp-shopper/release.jks',
    'keys/app.keystore',
    'keys/AuthKey_ABC.p8',
    'backend/src/test/resources/receipt-fixtures/rs/sample.png',
    'backend/src/test/resources/receipt-fixtures/fbih/scan.JPG',
  ];
  for (const path of forbidden) {
    assert.equal(checkPaths([path]).length, 1, `${path} should be flagged`);
  }
});

test('flags a receipt image anywhere under docs/ or in a receipt-named path, whatever the folder is called (review CR-01)', () => {
  const forbidden = [
    'docs/recepit-samples/RS/brojac-racuna-1.jpeg', // the path that was staged by mistake (misspelled folder)
    'docs/receipt-samples/FBiH/scan.PNG',
    'docs/anything/else/photo.jpg',
    'docs/notes/receipt.pdf',
    'docs/shots/x.heic',
    'backend/src/test/resources/fixtures/receipt-1.png',
    'misc/racun-2.jpeg',
    'shared/src/commonTest/resources/brojac/a.webp',
    'web/public/fiscal-sample.gif',
  ];
  for (const path of forbidden) {
    const found = checkPaths([path]);
    assert.equal(found.length, 1, `${path} should be flagged`);
    assert.equal(found[0].rule, 'forbidden-file');
  }
  assert.equal(checkPaths(['docs\\recepit-samples\\RS\\a.jpeg']).length, 1, 'a Windows separator is normalised');
});

test('receipt image rule: ordinary assets and text next to receipt material are not flagged', () => {
  const ok = [
    'web/public/favicon.png',
    'androidApp-shopper/src/main/res/mipmap-hdpi/ic_launcher.png',
    'docs/receipt-discovery/README.md',
    'docs/recepit-samples/RS/payload.txt',
    'backend/src/test/resources/receipt-fixtures/rs/payload.txt',
  ];
  assert.deepEqual(checkPaths(ok), []);
});

test('mutation: a receipt image added to the tracked file list is detected, and scanFiles reports it without reading it', () => {
  const clean = ['docs/LOCAL-RUN.md', 'deploy/docker-compose.yml'];
  assert.deepEqual(checkPaths(clean), []);
  assert.equal(checkPaths([...clean, 'docs/recepit-samples/RS/brojac-racuna-1.jpeg']).length, 1);
  const findings = scanFiles([...clean, 'docs/recepit-samples/RS/brojac-racuna-1.jpeg'], { read: () => 'x' });
  assert.deepEqual(findings.map((f) => `${f.path}:${f.rule}`), ['docs/recepit-samples/RS/brojac-racuna-1.jpeg:forbidden-file']);
});

test('.gitignore ignores the receipt sample folders and document images (review CR-01)', { skip: git.status !== 0 ? 'git is not available' : false }, () => {
  for (const path of ['docs/recepit-samples/RS/brojac-racuna-1.jpeg', 'docs/receipt-samples/x.png', 'docs/other/photo.jpg']) {
    const result = spawnSync('git', ['check-ignore', '-q', '--no-index', path], { cwd: repoRoot });
    assert.equal(result.status, 0, `${path} must be git-ignored`);
  }
});

test('accepts the committed example and normal files', () => {
  const ok = [
    'deploy/.env.example',
    'web/.env.example',
    'backend/src/test/resources/receipt-fixtures/rs/payload.txt',
    'backend/src/test/resources/receipt-fixtures/README.md',
    'docs/LOCAL-RUN.md',
  ];
  assert.deepEqual(checkPaths(ok), []);
});

// ---- mutations: a clean input turned dirty must be detected ----------------------------------------------------

test('mutation: a private key header added to a copy of a tracked file is detected', () => {
  const original = readFileSync(resolve(repoRoot, 'deploy/docker-compose.yml'), 'utf8');
  assert.deepEqual(scanText('deploy/docker-compose.yml', original), [], 'the unmodified file must be clean');
  const mutated = `${original}\n${privateKeyHeader()}\n`;
  assert.deepEqual(rules(scanText('deploy/docker-compose.yml', mutated)), ['private-key']);
});

test('mutation: a literal password added to application.yml text is detected', () => {
  const original = readFileSync(resolve(repoRoot, 'backend/src/main/resources/application.yml'), 'utf8');
  assert.deepEqual(scanText('backend/src/main/resources/application.yml', original), [], 'the unmodified file must be clean');
  const mutated = original.replace('password: ${DB_PASSWORD:}', `password: ${literal()}`);
  assert.notEqual(mutated, original, 'the mutation must change the text');
  assert.deepEqual(rules(scanText('backend/src/main/resources/application.yml', mutated)), ['secret-assignment']);
});

test('mutation: a tracked .env path added to the file list is detected', () => {
  const clean = ['deploy/.env.example', 'deploy/docker-compose.yml'];
  assert.deepEqual(checkPaths(clean), []);
  assert.equal(checkPaths([...clean, 'deploy/.env']).length, 1);
});

test('scanFiles reads through the injected reader and reports findings for every rule', () => {
  const files = new Map([
    ['a/clean.yml', 'password: ${P}'],
    ['a/dirty.yml', `password: ${literal()}`],
    ['deploy/.env', 'X=1'],
  ]);
  const findings = scanFiles([...files.keys()], { read: (p) => files.get(p) });
  assert.deepEqual(findings.map((f) => `${f.path}:${f.rule}`).sort(), ['a/dirty.yml:secret-assignment', 'deploy/.env:forbidden-file']);
});

test('scanFiles skips binary files by extension and by NUL byte', () => {
  const files = new Map([
    ['logo.png', `x ${awsKey()}`],
    ['blob.dat', `\u0000${awsKey()}`],
  ]);
  assert.deepEqual(scanFiles([...files.keys()], { read: (p) => files.get(p) }), []);
});

// ---- the repository as committed ---------------------------------------------------------------------------------

test('the CLI exits 0 on the repository as committed and prints no secret value', { skip: git.status !== 0 ? 'git is not available: repository scan skipped' : false }, () => {
  const result = spawnSync(process.execPath, [resolve(here, 'check-no-secrets.mjs')], { cwd: repoRoot, encoding: 'utf8' });
  assert.equal(result.status, 0, `scan reported findings:\n${result.stdout}${result.stderr}`);
  assert.match(result.stdout, /PASS/);
});
