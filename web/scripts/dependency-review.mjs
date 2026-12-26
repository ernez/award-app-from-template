// Dependency review gate: exact pins, TypeScript 6, lockfile presence and sync, install-script report.
// Node built-ins only. Usage: node scripts/dependency-review.mjs [--json]
import { existsSync, readFileSync, realpathSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const EXACT = /^\d+\.\d+\.\d+$/;
const DEP_MAPS = ['dependencies', 'devDependencies', 'optionalDependencies', 'peerDependencies'];

/**
 * Pure check. `lock` is the parsed package-lock.json or null when it is missing.
 * Returns { errors, installScripts, packageCount }.
 */
export function checkDependencies(pkg, lock) {
  const errors = [];
  const direct = [];

  for (const map of DEP_MAPS) {
    for (const [name, version] of Object.entries(pkg[map] ?? {})) {
      direct.push(name);
      if (!EXACT.test(version)) {
        errors.push(
          `${name} is pinned to "${version}" in ${map}; an exact x.y.z version is required`,
        );
      }
    }
  }

  // Overrides replace transitive versions, so they must be exact too (a range would defeat the pin gate).
  const checkOverrides = (map, path) => {
    for (const [name, value] of Object.entries(map)) {
      if (typeof value === 'object' && value !== null) {
        checkOverrides(value, `${path}${name} > `);
      } else if (!EXACT.test(value)) {
        errors.push(`override ${path}${name} is "${value}"; an exact x.y.z version is required`);
      }
    }
  };
  checkOverrides(pkg.overrides ?? {}, '');

  const ts = pkg.devDependencies?.typescript ?? pkg.dependencies?.typescript;
  if (ts === undefined) {
    errors.push('typescript is not declared; version 6.0.x is required');
  } else if (EXACT.test(ts) && ts.split('.')[0] !== '6') {
    errors.push(`typescript is ${ts}; the major version must be 6 (typescript-eslint peer range)`);
  }

  if (lock === null || lock === undefined) {
    errors.push('package-lock.json is missing');
    return { errors, installScripts: [], packageCount: 0 };
  }

  const packages = lock.packages ?? {};
  for (const name of direct) {
    if (!packages[`node_modules/${name}`]) {
      errors.push(`${name} is declared in package.json but absent from package-lock.json`);
    }
  }

  // Lockfile drift: the root entry must declare exactly what package.json declares
  // (npm ci alone tolerates a dependency that was removed from package.json).
  const rootEntry = packages[''] ?? {};
  for (const map of ['dependencies', 'devDependencies']) {
    const declared = pkg[map] ?? {};
    const locked = rootEntry[map] ?? {};
    for (const name of new Set([...Object.keys(declared), ...Object.keys(locked)])) {
      if (declared[name] !== locked[name]) {
        errors.push(
          `lockfile drift: ${name} is "${declared[name] ?? 'absent'}" in package.json (${map}) but "${locked[name] ?? 'absent'}" in package-lock.json`,
        );
      }
    }
  }

  const installScripts = [];
  let packageCount = 0;
  for (const [path, entry] of Object.entries(packages)) {
    if (path === '') continue;
    packageCount += 1;
    if (entry.hasInstallScript) {
      installScripts.push({
        name: path.slice(path.lastIndexOf('node_modules/') + 'node_modules/'.length),
        version: entry.version,
      });
    }
  }
  installScripts.sort((a, b) => a.name.localeCompare(b.name));
  return { errors, installScripts, packageCount };
}

function main() {
  const root = join(dirname(fileURLToPath(import.meta.url)), '..');
  const pkg = JSON.parse(readFileSync(join(root, 'package.json'), 'utf8'));
  const lockPath = join(root, 'package-lock.json');
  const lock = existsSync(lockPath) ? JSON.parse(readFileSync(lockPath, 'utf8')) : null;
  const result = checkDependencies(pkg, lock);

  if (process.argv.includes('--json')) {
    console.log(JSON.stringify(result, null, 2));
  } else {
    for (const message of result.errors) console.error(`ERROR: ${message}`);
    console.log(`Resolved packages in lockfile: ${result.packageCount}`);
    console.log(
      `Packages with an install script (inert under ignore-scripts=true): ${result.installScripts.length}`,
    );
    for (const s of result.installScripts) console.log(`  ${s.name}@${s.version}`);
    if (result.errors.length === 0)
      console.log(
        'OK: all pins are exact, TypeScript is 6.x, lockfile covers every direct dependency',
      );
  }
  process.exit(result.errors.length === 0 ? 0 : 1);
}

/**
 * True when `metaUrl` (the module's import.meta.url) is the script Node was started with (`argv1`). Both sides are
 * resolved to their canonical real path: Node follows symlinks for import.meta.url but leaves process.argv[1] as
 * typed, and on Windows the drive letter or path case may differ. A plain string comparison would then be false and
 * the gate would exit 0 without checking anything.
 */
export function isMainModule(metaUrl, argv1) {
  if (!argv1) return false;
  try {
    return realpathSync.native(fileURLToPath(metaUrl)) === realpathSync.native(argv1);
  } catch {
    return false;
  }
}

if (isMainModule(import.meta.url, process.argv[1])) main();
