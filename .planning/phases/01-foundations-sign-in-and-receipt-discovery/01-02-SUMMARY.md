---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 02
subsystem: identity
tags: [keycloak-26.8.2, realm-import, docker-compose, postgresql-18, oidc, node-test]

requires:
  - phase: 01-01
    provides: "backend resource server expecting audience myaward-api and realm roles admin, company, shopper, customer"
provides:
  - "Keycloak realm myaward: four roles, customer as only default role, clients myaward-ui, myaward-customer, myaward-shopper, myaward-backend, Google IdP placeholders"
  - "Local Compose stack (postgres:18, keycloak 26.8.2) from environment variables only"
  - "validateRealm static validator with 25 mutation tests, live smoke script with positive and negative checks, unresolved-secret drill"
  - "Filled project coordinates, two-app mobile layout and four role names in CLAUDE.md and the skills; docs/PILOT-READINESS.md"
affects: [01-05 identity admin, 01-07 web, 01-09 to 01-11 mobile, 01-12 ci, 01-13]

actuals:
  tokens: 16100
  tasks: 3
  commits: 3
plan_head_before: b1f0a96782e354ef1ca46d6366b4d8147caad961
plan_head_after: b6328ae53122e410ce7fd9b3c5e001e4f0c894ea

tech-stack:
  added:
    - "quay.io/keycloak/keycloak:26.8.2 and postgres:18 (Compose, exact tags)"
    - "Node 22 built-ins only (node:test, fetch) for validator and smoke scripts; no npm packages"
  patterns:
    - "Realm file holds no host, user credential or secret; the backend client secret is set after import through the admin API"
    - "Per-client role isolation: fullScopeAllowed false plus scopeMappings, audience mapper myaward-api on every public client"
    - "Keycloak traps from research encoded as mutation tests (one rule, one failing mutation)"

key-files:
  created:
    - deploy/keycloak/myaward-realm.json
    - deploy/docker-compose.yml
    - deploy/.env.example
    - deploy/scripts/validate-realm.mjs
    - deploy/scripts/validate-realm.test.mjs
    - deploy/scripts/smoke-stack.mjs
    - deploy/scripts/smoke-unset-secret.mjs
    - deploy/scripts/set-backend-secret.mjs
    - deploy/scripts/dev-backend.sh
    - docs/PILOT-READINESS.md
  modified:
    - CLAUDE.md
    - README.md
    - .gitignore
    - .gitattributes
    - .claude/skills/api-contract-sync/SKILL.md
    - .claude/skills/kmp-conventions/SKILL.md
    - .claude/skills/spring-boot/references/ui-contract.md

key-decisions:
  - "The realm file carries no secret for myaward-backend: with the placeholder and the variable unset, the literal text ${MYAWARD_BACKEND_CLIENT_SECRET} authenticated (HTTP 200); deploy/scripts/set-backend-secret.mjs applies the real secret through the admin API after import"
  - "Dir-only ignore patterns have no trailing slash so they also match paths that do not exist yet (git check-ignore on web/node_modules)"
  - "smoke check on roles compares the four application roles and ignores Keycloak built-ins (offline_access, uma_authorization, default-roles-myaward)"

patterns-established:
  - "Pattern: after every `compose up`, run set-backend-secret.mjs before any client uses myaward-backend (smoke-stack.mjs does it itself)"
  - "Pattern: run the realm tests with `node --test \"deploy/scripts/*.test.mjs\"` (Node 22 does not accept a directory argument)"

requirements-completed: [AUTH-01, FND-01]

