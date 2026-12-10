# Web dependency review, Phase 1

Plan 01-04, requirement FND-01, threat T-01-SC. Reviewed set: `web/package.json` and `web/package-lock.json`.
Nothing from this set has been installed: the lockfile was resolved with `npm install --package-lock-only --ignore-scripts`, no `node_modules` exists, and no package script has run. `web/.npmrc` sets `ignore-scripts=true`.

Data below was collected on 2026-12-10 from the npm registry (`npm view <pkg> time --json`, `npm view <pkg>@<version> repository.url scripts`) and the public downloads API (`https://api.npmjs.org/downloads/point/last-week/<pkg>`). Nothing was filled in by hand; `unavailable` would mark a field that could not be fetched (there are none).

## Direct dependencies (29)

| Package | Version | Runtime or dev | Published (this version) | Weekly downloads | Source repository | Declares an install script | Legitimacy audit flag |
|---------|---------|----------------|--------------------------|------------------|-------------------|----------------------------|-----------------------|
| @tanstack/react-query | 5.108.7 | runtime | 2026-12-08 | 97,635,267 | https://github.com/TanStack/query | no | SUS too-new |
| i18next | 27.2.11 | runtime | 2026-12-04 | 40,312,697 | https://github.com/i18next/i18next | no | SUS too-new |
| oidc-client-ts | 3.5.0 | runtime | 2026-03-13 | 3,921,542 | https://github.com/authts/oidc-client-ts | no | OK / not flagged |
| react | 19.3.1 | runtime | 2026-10-14 | 290,415,869 | https://github.com/react/react | no | OK / not flagged |
| react-dom | 19.3.1 | runtime | 2026-10-14 | 274,934,995 | https://github.com/react/react | no | OK / not flagged |
| react-i18next | 18.0.3 | runtime | 2026-11-19 | 29,492,911 | https://github.com/i18next/react-i18next | no | SUS too-new |
| react-oidc-context | 3.3.1 | runtime | 2026-03-13 | 1,297,098 | https://github.com/authts/react-oidc-context | no | OK / not flagged |
| zod | 4.6.7 | runtime | 2026-10-12 | 476,110,112 | https://github.com/colinhacks/zod | no | OK / not flagged |
| @eslint/js | 9.39.5 | dev | 2026-07-10 | 188,660,367 | https://github.com/eslint/eslint | no | OK / not flagged |
| @hey-api/openapi-ts | 0.99.0 | dev | 2026-06-22 | 8,762,664 | https://github.com/hey-api/hey-api | no | OK / not flagged |
| @playwright/test | 1.65.2 | dev | 2026-12-01 | 147,360,983 | https://github.com/microsoft/playwright | no | SUS too-new |
| @testing-library/dom | 10.4.2 | dev | 2026-09-13 | 133,914,923 | https://github.com/testing-library/dom-testing-library | no | OK / not flagged |
| @testing-library/jest-dom | 8.0.0 | dev | 2026-11-19 | 109,895,918 | https://github.com/testing-library/jest-dom | no | OK / not flagged |
| @testing-library/react | 16.3.3 | dev | 2026-08-27 | 107,471,079 | https://github.com/testing-library/react-testing-library | no | OK / not flagged |
| @testing-library/user-event | 14.6.15 | dev | 2026-12-10 | 101,089,495 | https://github.com/testing-library/user-event | no | NEW (not in audit): version published within 14 days |
| @types/node | 22.20.8 | dev | 2026-12-10 | 728,583,082 | https://github.com/DefinitelyTyped/DefinitelyTyped | no | NEW (not in audit): version published within 14 days |
| @types/react | 19.3.3 | dev | 2026-11-25 | 264,329,771 | https://github.com/DefinitelyTyped/DefinitelyTyped | no | OK / not flagged |
| @types/react-dom | 19.3.0 | dev | 2026-09-09 | 221,550,507 | https://github.com/DefinitelyTyped/DefinitelyTyped | no | OK / not flagged |
| @vitejs/plugin-react | 6.3.1 | dev | 2026-12-02 | 154,565,668 | https://github.com/vitejs/vite-plugin-react | no | SUS too-new |
| @vitest/coverage-v8 | 5.1.2 | dev | 2026-11-25 | 73,088,227 | https://github.com/vitest-dev/vitest | no | OK / not flagged |
| eslint | 9.39.5 | dev | 2026-07-10 | 224,010,492 | https://github.com/eslint/eslint | no | SUS too-new |
| eslint-plugin-react-hooks | 7.1.1 | dev | 2026-04-17 | 124,299,402 | https://github.com/facebook/react | no | OK / not flagged |
| globals | 17.15.0 | dev | 2026-12-01 | 334,439,860 | https://github.com/sindresorhus/globals | no | NEW (not in audit): version published within 14 days |
| jsdom | 31.1.0 | dev | 2026-12-10 | 175,727,117 | https://github.com/jsdom/jsdom | no | NEW (not in audit): version published within 14 days |
| prettier | 3.10.2 | dev | 2026-12-03 | 207,154,736 | https://github.com/prettier/prettier | no | NEW (not in audit): version published within 14 days |
| typescript | 6.0.3 | dev | 2026-04-16 | 480,265,436 | https://github.com/microsoft/TypeScript | no | OK / not flagged |
| typescript-eslint | 8.75.0 | dev | 2026-12-07 | 127,352,758 | https://github.com/typescript-eslint/typescript-eslint | no | SUS too-new |
| vite | 8.4.2 | dev | 2026-12-08 | 311,913,774 | https://github.com/vitejs/vite | no | SUS too-new |
| vitest | 5.1.2 | dev | 2026-11-25 | 205,754,283 | https://github.com/vitest-dev/vitest | no | SUS too-new |

