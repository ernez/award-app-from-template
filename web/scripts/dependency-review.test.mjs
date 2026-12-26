import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { mkdtempSync, rmSync, symlinkSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { checkDependencies, isMainModule } from './dependency-review.mjs';

const lockWith = (
  names,
  extra = {},
  root = { dependencies: { react: '19.3.1' }, devDependencies: { typescript: '6.0.3' } },
) => ({
  packages: {
    '': root,
    ...Object.fromEntries(names.map((n) => [`node_modules/${n}`, { version: '1.0.0' }])),
    ...extra,
  },
});

const base = () => ({
  dependencies: { react: '19.3.1' },
  devDependencies: { typescript: '6.0.3' },
});

test('positive: exact pins, TypeScript 6, complete lockfile', () => {
  const r = checkDependencies(base(), lockWith(['react', 'typescript']));
  assert.deepEqual(r.errors, []);
  assert.equal(r.packageCount, 2);
});

test('positive: install-script packages are reported with name and version', () => {
  const lock = lockWith(['react', 'typescript'], {
    'node_modules/a/node_modules/esbuild': { version: '0.28.0', hasInstallScript: true },
  });
  const r = checkDependencies(base(), lock);
  assert.deepEqual(r.installScripts, [{ name: 'esbuild', version: '0.28.0' }]);
});

test('negative: caret range is rejected', () => {
  const pkg = base();
  pkg.dependencies.react = '^19.3.1';
  const r = checkDependencies(pkg, lockWith(['react', 'typescript']));
  assert.ok(r.errors.some((e) => e.includes('react') && e.includes('exact')));
});

test('negative: tilde range is rejected', () => {
  const pkg = base();
  pkg.devDependencies.typescript = '~6.0.3';
  const r = checkDependencies(pkg, lockWith(['react', 'typescript']));
  assert.ok(r.errors.some((e) => e.includes('typescript') && e.includes('exact')));
});

test('negative: latest tag is rejected', () => {
  const pkg = base();
  pkg.dependencies.react = 'latest';
  const r = checkDependencies(pkg, lockWith(['react', 'typescript']));
  assert.ok(r.errors.some((e) => e.includes('"latest"')));
});

test('negative: TypeScript 7.0.2 is rejected', () => {
  const pkg = base();
  pkg.devDependencies.typescript = '7.0.2';
  const r = checkDependencies(pkg, lockWith(['react', 'typescript']));
  assert.ok(r.errors.some((e) => e.includes('major version must be 6')));
});

test('negative: dependency missing from the lockfile is rejected', () => {
  const r = checkDependencies(base(), lockWith(['typescript']));
  assert.ok(
    r.errors.some((e) => e.includes('react') && e.includes('absent from package-lock.json')),
  );
});

test('negative: missing lockfile is rejected', () => {
  const r = checkDependencies(base(), null);
  assert.ok(r.errors.some((e) => e.includes('package-lock.json is missing')));
});

test('negative: dependency removed from package.json but still in the lockfile root is drift', () => {
  const pkg = { dependencies: {}, devDependencies: { typescript: '6.0.3' } };
  const r = checkDependencies(pkg, lockWith(['react', 'typescript']));
  assert.ok(r.errors.some((e) => e.includes('lockfile drift') && e.includes('react')));
});

test('negative: version differing from the lockfile root is drift', () => {
  const pkg = base();
  pkg.dependencies.react = '19.3.0';
  const r = checkDependencies(pkg, lockWith(['react', 'typescript']));
  assert.ok(r.errors.some((e) => e.includes('lockfile drift')));
});

test('positive: exact overrides are accepted', () => {
  const pkg = { ...base(), overrides: { 'cross-spawn': '7.1.2', 'js-yaml': '4.3.3' } };
  assert.deepEqual(checkDependencies(pkg, lockWith(['react', 'typescript'])).errors, []);
});

test('negative: a ranged override is rejected', () => {
  const pkg = { ...base(), overrides: { 'cross-spawn': '^7.1.2' } };
  const r = checkDependencies(pkg, lockWith(['react', 'typescript']));
  assert.equal(r.errors.length, 1);
  assert.match(r.errors[0], /override cross-spawn is "\^7\.1\.2"/);
});

test('negative: a ranged override nested under a package is rejected', () => {
  const pkg = { ...base(), overrides: { foo: { bar: '>=1.0.0' } } };
  const r = checkDependencies(pkg, lockWith(['react', 'typescript']));
  assert.equal(r.errors.length, 1);
  assert.match(r.errors[0], /override foo > bar is ">=1\.0\.0"/);
});

const scriptsDir = dirname(fileURLToPath(import.meta.url));
const scriptPath = join(scriptsDir, 'dependency-review.mjs');

// The gate must really run (and print its report) however the script path is spelled; running nothing and exiting 0
// would read as a pass.
function runGate(invokedPath) {
  return spawnSync(process.execPath, [invokedPath], { encoding: 'utf8' });
}

test('guard: the script runs the checks when started by its plain path', () => {
  const r = runGate(scriptPath);
  assert.match(r.stdout, /Resolved packages in lockfile: \d+/);
});

test('guard: the script runs the checks when started through a symlinked directory', (t) => {
  const dir = mkdtempSync(join(tmpdir(), 'dep-review-'));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  const link = join(dir, 'scripts-link');
  try {
    // 'junction' needs no privilege on Windows and is ignored on other platforms.
    symlinkSync(scriptsDir, link, 'junction');
  } catch (error) {
    t.skip(`cannot create a symlink here: ${error.code ?? error.message}`);
    return;
  }
  const r = runGate(join(link, 'dependency-review.mjs'));
  assert.match(r.stdout, /Resolved packages in lockfile: \d+/);
});

test('guard: the script runs the checks when the path differs only in case', (t) => {
  if (process.platform !== 'win32') {
    t.skip('paths are case-sensitive on this platform');
    return;
  }
  const r = runGate(join(scriptsDir.toUpperCase(), 'dependency-review.mjs'));
  assert.match(r.stdout, /Resolved packages in lockfile: \d+/);
});

test('isMainModule: true for the same file, false for another file or a missing argv[1]', () => {
  const metaUrl = pathToFileURL(scriptPath).href;
  assert.equal(isMainModule(metaUrl, scriptPath), true);
  assert.equal(isMainModule(metaUrl, join(scriptsDir, 'dependency-review.test.mjs')), false);
  assert.equal(isMainModule(metaUrl, undefined), false);
  assert.equal(isMainModule(metaUrl, join(scriptsDir, 'does-not-exist.mjs')), false);
});