coverage:
  - id: D1
    description: "The realm imports into a real Keycloak 26.8.2 from environment variables and the backend service account lists the four realm roles through the admin API (kc-admin-api scope and realm-management mappings together)"
    requirement: "AUTH-01"
    verification:
      - kind: other
        ref: "node --env-file=deploy/.env.example deploy/scripts/smoke-stack.mjs (PASS discovery issuer, admin roles 200, exactly admin,company,customer,shopper, customer default role)"
        status: pass
    human_judgment: false
  - id: D2
    description: "Static, mutation-tested realm definition: 25 rules, each with a failing mutation (wildcard redirects, broad scopes, direct grants, literal secrets, dropped default role, missing kc-admin-api, extra users, fifth role)"
    requirement: "AUTH-01"
    verification:
      - kind: unit
        ref: "deploy/scripts/validate-realm.test.mjs (26 tests, 0 failures: 1 positive, 25 negative)"
        status: pass
    human_judgment: false
  - id: D3
    description: "Live negative checks: wrong secret 401, unresolved placeholder text 401, password grant on myaward-ui refused with unauthorized_client, three unregistered redirect URIs rejected with 400, registered URI accepted"
    requirement: "AUTH-01"
    verification:
      - kind: other
        ref: "deploy/scripts/smoke-stack.mjs and deploy/scripts/smoke-unset-secret.mjs against Keycloak 26.8.2 in Docker 29.2.1"
        status: pass
    human_judgment: false
  - id: D4
    description: "Project coordinates, two-app layout and four role names recorded once in CLAUDE.md and the three skill files; deferrals written to docs/PILOT-READINESS.md; ignore rules protect secrets and receipt images"
    requirement: "FND-01"
    verification:
      - kind: other
        ref: "Task 3 automated verify chain (greps and git check-ignore) printed ALL_OK; grep -c -- '-viewer' api-contract-sync/SKILL.md is 0"
        status: pass
    human_judgment: false

duration: ~25min
completed: 2026-12-10
status: complete
---

# Phase 1 Plan 02: Realm and Local Identity Stack Summary

**Keycloak 26.8.2 realm `myaward` (four roles, three PKCE public clients scope-mapped to one role each, a service-account client) and a Compose stack with PostgreSQL 18, proven by 25 mutation tests and live positive and negative checks; the drill found that an unset secret placeholder authenticates as its own text, so the realm carries no backend secret and it is applied after import.**

## Performance

- **Duration:** about 25 min (the start time was not captured at spawn; approximate)
- **Completed:** 2026-12-10T21:41Z
- **Tasks:** 3 of 3
- **Files:** 17 paths in the three task commits (16 planned plus one named deviation)

## Accomplishments

- Tracer: realm import works on a real Keycloak 26.8.2 in about 40 s from `up`; the backend client-credentials token lists exactly `admin, company, customer, shopper` through the admin API, and `customer` is a composite member of the realm default role.
- Role isolation design from research is encoded as data: `myaward-customer` to `customer`, `myaward-shopper` to `shopper`, `myaward-ui` to `admin` and `company`; every public client has `fullScopeAllowed` false, PKCE S256, no direct grants, exact redirect URIs and the `myaward-api` audience mapper on the access token.
- `validate-realm.mjs` (`validateRealm`, CLI) with 26 `node:test` cases that each assert the specific error, not just any failure.
- `smoke-stack.mjs` prints 14 PASS lines against the live stack: discovery issuer, secret set, token, roles, default role, wrong secret 401, placeholder literal 401, direct grant refused (`unauthorized_client`), three unregistered redirects (`localhost:9999`, look-alike host `localhost:5173.evil.invalid`, `evil.invalid`) rejected with 400, and a registered redirect returns 200 as positive control.
- Repo documents filled once: coordinates, two-app layout (`composeApp-*`, `androidApp-*`, `iosApp-*`), role names in the skills, README 1.0.0 with the local stack commands, `docs/PILOT-READINESS.md` with seven items.

## Task Commits

1. **Task 1 (tracer): realm import to a backend service-account token that lists roles** - `535c669` (feat)
2. **Task 2: validator, mutation tests, smoke negatives, unresolved-secret drill, secret handling, dev-backend.sh** - `6266b72` (feat)
3. **Task 3: coordinates, two-app layout, role names, repository hygiene** - `b6328ae` (feat/docs, `docs(01-02)`)

Tracer gate: auto mode off, `human_verify_mode` end-of-phase and the tracer `<verify>` is automated only, so it was re-run end to end (Compose config, `up --wait`, smoke, `down -v`: all green) and expansion continued.

## Unresolved-secret drill (T-01-08): the placeholder AUTHENTICATED