Reading the flags:

- **SUS too-new** (9 packages): the research Package Legitimacy Audit flagged these only because the registry's latest release was days old when the audit ran. The pinned version's own publish date is shown in the column above. Each has tens of millions of weekly downloads and a long-lived source repository under the expected organisation. The research text says twelve packages and names eleven; two of them (react-router, react-hook-form) are deliberately not installed (see below), leaving the nine marked here.
- **NEW (not in audit)** (5 packages): jsdom, @testing-library/user-event, @types/node, globals and prettier. They were not in the research audit and their pinned version was published within the last 14 days (three of them, jsdom, user-event and @types/node, today). They are included here so the reviewer sees them; the same download and repository evidence applies.
- Source repository note for the reviewer: the registry lists react and react-dom under `github.com/react/react`, while the research audit and eslint-plugin-react-hooks record `facebook/react`. Confirm on npmjs.com that this is the same project (an organisation rename) before approving. The registry maintainers for react are `fb` and `react-bot` (opensource+npm@fb.com, react-core@meta.com).
- Install scripts: no direct dependency declares a preinstall, install or postinstall script.

Version choices made at execution (not in the research table): react-i18next 18.0.3 (peer `i18next >= 27.0.1`, `react >= 18`), @eslint/js 9.39.5 (matches eslint 9.39.5), @testing-library/dom 10.4.2 (required peer of @testing-library/react and jest-dom 8), @types/node 22.20.8 (matches the Node 22 runtime, accepted by vite and vitest peer ranges), jsdom 31.1.0, @testing-library/react 16.3.3, @testing-library/jest-dom 8.0.0 (peer `vitest >=5 <6`), @testing-library/user-event 14.6.15, eslint-plugin-react-hooks 7.1.1, globals 17.15.0, prettier 3.10.2, @types/react 19.3.3, @types/react-dom 19.3.0. Every peer range and engines field was checked with `npm view <pkg>@<version> peerDependencies engines`.

`engines.node` is `>=22.22.2` instead of the plan's `>=22.18.0`: jsdom 31.1.0 declares `^22.22.2 || ^24.15.0 || >=26.0.0` and `.npmrc` has `engine-strict=true`, so a lower floor would fail on install. Local Node is 22.23.2.

## Lockfile facts

- Resolved packages in the lockfile: 326 (16 are production dependencies of the browser bundle, the rest are dev tooling).
- Every lockfile entry has an `integrity` hash and a `resolved` URL on `https://registry.npmjs.org/`; no git, file or tarball-URL dependency.
- Exact pins: `node web/scripts/dependency-review.mjs` exits 0 (no caret, tilde, range or tag; TypeScript 6.0.3; lockfile root matches package.json).

## Transitive packages with install scripts

`node web/scripts/dependency-review.mjs` lists packages whose lockfile entry has `hasInstallScript`:

| Package | Version | Script | Why it is inert |
|---------|---------|--------|-----------------|
| fsevents | 2.3.3 | `install: node-gyp rebuild` | Optional macOS-only dependency (`os: darwin`); not built on Windows or Linux,. |

That is the only one. `ignore-scripts=true` in `web/.npmrc` stops it and any lifecycle script added later by a transitive update from running during `npm ci` or `npm install`. A consequence to know about: tools that download binaries in a postinstall step must be fetched explicitly. Playwright browsers are installed with `npx playwright install`, a separate, visible step in plan 01-07 or CI.

## npm audit result (needs a human decision)

`npm audit` against the resolved lockfile reports 5 vulnerabilities (2 high, 3 critical), all in the dev-only chain of `@hey-api/openapi-ts` 0.99.0, none in the 16 production packages:

