---
phase: 01-foundations-sign-in-and-receipt-discovery
reviewed: 2026-12-12T00:00:00Z
depth: standard
files_reviewed: 43
files_reviewed_list:
  - web/.env.example
  - web/.npmrc
  - web/.nvmrc
  - web/.prettierignore
  - web/.prettierrc.json
  - web/Dockerfile
  - web/Dockerfile.dockerignore
  - web/e2e/signin.spec.ts
  - web/eslint.config.js
  - web/index.html
  - web/nginx.conf.template
  - web/openapi-ts.config.ts
  - web/package.json
  - web/playwright.config.ts
  - web/scripts/dependency-review.mjs
  - web/scripts/dependency-review.test.mjs
  - web/src/App.test.tsx
  - web/src/App.tsx
  - web/src/api/client.ts
  - web/src/auth/AuthRoot.tsx
  - web/src/auth/RoleGuard.test.tsx
  - web/src/auth/RoleGuard.tsx
  - web/src/auth/roles.test.ts
  - web/src/auth/roles.ts
  - web/src/auth/stripAuthParams.test.ts
  - web/src/auth/stripAuthParams.ts
  - web/src/auth/userManager.test.ts
  - web/src/auth/userManager.ts
  - web/src/config.test.ts
  - web/src/config.ts
  - web/src/i18n/bs.json
  - web/src/i18n/en.json
  - web/src/i18n/i18n.test.ts
  - web/src/i18n/index.ts
  - web/src/main.tsx
  - web/src/pages/NotAvailablePage.tsx
  - web/src/pages/ProfilePage.test.tsx
  - web/src/pages/ProfilePage.tsx
  - web/src/pages/SignInPage.tsx
  - web/src/test/setup.ts
  - web/tsconfig.json
  - web/vite.config.ts
  - web/vitest.config.ts
findings:
  critical: 0
  warning: 3
  info: 7
  total: 10
  necessity: 1
status: issues_found
---

# Phase 01 (part C, web SPA): Code Review Report

**Reviewed:** 2026-12-12
**Depth:** standard
**Files Reviewed:** 43
**Status:** issues_found

## Summary

The web module is in good shape for the security focus areas. Verified against source (including the installed `oidc-client-ts` 3.5.0, `react-oidc-context` 3.3.1 and the generated hey-api client):

- The user store is `InMemoryWebStorage` (`userManager.ts:19`), so access, refresh and ID tokens never reach web storage. The test at `userManager.test.ts:21` checks both `localStorage` and `sessionStorage`.
- PKCE is the library default (`disablePKCE` is false, `response_type: 'code'`), and there is no client secret.
- Roles come from `realm_access.roles` and are filtered to a closed set (`roles.ts:4-43`). The decoder is defensive: wrong part count, bad base64, non-JSON and non-object payloads all return `[]`. The code and the test file both state that signature verification is not done here.
- There is no `dangerouslySetInnerHTML`, and ESLint bans it (`eslint.config.js:19-25`).
- The error interceptor (`client.ts:27-66`) drops the Problem Details body, so no server text reaches the UI. The generated client does route response-validator failures through `interceptors.error` with `response.ok` true, so the `contract` classification is correct. A network failure leaves `response` undefined, which gives `network`.
- `en.json` and `bs.json` have identical key sets, and the test also compares placeholders.
- The Playwright spec has no credential literals. It reads them from `E2E_*` environment variables and skips without them.
- The nginx CSP, nosniff and referrer headers are inherited by every location. No `add_header` is used inside a location, so the inheritance trap does not apply.

No Critical issues. The Warnings are a callback-cleanup gap, a platform-specific literal in a platform-neutral nginx template, and a gate script that can silently do nothing.

No `<structural_findings>` block was provided.

## Warnings

### WR-01: `stripAuthParams` ignores OIDC error callbacks, so a failed sign-in leaves `error`/`error_description` in the URL and replays the failure on reload

**File:** `web/src/auth/stripAuthParams.ts:3-11` (wired at `web/src/auth/AuthRoot.tsx:9`)
**Issue:** `CALLBACK_PARAMS` is `['code', 'state', 'session_state', 'iss']`. `react-oidc-context` treats a URL as a callback when `(code || error) && state` is present (`hasAuthParams`, `react-oidc-context.js:120`). On a failed callback, such as a user cancelling at the identity provider or an `access_denied` response, `userManager.signinCallback()` throws. The library calls `onSigninCallback` only after a successful `signinCallback()` (`react-oidc-context.js:249-252`), so the error branch never reaches `stripAuthParams`. The address bar then keeps `?error=access_denied&error_description=...&state=...`. The library has already deleted the stored state, so every reload re-enters the callback path, fails with "No matching state found" and shows the sign-in error again. Params from the identity provider stay in the address bar and history. Even on success, `error_description` and `error_uri` would not be stripped if the identity provider adds them. The test file covers only `code`, `state`, `session_state` and `iss`, so this path is untested.
**Fix:** Strip the error parameters as well, and clean up the URL when the callback fails. In `AuthRoot`, call `stripAuthParams()` when `auth.error` is set after a callback, or add an effect that does it. At minimum:
```ts
const CALLBACK_PARAMS = ['code', 'state', 'session_state', 'iss', 'error', 'error_description', 'error_uri'];
```
Add a test: URL `/?error=access_denied&state=x` becomes `/`.