`smoke-unset-secret.mjs` starts one Keycloak 26.8.2 container on port 18080 with the realm mounted and the secret variable absent. With `"secret": "${MYAWARD_BACKEND_CLIENT_SECRET}"` in the realm file, Keycloak left the text unresolved and used it as the secret: the literal placeholder returned **HTTP 200**, an empty secret 401. The plan's contingency applied: the `secret` field was removed from the realm file, the validator now rejects any `secret` field on `myaward-backend` (placeholder with or without a default, or a literal), and `deploy/scripts/set-backend-secret.mjs` sets the secret from `MYAWARD_BACKEND_CLIENT_SECRET` through the admin API after import (master admin login, `PUT` of the client representation; the value is never printed and an unresolved `${` value is refused). After the change the drill reports `literal placeholder status 401, empty secret status 401`, and `smoke-stack.mjs` calls the same function before the positive checks. Compose still requires `MYAWARD_BACKEND_CLIENT_SECRET` (`:?`) so `up` fails fast when it is unset.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 1 - Bug / plan contingency] Backend secret removed from the realm file (Task 2)**
- **Found during:** Task 2 (`smoke-unset-secret.mjs`)
- **Issue:** the unresolved `${MYAWARD_BACKEND_CLIENT_SECRET}` text authenticated the backend client when the variable was unset (T-01-08).
- **Fix:** as the plan prescribes for this outcome: removed `secret` from `myaward-backend`, added `deploy/scripts/set-backend-secret.mjs`, wired it into `smoke-stack.mjs`, changed the validator rule and its two mutation tests, added a Compose comment and an `.env.example` comment, README step and PILOT-READINESS item 7. This supersedes the plan truth "secret exactly `${MYAWARD_BACKEND_CLIENT_SECRET}` with no default" and the acceptance bullet that checks it; the intent (no usable default, wrong and placeholder secrets both fail) holds and is tested.
- **Files modified:** `deploy/keycloak/myaward-realm.json`, `deploy/docker-compose.yml`, `deploy/.env.example`, `deploy/scripts/validate-realm.mjs`, `validate-realm.test.mjs`, `smoke-stack.mjs`; new file `deploy/scripts/set-backend-secret.mjs` (outside the plan's file list)
- **Commit:** 6266b72

**2. [Rule 3 - Blocking] `node --test deploy/scripts/` does not work on Node 22**
- **Found during:** Task 2
- **Issue:** Node 22.23.2 treats the directory argument as a module path (`Cannot find module ...\deploy\scripts`) and reports one failed test.
- **Fix:** the glob form `node --test "deploy/scripts/*.test.mjs"` runs the 26 tests; used in the README and the key patterns above. The plan's literal command still fails.
- **Commit:** 6266b72 (scripts), b6328ae (README)

**3. [Rule 3 - Blocking] Ignore patterns without a trailing slash (Task 3)**
- **Found during:** Task 3
- **Issue:** the plan's `**/node_modules/` style patterns do not match a path that does not exist yet, so the plan's own `git check-ignore -q web/node_modules` failed.
- **Fix:** directory patterns written without the trailing slash (they still ignore the real directories).
- **Commit:** b6328ae

**4. [Rule 2 - follow the orchestrator note] ui-contract.md section 2 updated beyond "start of section 7 only" (Task 3)**
- **Issue:** plan 01-01 left five spike verdicts for the "Not verified by the spike" list; the orchestrator instructed that this plan's edit of the file includes them.
- **Fix:** the heading `### Not verified by the spike` is now `### Verified in the first backend phase (plan 01-01)` with the five verdicts (Problem Details, Spring Security, Modulith OPEN module, full-size spec and `sort`, `generateSupportingFiles`). The quick plan 261210-ss1 had a gate that greps for the old heading; if it is ever rerun it needs the new heading.
- **Commit:** b6328ae

**5. [Info] Roles check and redirect check shape**
- Keycloak always adds `offline_access`, `uma_authorization` and `default-roles-myaward`, so "exactly the four roles" is asserted over the application roles with those built-ins excluded. The redirect check also asserts the response body contains `Invalid parameter: redirect_uri`, and adds a registered-URI positive control and a look-alike-host case beyond the plan.

**Total deviations:** 3 auto-fixed (1 Rule 1 contingency, 2 Rule 3), 1 instruction-driven edit, 1 info; 0 architectural. **Impact:** one file beyond the plan list (`set-backend-secret.mjs`); the secret is set after import instead of by import substitution. Consumers (plan 01-05 backend bootstrap, 01-13 e2e) must run `set-backend-secret.mjs` once after every `compose up`, because Keycloak has no volume and re-imports each time.

## Acceptance criteria

- Realm parses and contains `myaward-ui`, `myaward-customer`, `myaward-shopper`, `myaward-backend`, `kc-admin-api`, `defaultRoles`: PASS. Backend secret exactly the placeholder: SUPERSEDED (deviation 1; the file has no secret).
- Compose has `postgres:18` and `quay.io/keycloak/keycloak:26.8.2`, no `latest`: PASS (`grep -c latest` is 0).
- `.env.example` only `local-dev-only-change-me` placeholders and empty `GOOGLE_*`; `git check-ignore -q deploy/.env` exit 0; `git ls-files` lists no `.env`: PASS.
- `node --test` runs 26 tests (1 positive, 25 negative), all pass: PASS (glob form).
- Smoke prints PASS for wrong secret 401, literal placeholder 401, direct grant refused, unregistered redirect rejected: PASS.
- Realm file has no `http(s)` host other than `localhost` (the validator checks this too): PASS.
- Task 3: `grep -c myaward-shopper CLAUDE.md` >= 1, `composeApp-customer` in kmp-conventions >= 1, `-viewer` in api-contract-sync is 0, PILOT-READINESS has MFA, Facebook and Apple, deployment hosts and iOS device entries, `.gitattributes` forces LF for `contract/openapi.json`, README states 1.0.0 and the Compose command: PASS.

## Not run / limits

- Google sign-in itself was not exercised: it needs a Google Cloud OAuth client that only the user can create; the realm holds placeholders only (`unset`).
- No human user signs in at this plan: the token matrix (customer or shopper token on the other app) is not re-run here because the realm file has no users; it is exercised once the backend bootstrap (plan 01-05) creates them. The mobile custom-scheme redirects were imported but the browser redirect itself was not exercised.
- iOS: not applicable to this plan; reported not run per project rule.

## Issues Encountered

None open. Follow-ups for others, not done here because they are outside the plan:
- `.claude/CLAUDE.md` "Technology Stack" still lists the four spec-first areas as unverified and names `<realm>-mobile`; align it with the verdicts and the two mobile clients (it is generated project context).
- `spring-boot` `references/ui-contract.md` sections 7 to 9 keep the template viewer/editor and demo-user text under the "Project override" note; trimming it is a later cleanup.

## Known Stubs

None.

## Threat Flags

None beyond the plan's register. New observation recorded under T-01-08: an unset Keycloak placeholder is used as a literal value (mitigated by removing the field).

## Next Phase Readiness

Ready for the plans that sign in against the realm. Contract for them: realm `myaward`, issuer `http://localhost:8080/realms/myaward`, audience `myaward-api`, client ids as above, Compose start `docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d --wait postgres keycloak`, then `node --env-file=deploy/.env deploy/scripts/set-backend-secret.mjs`, backend via `bash deploy/scripts/dev-backend.sh`. The web client redirect URIs are `http://localhost:5173/*` and `http://localhost:8082/*` (the Compose app profile of plan 01-13).

## Self-Check: PASSED

- Files: every path in key-files.created exists on disk (checked with `[ -f ]`), including `deploy/scripts/set-backend-secret.mjs` and `docs/PILOT-READINESS.md`.
- Commits `535c669`, `6266b72`, `b6328ae` are ancestors of HEAD; `git rev-list --count b1f0a96..HEAD` was 3 before this summary.
- `node deploy/scripts/validate-realm.mjs` PASS, `node --test "deploy/scripts/*.test.mjs"` 26 of 26 pass, `bash -n deploy/scripts/dev-backend.sh` OK, full live smoke (14 PASS lines) and `smoke-unset-secret.mjs` PASS against Keycloak 26.8.2, `down -v` leaves no containers.
