---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 13
subsystem: deploy
tags: [docker, compose, nginx, keycloak, temurin, secret-scan, node-test]
status: complete

requires:
  - phase: 01-01
    provides: "spec-first backend, actuator readiness, GET /api/me, contract/openapi.json"
  - phase: 01-02
    provides: "Compose base stack (PostgreSQL 18, Keycloak 26.8.2), realm file, .env.example, README 1.0.0 statement"
  - phase: 01-05
    provides: "BootstrapRunner and the MYAWARD_BOOTSTRAP_* variables"
  - phase: 01-07
    provides: "web app that builds with npm ci, generate and build"
provides:
  - "backend/Dockerfile: multi-stage, numeric non-root user, pinned Temurin 21 JDK/JRE, env-only configuration"
  - "web/Dockerfile and web/nginx.conf.template: unprivileged nginx, SPA fallback, /healthz, /api/ proxy, restrictive CSP and nosniff"
  - "Compose app profile (keycloak-init, backend on 8081, web on 8082) proven by deploy/scripts/smoke-app.mjs (29 PASS)"
  - "deploy/scripts/check-no-secrets.mjs with 21 mutation tests: private keys, cloud/Google credentials, literal secret assignments, forbidden tracked files"
  - "docs/LOCAL-RUN.md and README links"
affects: [01-12 ci (docker build forms), 01-14, 01-15, 01-16, pilot deployment]

actuals:
  tokens: 13500
  tasks: 3
  commits: 6
plan_head_before: fd4a8c05b52ba0c7cd2d0cf5d3d90f33311d2cc3
plan_head_after: 92b4f1ce58d5ab7d91129187c050539eb0349474

tech-stack:
  added: []
  patterns:
    - "Images built from the repository root with a per-Dockerfile allow-list ignore file (backend/Dockerfile.dockerignore, web/Dockerfile.dockerignore)"
    - "Base images pinned as tag@digest (Dependabot docker can update both)"
    - "One-shot Compose service applies the Keycloak backend client secret before the backend starts"

key-files:
  created:
    - backend/Dockerfile
    - backend/Dockerfile.dockerignore
    - web/Dockerfile
    - web/Dockerfile.dockerignore
    - web/nginx.conf.template
    - deploy/scripts/smoke-app.mjs
    - deploy/scripts/check-no-secrets.mjs
    - deploy/scripts/check-no-secrets.test.mjs
    - docs/LOCAL-RUN.md
  modified:
    - deploy/docker-compose.yml
    - deploy/.env.example
    - README.md

key-decisions:
  - "A keycloak-init one-shot service (node:22 image running the existing set-backend-secret.mjs) makes `up --build --wait` work in one command: the realm file has no backend secret, and without it the backend bootstrap cannot obtain a service-account token and the backend would exit"
  - "Web CSP uses style-src 'self' with no unsafe-inline and no unsafe-eval; connect-src names the public Keycloak origin from a third substituted variable KEYCLOAK_PUBLIC_URL, because KEYCLOAK_URL is the container-internal address the browser cannot reach"
  - "Security headers are declared once at server level and locations use `expires` for caching, since an add_header in a location silently drops the inherited set"
  - "Proxy targets are variables in proxy_pass with Docker's resolver, so nginx starts before the backend is up"
  - "Secret scan: a literal assignment in source code must be a single token (no whitespace, + or parentheses) so `\"&password=\" + enc(password)` and prose strings are not findings; two exact fake fixtures in two web tests are allowlisted by path and value, each with a reason"

patterns-established:
  - "Verification stacks run under a dedicated Compose project name (-p myaward-it) so down -v never touches a developer's own `deploy` project volumes"

requirements-completed: [FND-01]

duration: "about 1.5 h"
completed: 2026-12-12

coverage:
  - id: D1
    description: "Backend image builds from the repository root, runs non-root, starts from environment variables only, reaches readiness (db UP) and creates the Admin, Company and Shopper users with exactly their roles"
    requirement: FND-01
    verification:
      - kind: other
        ref: "docker compose -p myaward-it --env-file deploy/.env.example -f deploy/docker-compose.yml --profile app up -d --build --wait && node --env-file=deploy/.env.example deploy/scripts/smoke-app.mjs (15 backend and bootstrap checks PASS)"
        status: pass
    human_judgment: false
  - id: D2
    description: "Web image serves the SPA with fallback, /healthz, same-origin /api proxy, CSP without unsafe-eval, nosniff, no version banner, 401 for missing and malformed tokens, and no internal address in the bundle"
    requirement: FND-01
    verification:
      - kind: other
        ref: "same command; 14 web checks PASS"
        status: pass
    human_judgment: false
  - id: D3
    description: "Secret scan passes on the repository and is mutation-tested; no secret or forbidden file is tracked"
    requirement: FND-01
    verification:
      - kind: other
        ref: "node --test \"deploy/scripts/*.test.mjs\" (47 pass, 21 of them check-no-secrets) and node deploy/scripts/check-no-secrets.mjs (PASS, 247 tracked files)"
        status: pass
    human_judgment: false
  - id: D4
    description: "A browser actually renders the packaged web app under the Content-Security-Policy and completes a sign-in through the 8082 origin"
    requirement: FND-01
    verification:
      - kind: other
        ref: "not run: no browser available to this executor (Playwright MCP failed to connect); CSP checked by header assertions only"
        status: not_run
    human_judgment: true