### WR-02: nginx template hardcodes Docker's embedded DNS resolver, which is not overridable by environment

**File:** `web/nginx.conf.template:13`
**Issue:** `resolver 127.0.0.11 valid=10s ipv6=off;` is a Docker/Compose-specific address. Because all three proxy locations use a variable in `proxy_pass` (lines 38, 55, 67), nginx must use this resolver at request time. On any other target (Kubernetes uses `kube-dns`, and Railway, a VM or ECS use other resolvers), every `/api/` request fails with 502 even when `BACKEND_URL` is correct. `NGINX_ENVSUBST_FILTER` (Dockerfile line 31) lists only the three URL variables, so the only fix is to edit the template. That contradicts `CLAUDE.md` ("Dockerfiles ... never name a platform; configuration comes only from environment variables") and `deploy-portability`. The comment at lines 11-12 admits it ("change it for a platform with another DNS service") but gives no env knob.
**Fix:** Add a `DNS_RESOLVER` variable. Use `resolver ${DNS_RESOLVER} valid=10s ipv6=off;`, extend the filter to `^(BACKEND_URL|KEYCLOAK_URL|KEYCLOAK_PUBLIC_URL|DNS_RESOLVER)$`, and default it in the Dockerfile with `ENV DNS_RESOLVER=127.0.0.11`. Compose then needs no change. Other platforms can override it without touching the image.

### WR-03: The dependency-review gate can exit 0 without running any check

**File:** `web/scripts/dependency-review.mjs:115`
**Issue:** `if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) main();` compares two paths that are not normalized the same way. Node resolves symlinks for `import.meta.url` but not for `process.argv[1]`. When the script is reached through a symlinked directory, or on Windows with a differing drive-letter or path case, the comparison is false and `main()` never runs. The process then exits 0 with no output. For a script whose only purpose is to fail on unpinned versions or lockfile drift, silently doing nothing reads as a pass. It is the only way to get "OK" without verification.
**Fix:**
```js
import { realpathSync } from 'node:fs';
import { pathToFileURL } from 'node:url';
const invoked = process.argv[1] && pathToFileURL(realpathSync(process.argv[1])).href;
if (invoked === import.meta.url) main();
```
Add one test that spawns `node scripts/dependency-review.mjs` and asserts it prints the `Resolved packages` line.

## Info

### IN-01: PKCE state (code verifier) goes to `localStorage` through the library default state store

**File:** `web/src/auth/userManager.ts:9-10, 11-20`
**Issue:** The comment says leaving `stateStore` at the default is deliberate. I confirmed the default in `oidc-client-ts.js:1070-1074`: `window.localStorage`. The code verifier and redirect state therefore live in `localStorage` between `signinRedirect` and the callback. They are not tokens, and the library removes them. The token-storage test (`userManager.test.ts:21-50`) runs only after `storeUser` and never covers the redirect window. An XSS in that window can read the verifier, though it would also need the one-time code. The CSP (`script-src 'self'`) makes that unlikely. It is a small gap relative to the "no web storage" claim made in `web-spa-conventions`.
**Fix:** Pass `stateStore: new WebStorageStateStore({ store: window.sessionStorage })`. The state survives a same-tab redirect and is discarded with the tab. Alternatively, keep the default and reword the comment to say PKCE state is the one thing stored in web storage.

### IN-02: Sign-in configuration is split between a build-time authority and a runtime CSP origin, with a silent `localhost` default

**File:** `web/Dockerfile:21-24`, `web/nginx.conf.template:24`, `web/src/config.ts:9-10`
**Issue:** `VITE_OIDC_AUTHORITY` is baked into the bundle. If the build arg is omitted, `ARG VITE_OIDC_AUTHORITY=http://localhost:8080/realms/myaward` (the Dockerfile default) produces an image that points sign-in at localhost, with no warning. The CSP `connect-src` origin comes from a different, runtime variable, `KEYCLOAK_PUBLIC_URL`. If the two disagree, the browser's discovery and token requests are blocked by the CSP and the user only sees "Sign-in did not complete". `images.yml` passes the args explicitly, and compose defaults agree, so this is not a defect today. It is a deploy-time trap for the pilot hosts. Also, `npm run build` already runs `prebuild` (`npm run generate`), so `RUN npm run generate && npm run build` (Dockerfile line 26) generates twice.
**Fix:** Drop the default and add `RUN test -n "$VITE_OIDC_AUTHORITY"` so a missing arg fails the build. Document in `docs/CI.md` that `KEYCLOAK_PUBLIC_URL` must equal the authority's origin. Use `RUN npm run build` alone.

