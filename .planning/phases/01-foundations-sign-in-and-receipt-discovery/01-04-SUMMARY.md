---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 04
subsystem: web-supply-chain
tags: [npm, supply-chain, exact-pins, lockfile, overrides, node-test]
status: complete

requires:
  - phase: 01-01
    provides: "repository layout with web/ directory reserved for the SPA"
provides:
  - "web/package.json with 29 exact-pinned direct dependencies, TypeScript 6.0.3, npm scripts, and an exact-pinned overrides block (cross-spawn 7.1.2, js-yaml 4.3.3)"
  - "web/package-lock.json (325 packages, integrity hashes, resolved without installing); npm audit reports 0 vulnerabilities"
  - "web/.npmrc (ignore-scripts, save-exact, engine-strict, fund=false) and web/.nvmrc"
  - "web/scripts/dependency-review.mjs gate (exact pins, exact overrides, TypeScript major 6, lockfile presence and drift, install-script report) with 13 node:test cases"
  - "docs/dependency-review/web-phase1.md with registry-sourced evidence per package and the recorded human decision (approved with overrides, 2026-12-10)"
affects: [01-07 web app, 01-12 ci]

actuals:
  tokens: 6050
  tasks: 2
  commits: 2
plan_head_before: 78cb6a0821fb403689761fdb3c1633f726050cfb
plan_head_after: 95d646964d38cd916a19fc461d728eb7874125d8

tech-stack:
  added: [react 19.3.1, vite 8.4.2, typescript 6.0.3, vitest 5.1.2, "@hey-api/openapi-ts 0.99.0", "@playwright/test 1.65.2", "eslint 9.39.5", "and 20 more, all exact"]
  patterns:
    - "Dependency review gate: pure checkDependencies(pkg, lock) function, node:test positive and negative cases, CLI wrapper"
    - "Lockfile resolved with npm install --package-lock-only --ignore-scripts; nothing installed until plan 01-07 runs npm ci against the approved lockfile"

key-files:
  created:
    - web/package.json
    - web/package-lock.json
    - web/.npmrc
    - web/.nvmrc
    - web/scripts/dependency-review.mjs
    - web/scripts/dependency-review.test.mjs
    - docs/dependency-review/web-phase1.md
  modified: []

key-decisions:
  - "Human review result: approved with overrides. cross-spawn pinned to 7.1.2 and js-yaml to 4.3.3 through npm overrides to clear the dev-only audit findings in the @hey-api/openapi-ts chain; npm audit now reports 0 vulnerabilities"
  - "engines.node is >=22.22.2 (plan said >=22.18.0) because jsdom 31.1.0 requires it and engine-strict is on"
  - "react and react-dom listed under github.com/react/react accepted as the same project as facebook/react"
  - "react-router, react-hook-form and web QR libraries stay out of Phase 1 (no consumer)"

patterns-established:
  - "Overrides are held to the same exact-pin rule as direct dependencies"
  - "A reviewed lockfile change after approval is diffed by version (before and after) and every moved package is reported"

requirements-completed: []

duration: "interactive, spans a human-verify checkpoint"
completed: 2026-12-10
---

# Phase 01 Plan 04: Web Dependency Review Summary

Exact-pinned web dependency set (29 packages, TypeScript 6.0.3) resolved to a lockfile without installing or running any script, reviewed and approved by the project owner with two security overrides (cross-spawn 7.1.2, js-yaml 4.3.3), npm audit at 0 vulnerabilities.

## Accomplishments

- Task 1 (tracer, commit fe7f61b): manifest, lockfile, `.npmrc`, `.nvmrc`, the review script with tests and the registry-sourced review report. Review script and report data come from real `npm view` and downloads-API output.
- Task 2 (human-verify, blocking-human): the owner replied "Approved with overrides". The overrides option from the audit section was applied (commit 95d6469) and the Decision section of the review report filled in.
- Override effect on the lockfile (diffed by version before and after): cross-spawn 7.0.6 to 7.1.2, js-yaml 4.2.0 to 4.3.3, and the nested `@eslint/eslintrc/node_modules/js-yaml` 4.3.3 removed because the top-level copy now satisfies it (326 to 325 packages). No other package version moved.
- Gate extended: non-exact overrides (top-level or nested) are rejected; 3 new tests (13 total).