---

# Phase 1 Plan 13: Packaged images, Compose app profile and secret scan Summary

**Non-root backend and web images configured only by environment variables, a Compose `app` profile proven by a 29-check smoke script (bootstrap users with exact roles included), a mutation-tested repository secret scan, and a local run guide.**

## Performance

- **Duration:** about 1.5 h
- **Completed:** 2026-12-12
- **Tasks:** 3 (tracer, auto, tdd) in 6 commits
- **Files:** 9 created, 3 modified (plus this summary)

## Accomplishments

- Tracer: `docker build -f backend/Dockerfile .` (repository root context, because the spec-first Maven build reads `../contract/openapi.json`) produces a 176 MB image. In Compose the backend reaches readiness with `db` UP, refuses `/api/me` without and with a malformed token (401), does not expose `/actuator/env` (401), and the three bootstrap users exist exactly once with exactly `admin`, `company`, `shopper` and no `customer`.
- Web image (25 MB): SPA fallback, `/healthz`, `/api/` proxied from `BACKEND_URL`, `/realms/` and `/resources/` from `KEYCLOAK_URL`, CSP (`default-src 'self'`, `frame-ancestors 'none'`, `object-src 'none'`, no `unsafe-eval`, no `unsafe-inline`), `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Server: nginx` with no version, 401 through the web origin, and a bundle that contains no `8081`, `http://backend`, or variable name.
- Secret scan: `scanText`, `checkPaths`, `scanFiles` plus a CLI over `git ls-files`; prints masked excerpts only. Three mutations (private key header appended to the real `docker-compose.yml`, literal password swapped into the real `application.yml`, `deploy/.env` added to a path list) are detected.
- `docs/LOCAL-RUN.md` (prerequisites, setup, stack, backend, web, Android with `adb reverse`, packaged images, tests and thresholds, every environment variable with owner and secret flag, troubleshooting, iOS "not run" note) and README links to it, `docs/CI.md` and `docs/PILOT-READINESS.md`.

## Base image digests (D-14, T-01-54)

| Image | Tag | Digest (index) |
|-------|-----|----------------|
| backend build stage | `eclipse-temurin:21.0.13_9-jdk-noble` | `sha256:bc12ebd88ffa6dda0092940e179365b05aef8d813b867f9df5a1f168c9a44feb` |
| backend runtime | `eclipse-temurin:21.0.13_9-jre-noble` | `sha256:b4f9d2a0bc273417cf5219b7b832bbf0493ed500b7b57d5001d9f83374659060` |
| web build stage and `keycloak-init` | `node:22.24.0-alpine3.24` | `sha256:c61d3350ca158f233d0089b94230c2225bbad04cf25d7c7b9f7dd1a113ff8a75` |
| web runtime | `nginxinc/nginx-unprivileged:1.30.6-alpine` | `sha256:f5116ed4606f3eb015dd4a8e28cb9b351476dc0ad4bc6e9f93b19cec130cdf03` |

Digests were read from Docker Hub tag metadata and pinned in the Dockerfiles as `tag@digest`; Docker verified them on pull. The base services keep the existing `postgres:18` and `keycloak:26.8.2` tags (unchanged by this plan; the local `postgres:18` digest is `sha256:64c8b0d31e4ab6ea665e8426ea406a94bf52de3c05b3a4a8bf713704eefa9328`).

## Image checks (T-01-51, T-01-52)

- Backend: `docker run --rm --entrypoint id myaward-backend:local` prints `uid=10001(app)`; `ls -a /app` shows only `app.jar`; `env` shows only the JDK variables (no secret, no host, no `.env`).
- Web: `id` prints `uid=101(nginx)`; the html directory holds `50x.html`, `assets`, `index.html`; no `.env*` file anywhere in the image; no secret-like variable in `env`.

## Task Commits

1. **Task 1 (tracer): packaged backend and Compose app profile** - `e2abe05`
2. **Task 2: web image, nginx template, proxy and headers** - `58fcfb7`
3. **Task 3 (tdd): secret scan** - RED `3454613`, GREEN `558335d`, extra cases `a159613`
4. **Task 3: local run guide and README** - `92b4f1c`

Acceptance path check: Task 1 commit changes only `backend/Dockerfile`, `backend/Dockerfile.dockerignore` and files under `deploy/`; Task 2 only `web/Dockerfile`, `web/Dockerfile.dockerignore`, `web/nginx.conf.template` and files under `deploy/`.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking] Backend would exit at start: the realm file has no backend secret**
- **Found during:** Task 1 design
- **Issue:** the bootstrap runner authenticates as `myaward-backend`; with no secret applied the first start fails and `up --wait` cannot succeed. The plan's single compose command has no step between Keycloak and backend.
- **Fix:** added a one-shot `keycloak-init` service under the `app` profile that runs the existing `deploy/scripts/set-backend-secret.mjs` (mounted read-only) and a `service_completed_successfully` dependency from `backend`. No Keycloak or backend file changed.
- **Files:** `deploy/docker-compose.yml`
- **Commit:** e2abe05

