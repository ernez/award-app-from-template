---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 07
subsystem: web
tags: [react, vite, oidc, keycloak, hey-api, tanstack-query, zod, i18next, vitest, playwright]
status: complete

requires:
  - phase: 01-01
    provides: "GET /api/me, contract/openapi.json, backend on 8081"
  - phase: 01-02
    provides: "Keycloak realm with public client myaward-ui, Compose stack, git-ignored src/api/generated"
  - phase: 01-04
    provides: "approved, exact-pinned web dependency set and lockfile"
  - phase: 01-05
    provides: "bootstrapped Admin, Company and Shopper users"
provides:
  - "web/ React SPA: Keycloak sign-in (Authorization Code + PKCE, in-memory tokens), profile from GET /api/me, role guard, not-available page, sign-out, English and Bosnian"
  - "Typed client, TanStack Query options and Zod schemas generated from contract/openapi.json by @hey-api/openapi-ts 0.99.0 (response validation wired into the SDK)"
  - "ESLint, Prettier, Vitest coverage gate (70) and five Playwright specs"
affects: [01-12 ci, 01-13 verification, later web phases]

actuals:
  tokens: 13400
  tasks: 3
  commits: 5
plan_head_before: 32035776e9b63d9741b07456b6d8349d2a6503ff
plan_head_after: 16e659106f9389a1020d1d91ffad9e1f9c90fcfc

tech-stack:
  added: []
  patterns:
    - "Generated client wrapped by one module (api/client.ts): bearer request interceptor, 401 drops the session, error interceptor maps every failure to an ApiError kind with no server text"
    - "Role claims decoded from the access token for UI gating only; server authoritative"
    - "Catalog keys en/bs compared by symmetric difference in a test"

key-files:
  created:
    - web/openapi-ts.config.ts
    - web/vite.config.ts
    - web/vitest.config.ts
    - web/tsconfig.json
    - web/index.html
    - web/.env.example
    - web/eslint.config.js
    - web/.prettierrc.json
    - web/.prettierignore
    - web/playwright.config.ts
    - web/e2e/signin.spec.ts
    - web/src/main.tsx
    - web/src/App.tsx
    - web/src/config.ts
    - web/src/api/client.ts
    - web/src/auth/userManager.ts
    - web/src/auth/AuthRoot.tsx
    - web/src/auth/stripAuthParams.ts
    - web/src/auth/roles.ts
    - web/src/auth/RoleGuard.tsx
    - web/src/pages/SignInPage.tsx
    - web/src/pages/ProfilePage.tsx
    - web/src/pages/NotAvailablePage.tsx
    - web/src/i18n/index.ts
    - web/src/i18n/en.json
    - web/src/i18n/bs.json
    - web/src/test/setup.ts
  modified:
    - web/package.json
    - web/scripts/dependency-review.mjs
    - web/scripts/dependency-review.test.mjs

key-decisions:
  - "The first npm run generate with the approved overrides (cross-spawn 7.1.2, js-yaml 4.3.3) succeeded: 18 generated files, tsc clean"
  - "Response validation uses the sdk plugin option validator { request: false, response: true }, so the generated Zod schema runs inside the client and a body missing a required field becomes a contract error"
  - "The generated client throws only the parsed body or text and loses the status, so an error interceptor maps response status (or its absence, or a 2xx with a failed schema) to an ApiError kind: unauthorized, forbidden, server, network, contract, unknown"
  - "API base URL is window.location.origin (same origin, no host literal) because Node's Request in the jsdom test environment rejects relative URLs"
  - "The language switch lives in App.tsx (rendered on every screen) instead of a separate component file"
  - "Playwright credentials come from the E2E_* environment variables; they were taken from deploy/.env.example, whose values equal the local placeholders"

patterns-established:
  - "Never render server error text: UI shows catalog text chosen by ApiError kind"
  - "Prettier endOfLine auto because the repository checks out CRLF on Windows"

requirements-completed: [AUTH-01, FND-01]

duration: "about 1 h of work across a rate-limit pause"
completed: 2026-12-12