### IN-03: Necessity: the same-origin `/realms/` and `/resources/` proxies are live in the default stack although the stack does not use them

**File:** `web/nginx.conf.template:51-76`
**Category:** necessity
**Issue:** The template's own comment (lines 51-53) says the local flow uses the Keycloak host as the authority directly "and does not need these two locations". `deploy/docker-compose.yml:136` still sets `KEYCLOAK_URL`, so both locations are active in the shipped stack. They expose Keycloak's realm endpoints (for example `/realms/master/...`) on the SPA's origin. That adds same-origin surface (identity-provider-served pages under the app origin can reach the app's `localStorage`, which holds the PKCE state, see IN-01). This is generality without instantiation: the code is reachable but unused in every configuration the repo defines (`VITE_OIDC_AUTHORITY` is `localhost:8080` in `.env.example`, the Dockerfile, compose and `playwright.config.ts`). Whether it is needed depends on a future hosting decision (D-14), so this rests on judgment.
**Fix:** Make the two locations opt-in. For example, ship them in a separate included snippet that is rendered only when `KEYCLOAK_URL` is set, and remove `KEYCLOAK_URL` from the default compose service. Or delete them until a target needs same-origin Keycloak.

### IN-04: A 401 returns the user to the sign-in page with no explanation, and that path is not tested end to end

**File:** `web/src/api/client.ts:58-64`, `web/src/pages/SignInPage.tsx:12`, `web/src/pages/ProfilePage.test.tsx:171-178`
**Issue:** On a 401 the interceptor calls `userManager.removeUser()`. I confirmed that `react-oidc-context` listens for `userUnloaded` (`react-oidc-context.js:281-283`), so `isAuthenticated` becomes false and `App` renders `SignInPage`. `ProfilePage` unmounts in the same step, so the localized `error.unauthorized` text ("Your session has ended...") that the 401 test asserts is effectively never visible to a real user. `SignInPage` shows an alert only for `auth.error`, which is not set by a 401. The user lands on a plain sign-in form. The test mocks `removeUser`, so the 401 to sign-in transition is not exercised anywhere (`App.test.tsx` mocks `useAuth`).
**Fix:** Record the cause. For example, set a module-level or query-cache flag in the interceptor that `SignInPage` reads to show `t('error.unauthorized')`. Add one test with the real `AuthProvider` or a stubbed event source covering 401, then sign-in page, then message.

### IN-05: The `userManager` test does not assert PKCE

**File:** `web/src/auth/userManager.test.ts:57-62`
**Issue:** The test is titled as the code flow with the public client, and the conventions require PKCE. It checks `response_type`, `client_id`, `redirect_uri` and the absence of `client_secret`, but not `userManager.settings.disablePKCE`. Someone could set `disablePKCE: true` and the suite would stay green.
**Fix:** Add `expect(userManager.settings.disablePKCE).toBe(false);`.

### IN-06: `ProfilePage` loading and error states have no heading

**File:** `web/src/pages/ProfilePage.tsx:15-26, 31`
**Issue:** The `<h1>` is rendered only in the success branch. In the loading and error states the `<main>` landmark contains just a status or alert paragraph and the buttons. After the redirect, screen-reader users get no page title, and the sign-out button is the first named control. The `NotAvailablePage` and `SignInPage` do have an `h1` and focus handling, so the pages are inconsistent.
**Fix:** Render `<h1>{t('profile.title')}</h1>` before `content` in all three states.

### IN-07: Dependency-review tests are not run by any script or workflow, and the Playwright trace setting never fires

**File:** `web/package.json:9-24`, `.github/workflows/web.yml:49-68`, `web/playwright.config.ts:10, 12`
**Issue:** `vitest.config.ts` includes only `src/**`. `package.json` has no `node --test` script, and `web.yml` never runs `scripts/dependency-review.test.mjs`. The gate's own tests (13 cases) therefore run only if someone invokes them by hand. The gate itself is a documented manual step, but its tests can rot silently. Separately, `retries: 0` with `trace: 'on-first-retry'` means a trace is never recorded, so a failing local e2e run produces no trace.
**Fix:** Add `"test:scripts": "node --test scripts/*.test.mjs"` to `package.json` and a CI step for it. Set `trace: 'retain-on-failure'` in `playwright.config.ts`.

---

_Reviewed: 2026-12-12_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