**2. [Rule 1 - Bug] Backend healthcheck failed: image `/bin/sh` is dash and has no `/dev/tcp`**
- **Found during:** Task 1 first run (`cannot create /dev/tcp/...`)
- **Fix:** healthcheck uses `CMD`, `bash`, `-c` (bash is present in the Temurin noble image). Verified healthy.
- **Commit:** e2abe05

**3. [Rule 3 - Blocking] CSP needs a browser-reachable Keycloak origin, which `KEYCLOAK_URL` is not**
- **Issue:** the plan substitutes only `BACKEND_URL` and `KEYCLOAK_URL`, but `KEYCLOAK_URL` is `http://keycloak:8080` inside Docker.
- **Fix:** third substituted variable `KEYCLOAK_PUBLIC_URL` (default `http://localhost:8080`), added to the Dockerfile filter, Compose and `.env.example`. Added `VITE_OIDC_AUTHORITY`, `VITE_OIDC_CLIENT_ID`, `KEYCLOAK_PUBLIC_URL` to `deploy/.env.example` (public values).
- **Commit:** 58fcfb7

**4. [Rule 1 - Bug] Verification commands as written would harm or fail**
- `down -v` under the default project name `deploy` would delete the volumes of the developer's own stack (containers `deploy-postgres-1` and `deploy-keycloak-1` exist). All verification used `-p myaward-it`; those containers and volumes were left untouched.
- `node --test deploy/scripts/` (directory form, the plan's Task 3 verify command) fails on Node 22.23 (`not ok 1 - deploy\scripts`: the directory is loaded as a module). The glob form `node --test "deploy/scripts/*.test.mjs"` (already used by the README) is what runs: 47 pass. Plan 01-12 should use the glob form.

**5. [Scope note] Smoke bundle check does not grep the bare word `backend`**
- i18next ships a `backend` plug-in field, so the bundle legitimately contains the word. The check looks for `8081`, `http://backend`, `backend:8` and the variable names instead.

**6. [Scope note] Secret-scan allowlist and rule shape**
- Two fake fixtures in tests of other plans trip the assignment rule (`web/src/auth/RoleGuard.test.tsx` `not-a-jwt`, `web/src/pages/ProfilePage.test.tsx` `token-123`). Editing those files is out of scope, so they are allowlisted by exact path and value with a reason each. A smoke constant in this plan was renamed (`MALFORMED_TOKEN` to `BAD_BEARER_VALUE`) instead of allowlisted.

**Footprint:** the Dockerfiles, nginx template, scripts, docs and `deploy/` files are all in the plan's list. No file outside the plan's `files_modified` was touched by a commit.

## Known Stubs

None.

## Verification not run or limited

- **Browser rendering under the CSP is not verified.** No browser was available (Playwright MCP failed to connect). Only header values and HTML were asserted. `style-src 'self'` has no `unsafe-inline`; the web source has no inline `style=` attributes (grep), but a real browser check of the packaged app on http://localhost:8082 (sign-in redirect and return) remains to do. The realm already registers `http://localhost:8082/*`.
- **Sign-in through the packaged web origin was not exercised** (no browser).
- **Backend and web tests are not run inside the image build** (`-DskipTests`, by design: Testcontainers needs a daemon the build lacks); they run in CI (plan 01-12).
- **No Google credentials** were used: `GOOGLE_CLIENT_ID` and `_SECRET` stay `unset`/empty; the Google flow is untested here.
- **iOS** is not buildable on this Windows machine; nothing in this plan touches it.
- **`.gitattributes`** does not pin Dockerfiles or the nginx template to LF; git warned that the Windows working copy converts to CRLF on checkout. Docker accepted LF working copies; if CRLF checkouts cause trouble, add `Dockerfile* text eol=lf` and `*.template text eol=lf` (not done: outside this plan's files).
- `deploy/.env` (the developer's real file) was never read, printed, copied or touched; all runs used `deploy/.env.example`.

## Issues Encountered

- The first Compose run ran with the old healthcheck and waited several minutes before the cause was visible in the container health log (`docker inspect ... State.Health.Log`); fixed as deviation 2.

## Self-Check: PASSED

- Files exist: backend/Dockerfile, backend/Dockerfile.dockerignore, web/Dockerfile, web/Dockerfile.dockerignore, web/nginx.conf.template, deploy/scripts/smoke-app.mjs, deploy/scripts/check-no-secrets.mjs, deploy/scripts/check-no-secrets.test.mjs, docs/LOCAL-RUN.md.
- Commits e2abe05, 58fcfb7, 3454613, 558335d, a159613, 92b4f1c are ancestors of HEAD; `git rev-list --count plan_head_before..HEAD` is 6.
- `git diff --exit-code -- contract/` clean after both image builds; `git ls-files deploy/.env` empty.