coverage:
  - id: D1
    description: "TypeScript client, query options and Zod schemas generated from the contract; tsc passes on generated code (FND-01)"
    requirement: FND-01
    verification:
      - kind: other
        ref: "cd web && npm run generate && npx tsc --noEmit"
        status: pass
    human_judgment: false
  - id: D2
    description: "Admin sign-in through Keycloak shows the user's own name, email and role from GET /api/me (AUTH-01)"
    requirement: AUTH-01
    verification:
      - kind: e2e
        ref: "web/e2e/signin.spec.ts#admin signs in through Keycloak and sees the own name, email and administrator role"
        status: pass
      - kind: unit
        ref: "web/src/pages/ProfilePage.test.tsx"
        status: pass
    human_judgment: false
  - id: D3
    description: "Tokens held in memory only; callback parameters stripped from the address bar"
    verification:
      - kind: unit
        ref: "web/src/auth/userManager.test.ts#keeps the signed-in user in memory and never writes token material to web storage"
        status: pass
      - kind: unit
        ref: "web/src/auth/stripAuthParams.test.ts"
        status: pass
    human_judgment: false
  - id: D4
    description: "Shopper, Customer, role-less and garbled-token users get the not-available page with sign-out"
    verification:
      - kind: unit
        ref: "web/src/auth/RoleGuard.test.tsx, web/src/App.test.tsx"
        status: pass
      - kind: e2e
        ref: "web/e2e/signin.spec.ts#shopper signs in on the web and sees the not-available page, no profile"
        status: pass
    human_judgment: false
  - id: D5
    description: "401, 403, 500, network failure and contract drift show localized error with retry, never server text"
    verification:
      - kind: unit
        ref: "web/src/pages/ProfilePage.test.tsx"
        status: pass
    human_judgment: false
  - id: D6
    description: "English and Bosnian catalogs with identical keys, switchable"
    verification:
      - kind: unit
        ref: "web/src/i18n/i18n.test.ts, web/src/App.test.tsx#switches the whole interface to Bosnian and back"
        status: pass
    human_judgment: true
    rationale: "Translation quality of the Bosnian text needs a native speaker's review"
  - id: D7
    description: "Google sign-in through kc_idp_hint"
    verification:
      - kind: unit
        ref: "web/src/App.test.tsx#offers both sign-in buttons when nobody is signed in (hint passed, flow not exercised)"
        status: pass
    human_judgment: true
    rationale: "No Google OAuth client exists yet (plan 01-03); the Google consent flow was not run"
---

# Phase 01 Plan 07: Web sign-in surface Summary

A React/Vite single-page app where Admin and Company sign in through Keycloak (Authorization Code + PKCE, tokens in memory only), see their own name, email and role from `GET /api/me` through a client generated from `contract/openapi.json`, and every other role or unreadable token is turned away; English and Bosnian.

## What was built

- **Task 1 (tracer, d1d76c4):** `openapi-ts.config.ts` (typescript, sdk with response validator, client-fetch, tanstack-query, zod) generates `src/api/generated` (git-ignored). `api/client.ts` adds the bearer interceptor, drops the session on 401 and maps every failure to an `ApiError` kind. `ProfilePage` uses `getMeOptions()`; a body without `subject` is an error, not an empty page.
- **Task 2 (cec8658 red tests, 3c92408 green):** `rolesFromAccessToken` (payload decode only, unreadable token gives `[]`), `RoleGuard` (admin and company), `NotAvailablePage` (focus on heading, sign-out), sign-out on the profile page, `bs.json`, language switch with `aria-pressed`, `document.documentElement.lang` follows the language.
- **Task 3 (c34dac5, 16e6591):** ESLint flat config (dangerouslySetInnerHTML banned, verified by mutation), Prettier, coverage thresholds 70, Playwright config and five specs.

## Verification results

| Check | Result |
|-------|--------|
| `npm run generate` (first real use of the cross-spawn and js-yaml overrides with @hey-api/openapi-ts 0.99.0) | PASS, 18 files, no problems |
| `npx tsc --noEmit` | PASS |
| `npm run lint` (`--max-warnings 0`) | PASS |
| `npm run format:check` | PASS |
| `npm run test:coverage` | PASS, 8 files, 60 tests; statements 98.23, branches 95.45, functions 96.87, lines 98.18 (thresholds 70) |
| `npm run build` | PASS, `web/dist/index.html` produced |
| `node web/scripts/dependency-review.mjs`, `node --test scripts/dependency-review.test.mjs` | PASS (13 tests) |
| `npm ci --dry-run --ignore-scripts` | PASS; only the `scripts` object of package.json differs from the approved one |
| `git ls-files -- web/src/api/generated` | empty; contract file unchanged |
| `grep dangerouslySetInnerHTML web/src` | none; no `localStorage`/`sessionStorage` in non-test source |
| Playwright, 5 specs against the real Compose Keycloak 26.8.2 and the running backend, bootstrapped users | PASS 5/5: admin sign-in, shopper refused, sign-out, wrong password stays on Keycloak with its error, reload then one-click SSO sign-in (confirms the in-memory-store assumption, research A5) |

Mutation checks: removing `userStore` from `userManager.ts` fails the storage test; adding `dangerouslySetInnerHTML` fails lint.

### Not run

