---
phase: 01-foundations-sign-in-and-receipt-discovery
fixed_at: 2026-12-12T18:20:00Z
review_path: .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-REVIEW-web.md
iteration: 1
findings_in_scope: 3
fixed: 3
skipped: 0
status: all_fixed
---

# Phase 01 (part C, web SPA): Code Review Fix Report

**Fixed at:** 2026-12-12
**Source review:** `.planning/phases/01-foundations-sign-in-and-receipt-discovery/01-REVIEW-web.md`
**Iteration:** 1
**Scope:** Critical and Warning (no Critical findings; Info items IN-01..IN-07 left alone as requested)
**Where verification ran:** main checkout (no worktree; three concurrent fixers share the tree), Docker Desktop for the image checks.

## Fixed Issues

### WR-01: failed OIDC callback left `error`/`error_description` in the URL

**Status:** fixed (logic change, requires human verification)
**Commit:** `47668a3`
**Files:** `web/src/auth/stripAuthParams.ts`, `web/src/auth/stripAuthParams.test.ts`, `web/src/auth/AuthRoot.tsx`, `web/src/auth/AuthRoot.test.tsx` (new)
**Applied fix:**
- `CALLBACK_PARAMS` now also strips `error`, `error_description`, `error_uri`. `stripAuthParams` no longer touches history when nothing was removed.
- `react-oidc-context` calls `onSigninCallback` only on success, so a `FailedCallbackCleanup` child inside `AuthProvider` (in `AuthRoot.tsx`) calls `stripAuthParams()` when `useAuth().error` is set.
- Tests: three new cases in `stripAuthParams.test.ts` (`/?error=access_denied&state=x` becomes `/`, `error_description`/`error_uri` stripped with unrelated params and hash kept, no `replaceState` call when nothing to strip). New `AuthRoot.test.tsx` uses the real `AuthProvider` and real `userManager` with a failed-callback URL (unknown state, no network) and asserts the error state is set and the URL is cleaned; a second test checks a plain URL is untouched. I confirmed the failed-callback test fails when the cleanup component is removed and passes with it.

### WR-02: nginx template hardcoded Docker's resolver `127.0.0.11`

**Status:** fixed (deviation from the suggested default placement, see below)
**Commit:** `a493000`
**Files:** `web/nginx.conf.template`, `web/Dockerfile`, `web/docker-entrypoint.d/16-resolver.envsh` (new), `web/.gitattributes` (new, `*.envsh text eol=lf` so a Windows checkout cannot break the script)
**Applied fix:**
- Template: `resolver ${NGINX_RESOLVER} valid=10s ipv6=off;`. `NGINX_RESOLVER` added to `NGINX_ENVSUBST_FILTER`. CSP and all headers unchanged.
- New entrypoint script `16-resolver.envsh` (sourced by the nginx entrypoint before the envsubst step): uses `NGINX_RESOLVER` if set, otherwise the name servers from the container's own `/etc/resolv.conf` (IPv6 bracketed), and fails fast with a clear message if neither exists. Nothing in the image names a platform or hardcodes an address.
- Deviation: the request suggested a documented default "only in local compose". `deploy/docker-compose.yml` is outside `web/` (another fixer's path), and the CI web-image smoke check in `.github/workflows/images.yml` runs the image with no resolver variable, so a required variable would have broken both. Deriving the default from `/etc/resolv.conf` keeps compose and CI working unchanged without a Docker-specific literal in the image. Compose still resolves to `127.0.0.11` because that is what Docker puts in `resolv.conf` on a user-defined network.

### WR-03: dependency-review gate could exit 0 without running

**Status:** fixed
**Commit:** `c7b12a7`
**Files:** `web/scripts/dependency-review.mjs`, `web/scripts/dependency-review.test.mjs`
**Applied fix:** new exported `isMainModule(metaUrl, argv1)` compares `realpathSync.native` of both sides (symlinks resolved, Windows case normalized); the main guard uses it. Tests spawn the real CLI and assert the `Resolved packages in lockfile: N` line for the plain path, a symlinked (junction on Windows) directory path, and a differently-cased directory path (win32 only), plus unit tests for `isMainModule`. Reverting only the guard to the old comparison makes the symlink test fail, so that test is a real regression test. The case-only variant passed even with the old guard on this Windows/Node combination; it is kept as a guard against regression.

## Verification (run for real)

| Check | Result |
|-------|--------|
| `npm run lint` (`--max-warnings 0`) | pass |
| `npm run format:check` | pass |
| `npm run typecheck` | pass |
| `npm run test:coverage` | 9 files, 64 tests pass; coverage 99.18 statements / 95.83 branches / 100 functions / 99.16 lines (threshold 70 holds) |
| `npm run build` | pass |
| `node --test "web/scripts/**/*.test.mjs"` | 17 tests, 17 pass, 0 skipped |
| `npm run review:deps` | OK |
| Web image build from repo root (`docker build -f web/Dockerfile .`) | pass |
| Container check, default (CI smoke equivalent: `BACKEND_URL=http://127.0.0.1:9`, no resolver variable) | `/healthz` 200, SPA `<div id="root">` served, CSP/nosniff/referrer headers present, runs as uid 101, rendered `resolver 192.168.65.7` taken from `resolv.conf` |
| Container check, user-defined network (embedded DNS) | rendered `resolver 127.0.0.11`; `/api/x` reached the stand-in backend by name (backend access log shows the request), proving request-time resolution works |
| Container check, `NGINX_RESOLVER=203.0.113.1` override | rendered `resolver 203.0.113.1`; `/api/x` returned 502 with "could not be resolved (110: Operation timed out)", proving the variable drives resolution |
| Fail-fast with no variable and an empty `resolv.conf` | script exits 1 with a clear message |

Containers, the temporary network (`wr02net`) and the test image tag were removed afterwards; the default compose project and `deploy/.env` were not touched.

**NOT RUN:** Playwright e2e (`web/e2e/signin.spec.ts`). It needs the full local stack (Keycloak, backend, database) and `E2E_*` credentials, and it skips without them; I did not start that stack because the backend/deploy fixer is changing the realm file and scripts concurrently.

## Follow-ups outside `web/` (not done, other fixers' paths)

- `docs/LOCAL-RUN.md` env table (around line 128) should gain an `NGINX_RESOLVER` row (web image, run time, optional, default from the container's `resolv.conf`).
- Optionally pass `NGINX_RESOLVER` explicitly in `deploy/docker-compose.yml` if a fixed value is preferred locally; not required.

---

_Fixed: 2026-12-12_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
