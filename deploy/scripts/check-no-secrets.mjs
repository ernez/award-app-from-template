// Repository-wide guard: no secret and no secret-bearing file is committed (D-14, success criterion 2, threat T-01-53).
// Run: node deploy/scripts/check-no-secrets.mjs      (scans every file `git ls-files` lists, working-tree contents)
// Exits 1 and lists file, line and rule on any finding. A matched secret value is NEVER printed, only a masked excerpt.
// Node 22 built-ins only. Exports scanText, checkPaths and scanFiles for the tests.

import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { basename, extname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

// ---- rules ------------------------------------------------------------------------------------------------------

// Patterns that identify a credential by its own shape. They apply to every text file.
const KEY_PATTERNS = [
  { rule: 'private-key', regex: /-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY(?: BLOCK)?-----/, excerpt: (m) => m[0] },
  { rule: 'aws-access-key', regex: /\b(?:AKIA|ASIA)[0-9A-Z]{16}\b/, excerpt: (m) => `${m[0].slice(0, 4)}***` },
  { rule: 'google-api-key', regex: /\bAIza[0-9A-Za-z_-]{35}\b/, excerpt: () => 'AIza***' },
  { rule: 'google-oauth-secret', regex: /\bGOCSPX-[0-9A-Za-z_-]{20,}/, excerpt: () => 'GOCSPX-***' },
];

// `password`, `secret`, `token` (or an API key) assigned a literal value of this many characters or more.
const MIN_LITERAL_LENGTH = 8;
const ASSIGNMENT = /(?<key>[\w.-]*(?:password|passwd|secret|token|api[_-]?key))["']?\s*[:=]\s*(?<value>"[^"]*"|'[^']*'|[^\s#,;]*)/gi;

// File kinds for the assignment rule. Config files may hold an unquoted literal; source files only a quoted one.
const CONFIG_EXTENSIONS = new Set(['.yml', '.yaml', '.properties', '.env', '.toml', '.json']);
const SOURCE_EXTENSIONS = new Set(['.kt', '.kts', '.java', '.ts', '.tsx', '.js', '.mjs', '.sh', '.gradle', '.xml']);
const LOCKFILES = new Set(['package-lock.json', 'pnpm-lock.yaml', 'yarn.lock', 'gradle.lockfile', 'Cargo.lock']);

// Never read as text.
const BINARY_EXTENSIONS = new Set([
  '.png', '.jpg', '.jpeg', '.gif', '.webp', '.heic', '.ico', '.pdf', '.jar', '.zip', '.gz', '.tgz',
  '.woff', '.woff2', '.ttf', '.otf', '.class', '.so', '.dll', '.exe', '.bin',
]);

// Explicit, small allowlist. Every entry carries the reason it is safe; widen it only with a reason, never to silence a
// real finding (move the value to an environment variable instead).
export const ALLOWED_VALUE_PREFIXES = [
  { prefix: 'local-dev-only', reason: 'documented local-only placeholder marker of deploy/.env.example (public file, never a real value)' },
  { prefix: 'unset', reason: 'documented "not configured" marker used for the optional Google values' },
];
// One exact fake literal in one named test file.
export const ALLOWED_LITERALS = [
  { path: 'web/src/auth/RoleGuard.test.tsx', value: 'not-a-jwt', reason: 'obviously fake token fixture in a unit test of the role guard' },
  { path: 'web/src/pages/ProfilePage.test.tsx', value: 'token-123', reason: 'obviously fake token fixture in a unit test of the profile page' },
  {
    path: 'shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClientTest.kt',
    value: 'access-2',
    reason: 'obviously fake access token in a mocked token endpoint response of a unit test',
  },
  {
    path: 'shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClientTest.kt',
    value: 'refresh-2',
    reason: 'obviously fake rotated refresh token in a mocked token endpoint response of a unit test',
  },
];

// ---- forbidden tracked files ------------------------------------------------------------------------------------

// A raster image or PDF is forbidden when it sits anywhere under docs/ (the repository tracks no document images) or when
// any part of its path names receipt material, whatever the folder is called and however it is misspelled (a staged
// `docs/recepit-samples/RS/brojac-racuna-1.jpeg` slipped past the older `receipt-fixtures/` rule, review CR-01).
const IMAGE_EXTENSION = /\.(png|jpe?g|heic|heif|webp|gif|bmp|tiff?|pdf)$/i;
const RECEIPT_PATH_HINT = /(receipt|recepit|reciept|racun|ra\u010dun|brojac|fiscal|fiskal)/i;
export function isReceiptImage(path) {
  if (!IMAGE_EXTENSION.test(path)) return false;
  return /^docs\//i.test(path) || RECEIPT_PATH_HINT.test(path);
}

const ENV_TEMPLATES = new Set(['.env.example', '.env.sample', '.env.template']);
const FORBIDDEN_FILES = [
  { rule: 'forbidden-file', why: 'environment file', test: (p) => basename(p) === '.env' || (basename(p).startsWith('.env.') && !ENV_TEMPLATES.has(basename(p))) },
  { rule: 'forbidden-file', why: 'Firebase configuration', test: (p) => ['google-services.json', 'GoogleService-Info.plist'].includes(basename(p)) },
  { rule: 'forbidden-file', why: 'keystore or signing key', test: (p) => ['.jks', '.keystore', '.p8'].includes(extname(p).toLowerCase()) },
  { rule: 'forbidden-file', why: 'receipt image or scan (D-09: decoded payloads only)', test: isReceiptImage },
];

// ---- scanning ---------------------------------------------------------------------------------------------------

function mask(value) {
  return `${value.slice(0, 2)}***(${value.length} chars)`;
}

// A shell or template reference such as $POSTGRES_PASSWORD or ${X}, not a literal. A bcrypt-style "$2a$..." stays a literal.
const VARIABLE_REFERENCE = /^\$\{?[A-Za-z_][A-Za-z0-9_]*\}?$/;

function isPlaceholder(path, value) {
  if (value.length < MIN_LITERAL_LENGTH) return true;
  if (value.includes('${') || value.startsWith('<') || value.startsWith('$(') || VARIABLE_REFERENCE.test(value)) return true;
  if (ALLOWED_VALUE_PREFIXES.some((entry) => value.startsWith(entry.prefix))) return true;
  return ALLOWED_LITERALS.some((entry) => entry.path === path.replaceAll('\\', '/') && entry.value === value);
}

function assignmentFindings(path, line, lineNumber) {
  const name = basename(path);
  const ext = extname(name).toLowerCase();
  const isEnvFile = name.startsWith('.env') || ext === '.env' || name === 'Dockerfile';
  const config = isEnvFile || CONFIG_EXTENSIONS.has(ext);
  if (!config && !SOURCE_EXTENSIONS.has(ext)) return [];
  const found = [];
  for (const match of line.matchAll(ASSIGNMENT)) {
    const { key, value: raw } = match.groups;
    const quoted = raw.startsWith('"') || raw.startsWith("'");
    if (!quoted && !config) continue; // `val tokenStore = TokenStore(...)` is code, not a literal
    const value = quoted ? raw.slice(1, -1) : raw;
    if (quoted && /^\s*\+/.test(line.slice(match.index + match[0].length))) continue; // "prefix" + generated value
    // In source code a credential is one token. A quoted run of words or an expression ("&password=" + enc(x)) is text.
    if (!config && /[\s+()]/.test(value)) continue;
    if (isPlaceholder(path, value)) continue;
    found.push({ path, line: lineNumber, rule: 'secret-assignment', excerpt: `${key} = ${mask(value)}` });
  }
  return found;
}

/** Scans the text of one file. Returns findings {path, line, rule, excerpt}; the excerpt never holds a secret value. */
export function scanText(path, text) {
  const findings = [];
  const skipAssignments = LOCKFILES.has(basename(path));
  text.split(/\r?\n/).forEach((line, index) => {
    const lineNumber = index + 1;
    for (const { rule, regex, excerpt } of KEY_PATTERNS) {
      const match = regex.exec(line);
      if (match) findings.push({ path, line: lineNumber, rule, excerpt: excerpt(match) });
    }
    if (!skipAssignments) findings.push(...assignmentFindings(path, line, lineNumber));
  });
  return findings;
}

/** Flags tracked paths that must never be committed. Pure: works on the list of paths only. */
export function checkPaths(paths) {
  const findings = [];
  for (const path of paths) {
    const normalized = path.replaceAll('\\', '/');
    for (const { rule, why, test } of FORBIDDEN_FILES) {
      if (test(normalized)) findings.push({ path, line: 0, rule, excerpt: why });
    }
  }
  return findings;
}

function readText(path) {
  try {
    return readFileSync(path, 'utf8');
  } catch (error) {
    if (error?.code === 'ENOENT') return null; // tracked but deleted in the working tree
    throw error;
  }
}

/** Forbidden-path check plus a text scan of every readable, non-binary file. `read` is injectable for tests. */
export function scanFiles(paths, { read = readText } = {}) {
  const findings = checkPaths(paths);
  for (const path of paths) {
    if (BINARY_EXTENSIONS.has(extname(path).toLowerCase())) continue;
    const text = read(path);
    if (text === null || text === undefined || text.includes('\u0000')) continue;
    findings.push(...scanText(path, text));
  }
  return findings;
}

// ---- CLI --------------------------------------------------------------------------------------------------------

function trackedFiles(cwd) {
  const result = spawnSync('git', ['ls-files', '-z'], { cwd, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
  if (result.error || result.status !== 0) {
    throw new Error(`git ls-files failed: ${result.error?.message ?? result.stderr.trim()}`);
  }
  return result.stdout.split('\0').filter(Boolean);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    const root = resolve(fileURLToPath(import.meta.url), '../../..');
    const paths = trackedFiles(root);
    const findings = scanFiles(paths, { read: (p) => readText(resolve(root, p)) });
    if (findings.length === 0) {
      console.log(`PASS no secret or forbidden file among ${paths.length} tracked files`);
    } else {
      for (const f of findings) console.log(`FAIL ${f.path}${f.line ? `:${f.line}` : ''} [${f.rule}] ${f.excerpt}`);
      console.log(`FAIL ${findings.length} finding(s) among ${paths.length} tracked files`);
      process.exit(1);
    }
  } catch (error) {
    console.error(`FAIL ${error.message}`);
    process.exit(1);
  }
}