- **Google sign-in (manual UAT step 4): NOT RUN.** No Google OAuth client exists (plan 01-03). The unit test only proves the `kc_idp_hint: google` parameter is passed.
- **Manual UAT steps 2 (Company user in the browser) and 6 (backend stopped, localized error with retry): NOT RUN as manual browser steps.** The Company role is covered only by the RoleGuard unit test; the Company user was bootstrapped but not signed in through a browser. Backend-down is covered by the network-failure unit test, not in a real browser.
- Steps 1, 3 and 5 are covered by the Playwright specs above.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking] Plan 01-04 scripts reformatted**
- **Found during:** Task 3
- **Issue:** `prettier --check .` failed on `web/scripts/dependency-review.mjs` and `.test.mjs` (plan 01-04 files); ESLint also reported `process`/`console` undefined in `.mjs` files.
- **Fix:** formatted both files (whitespace only; their 13 node tests still pass) and included `.mjs` in the node/browser globals block.
- **Files modified:** `web/scripts/dependency-review.mjs`, `web/scripts/dependency-review.test.mjs`, `web/eslint.config.js`
- **Commit:** 16e6591

**2. [Rule 2 - Missing critical functionality] Two extra test files**
- **Found during:** Task 3
- **Issue:** the plan's threat mitigation T-01-27 requires a test that no token material reaches web storage, and `config.ts` must be tested for its startup failure; neither file was in `files_modified`.
- **Fix:** added `web/src/auth/userManager.test.ts` and `web/src/config.test.ts`.
- **Commit:** c34dac5

**3. [Rule 1 - Bug] `ProfilePage.test.tsx` touched in Task 2**
- Adding sign-out to the profile page made `useAuth` required, so the Task 1 test file now mocks `react-oidc-context` and has a sign-out test. It is outside Task 2's `<files>` list (13 paths changed in the Task 2 commits, including this one). Commit 3c92408.

**4. [Rule 3 - Blocking] Error mapping and base URL**
- The generated client throws only the response body, so the HTTP status is lost for 401/403 with empty bodies; an error interceptor in `api/client.ts` (a Task 1 file) maps status to an error kind. The base URL is `window.location.origin` rather than a bare relative URL because Node's `Request` rejects relative URLs in the jsdom test environment.

**5. [Plan inconsistency, resolved]**
- Task 1 says `userManager.ts` contains the client id `myaward-ui` while `config.ts` must read `VITE_OIDC_CLIENT_ID`. The client id comes from the env value (`.env.example` sets `myaward-ui`); `myaward-ui` appears in a comment in `userManager.ts`.
- The plan says `onSigninCallback` removes the query entirely, the test spec says unrelated parameters are kept; the implementation removes `code`, `state`, `session_state` and `iss` and keeps others.
- Acceptance "grep password in signin.spec.ts shows only environment variable reads": the file has identifiers named `password` but no credential literal.

**6. Task 2 TDD:** red tests were run (4 files failing to import or assert) and committed separately (cec8658) before the implementation (3c92408).

**7. Language switch** lives in `App.tsx` rather than its own file (no file was budgeted for it); it appears on every screen.

**Total deviations:** 7 (1 blocking fix to a prior plan's files, 1 missing-critical addition, 1 bug-driven test edit, plus plan inconsistencies). **Impact:** none on scope; 5 commits touching web/ only. File footprints: Task 1 21 paths, Task 2 4 + 9 paths, Task 3 9 + 2 paths (the 2 extras named above; the 2 lint-driven `scripts` files are named in deviation 1).

## Notes

- The OIDC state store is the library default (localStorage): it holds only the short-lived PKCE and redirect state during the round trip, not tokens; it is removed after the callback. The user store is in memory.
- `npx playwright install chromium` downloaded a Chrome headless shell binary (123.8 MiB) from the Playwright CDN, not an npm lifecycle script.
- To run the e2e specs I created `deploy/.env` (git-ignored) as a copy of `.env.example`, started Docker Desktop, ran Compose, applied `set-backend-secret.mjs`, ran the backend via `deploy/scripts/dev-backend.sh`, then stopped the backend and Compose containers (volumes kept). The workspace hook blocked reading `deploy/.env` directly, so the E2E credentials and the secret script used `deploy/.env.example`, which holds the same placeholder values.
- `commits: 5` counts this plan's own commits; `git rev-list plan_head_before..HEAD` gives 12 because plans 01-06 and 01-08 committed concurrently on the same branch.

## Known Stubs

None.

## Threat Flags

None. Threats T-01-27 to T-01-30 are mitigated as planned (storage test, guard documented as UI-only, PKCE with callback stripping, catalog-only error text); T-01-SC: no dependency added, only package.json scripts changed.

## Self-Check: PASSED

All created files exist; commits d1d76c4, cec8658, 3c92408, c34dac5, 16e6591 are on the branch.