| Package | Severity | Resolved here | Advisory (from npm audit) |
|---------|----------|---------------|---------------------------|
| cross-spawn | critical | 7.0.6 (vulnerable range 7.0.0 - 7.1.0; npm dist-tag `7x` is 7.1.2) | Command and argument injection on Windows when spawning batch files (GHSA-ghv9-86vm-4v8m, GHSA-m6qr-m48x-3xhh, GHSA-w3gc-668g-rf8f) |
| js-yaml | high | 4.2.0 under @hey-api/json-schema-ref-parser (vulnerable range 4.0.0 - 4.3.1; v4-legacy tag is 4.3.3); a nested 4.3.3 is used by @eslint/eslintrc | Quadratic CPU consumption in merge keys and !!omap (GHSA-52cp-r559-cp3m, GHSA-5p4m-2wfm-xmqj, GHSA-2883-xcg3-v3hh) |
| @hey-api/json-schema-ref-parser, @hey-api/shared, @hey-api/openapi-ts | high, critical, critical | 0.99.0 | Flagged only because they depend on the two packages above |

Context: the generator runs on a developer machine or in CI against our own hand-written `contract/openapi.json`; it is not part of the shipped bundle. The suggested `npm audit fix --force` would downgrade @hey-api/openapi-ts to 0.97.0, which the research does not support (0.99.0 was exercised in the spike), so it was not applied. The reviewer chose the `overrides` option (cross-spawn 7.1.2, js-yaml 4.3.3); see Decision below. The counts in this section describe the lockfile as first reviewed, before the overrides.

## Deliberately not installed

| Package | Why not now |
|---------|-------------|
| react-router | No Phase 1 consumer (sign-in page and role landing need no routing library, D-03). Phase 2 adds it through this same review. It is also flagged SUS too-new in the research audit and needs Node >= 22.22.0. |
| react-hook-form | No Phase 1 form. Added with the first real form through this review. Flagged SUS too-new in the research audit. |
| Any web QR scanning library | Scanning is a mobile capability in Phase 1; a web scanner is only needed if a later phase requires it. |
| keycloak-js | Locks the SPA to Keycloak; oidc-client-ts and react-oidc-context stay vendor-neutral. |

## Decision

**approved with overrides** (2026-12-10), reviewer: the project owner (checkpoint reply "Approved with overrides").

The reviewed dependency set (29 direct packages, exact pins, lockfile with integrity hashes, no installed `node_modules`) is approved as listed above, with the following override applied from the audit section.

Overrides added to `web/package.json` (exact pins, enforced by `scripts/dependency-review.mjs`):

| Package | Pinned to | Was resolved as | Reason |
|---------|-----------|-----------------|--------|
| cross-spawn | 7.1.2 | 7.0.6 | Fixes the Windows command/argument injection advisories (GHSA-ghv9-86vm-4v8m, GHSA-m6qr-m48x-3xhh, GHSA-w3gc-668g-rf8f) in the @hey-api/openapi-ts dev chain. |
| js-yaml | 4.3.3 | 4.2.0 (plus a nested 4.3.3 under @eslint/eslintrc) | Fixes the quadratic CPU consumption advisories (GHSA-52cp-r559-cp3m, GHSA-5p4m-2wfm-xmqj, GHSA-2883-xcg3-v3hh). The nested duplicate under @eslint/eslintrc is now deduplicated into the single top-level 4.3.3. |

The lockfile was regenerated with `npm install --package-lock-only --ignore-scripts`. Compared with the reviewed lockfile, only these entries changed: cross-spawn 7.0.6 to 7.1.2, js-yaml 4.2.0 to 4.3.3, and the removed nested `@eslint/eslintrc/node_modules/js-yaml` 4.3.3 (now shared). No other package version moved; the package count went from 326 to 325. The override was not exercised against the generator (nothing is installed in Phase 1); plan 01-07 or the first `npm run generate` will exercise it, and a break there is the signal to revisit.

`npm audit` after the overrides: `found 0 vulnerabilities` (was 5: 2 high, 3 critical). `npm audit fix --force` was not used.

Accepted deviations:

- `engines.node` is `>=22.22.2` instead of the plan's `>=22.18.0`, because jsdom 31.1.0 requires it and `.npmrc` sets `engine-strict=true`.
- The registry lists react and react-dom under `github.com/react/react` while the research audit records `facebook/react`; accepted as the same project (organisation rename), registry maintainers `fb` and `react-bot`.
- The 9 "SUS too-new" and 5 "NEW (not in audit)" flags are accepted on the evidence shown (download counts, expected source organisations, no install scripts).
- fsevents (optional, macOS-only install script) is accepted; it is inert under `ignore-scripts=true`.