## Task Commits

1. Task 1 tracer: `fe7f61b` feat(01-04): exact-pinned web dependency set, lockfile and review report
2. Task 2 checkpoint outcome: `95d6469` fix(01-04): approve web dependency set with cross-spawn and js-yaml overrides

Note on `commits: 2`: the raw count `git rev-list --count 78cb6a0..HEAD` was 4 at SUMMARY time, because plan 01-05 ran concurrently on the same working tree and committed `a45b6fa` and `4b6cb07` in between. Those two belong to 01-05 and are excluded; the 2 listed above are this plan's own commits. `actuals.tokens` is chars/4 over added lines in the two commits excluding the generated `package-lock.json` (including it would be about 48,300).

## Verification Run

| Check | Result |
|-------|--------|
| `node --test "web/scripts/**/*.test.mjs"` | 13 pass, 0 fail |
| `cd web && npm ci --dry-run --ignore-scripts` | pass (adds 325 packages, nothing installed) |
| `node web/scripts/dependency-review.mjs` | exit 0, OK; one install-script package (fsevents 2.3.3, optional macOS only, inert under ignore-scripts) |
| `test ! -d web/node_modules` | pass, nothing installed |
| `npm audit` (read-only, lockfile) | found 0 vulnerabilities (was 5: 2 high, 3 critical) |
| Overrides exercised against the generator | not run: nothing is installed in this plan; first `npm run generate` in plan 01-07 or CI is the real test |

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking] Test glob form.** `node --test web/scripts/` (the plan's automated verify form) was replaced by the quoted glob `node --test "web/scripts/**/*.test.mjs"` so test discovery is explicit. Commit fe7f61b.

**2. [Rule 3 - Blocking] engines.node raised to >=22.22.2.** jsdom 31.1.0 declares `^22.22.2 || ^24.15.0 || >=26.0.0` and `.npmrc` has `engine-strict=true`; the plan's `>=22.18.0` would fail install. Accepted by the reviewer. Commit fe7f61b.

**3. [Rule 2 - Missing critical] Lockfile-drift check added to the review script.** The plan's "removing a dependency from package.json without updating the lockfile makes npm ci fail" does not hold (npm ci tolerates a removed dependency), so the script compares the lockfile root entry against package.json and reports drift, with 2 negative tests. Commit fe7f61b.

**4. [Rule 3 - Blocking] `@testing-library/dom` 10.4.2 added.** Required peer of `@testing-library/react` 16 and `jest-dom` 8; not in the plan's list. Commit fe7f61b.

**5. [Checkpoint outcome] npm overrides block added and overrides gate check.** Per the user's decision (cross-spawn 7.1.2, js-yaml 4.3.3). The review script and its tests were extended so overrides must be exact pins (otherwise a ranged override would bypass the pinning gate). Commit 95d6469.

Other accepted points recorded in the review report: react/react repository alias, 9 SUS too-new and 5 NEW (not in audit) packages accepted on the shown evidence.

## Issues Encountered

None blocking. The review report's audit section still describes the lockfile as first reviewed (5 findings) and now points to the Decision section for the post-override result of 0 findings.

## Known Stubs

None.

## Threat Flags

None. Mitigations T-01-16, T-01-17 and T-01-SC hold: ignore-scripts on, exact pins enforced with tested negatives (now including overrides), blocking human review done before any install, lockfile integrity hashes present.

## Notes for Downstream Plans

- Plan 01-07 may now run `npm ci` in `web/` (the review gate is approved). If `npm run generate` fails with the overrides in place, revisit the cross-spawn 7.1.2 / js-yaml 4.3.3 pins rather than dropping the review.
- `ignore-scripts=true` means Playwright browsers need an explicit `npx playwright install` step.
- FND-01 (one OpenAPI contract generates web and mobile clients, CI builds all) is not complete after this plan; this plan delivers only the reviewed web dependency prerequisite. Requirement left unchecked for the plans that deliver the generation and CI.

## Self-Check: PASSED

- web/package.json, web/package-lock.json, web/.npmrc, web/.nvmrc, web/scripts/dependency-review.mjs, web/scripts/dependency-review.test.mjs, docs/dependency-review/web-phase1.md exist.
- Commits fe7f61b and 95d6469 are ancestors of HEAD.
