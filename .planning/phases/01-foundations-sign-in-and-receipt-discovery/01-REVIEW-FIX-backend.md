---
phase: 01-foundations-sign-in-and-receipt-discovery
fixed_at: 2026-12-12T18:45:00+01:00
review_path: .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-REVIEW-backend.md
iteration: 1
findings_in_scope: 10
fixed: 9
partial: 1
skipped: 0
status: partial
---

# Phase 01 (backend, deploy, CI): Code Review Fix Report

**Fixed at:** 2026-12-12
**Source review:** 01-REVIEW-backend.md
**Scope:** CR-01, CR-02, WR-01 to WR-08. Info items left alone.

Work ran in the main checkout on `gsd/phase-01-foundations-sign-in-and-receipt-discovery` (no worktree: the request said to commit on the branch with `git commit --only` while two other fixers commit concurrently). Only my own paths were staged and committed. `.planning/state.json`, `docs/PILOT-READINESS.md` and `deploy/.env` were not touched; `deploy/.env` was never read.

## Summary per finding

| Finding | Status | Commit |
|---------|--------|--------|
| CR-01 | fixed | 640461b |
| CR-02 | fixed (requires human verification: security logic) | f7a4e7d |
| WR-01 | fixed | 8b37e95 |
| WR-02 | fixed | 8b37e95 |
| WR-03 | partial: mitigation and documentation, `verifyEmail` NOT flipped | d468007 |
| WR-04 | fixed | 561d127 |
| WR-05 | fixed | 33ef29d |
| WR-06 | fixed | 4b6708a |
| WR-07 | fixed | 868b14c |
| WR-08 | fixed | 53a748a |

WR-01 and WR-02 share one commit because both are edits of the same realm file and the same validator and test files.

## Fixed issues

### CR-01: receipt image reachable by git, secret scan and .gitignore blind to it

**Commit:** 640461b
**Files:** `deploy/scripts/check-no-secrets.mjs`, `deploy/scripts/check-no-secrets.test.mjs`, `.gitignore`

- The `forbidden-file` rule is now path-independent (`isReceiptImage`): any raster image or PDF (png, jpg, jpeg, heic, heif, webp, gif, bmp, tif, tiff, pdf) is forbidden anywhere under `docs/`, or anywhere in a path whose name contains receipt, recepit (the typo), reciept, racun, brojac, fiscal or fiskal. The repository tracks no other images, so nothing legitimate is hit.
- New tests: the exact staged path, other folder names, Windows separators, ordinary assets that must still pass (`favicon.png`, launcher icons, text files in the same folders), a mutation test, and a `git check-ignore` test of the new `.gitignore` rules.
- `.gitignore` now ignores `docs/recepit-samples/`, `docs/receipt-samples/`, `**/recepit-samples/`, `**/receipt-samples/` and `docs/**/*.{png,jpg,jpeg,heic,webp,gif,pdf}`.
- The user's file was not moved or deleted. It was **unstaged** with `git restore --staged` (index only; the file is still on disk at `docs/recepit-samples/RS/brojac-racuna-1.jpeg`, now ignored). Reason: it was staged (`A`), the new rule would otherwise fail the repository-wide scan test, and a plain `git commit` by anyone would have committed it. To undo: `git add -f docs/recepit-samples/RS/brojac-racuna-1.jpeg`. It was never staged by me nor committed.

### CR-02: bootstrap elevated any pre-existing account with a bootstrap email

**Commit:** f7a4e7d (requires human verification: security logic)
**Files:** `KeycloakIdentityAdmin.java`, `UnmanagedAccountException.java` (new), `IdentityAdmin.java`, `BootstrapProperties.java`, `BootstrapRunner.java`, `deploy/keycloak/myaward-realm.json`, `deploy/scripts/validate-realm.mjs` and test, `deploy/docker-compose.yml`, `deploy/.env.example`, `deploy/scripts/dev-backend.sh`, `docs/LOCAL-RUN.md`, tests `BootstrapRunnerTest`, `BootstrapStartupIT`, `IdentityAdminIT`.

- Ownership marker: every account `ensureUser` creates is added to the realm group `backend-provisioned` (declared in the realm file, created at run time if absent; if the join fails the new user is deleted again). An existing account that is not a member makes `ensureUser` throw `UnmanagedAccountException` before any change: no role granted or removed, no password change, no group change. A user attribute was not used because Keycloak 26 drops attributes that are not in the user profile.
- The bootstrap needs `myaward.bootstrap.enabled=true` (env `MYAWARD_BOOTSTRAP_ENABLED`, default false). With accounts configured but the flag off it logs a warning and creates nothing. The compose file, `.env.example` (value `true`, local) and `dev-backend.sh` pass it through.
- `BootstrapRunner` turns the refusal into a startup failure that names only the role, never the email or a password.
- Realm validator: the realm must declare exactly the group, with no role mapping and no subgroup (mutation tests).
- New tests, real Keycloak 26.8.2: the pre-registration attack (account registered first with its own password: refused, password unchanged, customer role kept, bootstrap password does not work), the customer-role-strip case for admin, company and shopper, the `BootstrapRunner` failing startup with nothing granted, an owned account being reconciled on re-run while the same account without the mark is refused. Unit tests: flag default off, explicit true, disabled with accounts makes no call, refusal message has no email or password.
- Existing real-Keycloak ITs (`IdentityAdminIT`, `BootstrapStartupIT`, `RealKeycloakTokenIT`, `MeEndToEndIT`) stay green.
- User action needed: your local `deploy/.env` predates the flag, so add `MYAWARD_BOOTSTRAP_ENABLED=true` to it or the bootstrap will skip (documented in `docs/LOCAL-RUN.md`). The local Keycloak has no volume, so a fresh `up` has no pre-existing users.

### WR-01 and WR-02: refresh token rotation and password policy

**Commit:** 8b37e95
**Files:** `deploy/keycloak/myaward-realm.json`, `deploy/scripts/validate-realm.mjs`, `deploy/scripts/validate-realm.test.mjs`, `IdentityAdminIT.java`, `KeycloakTokenClient.java`

- Realm: `revokeRefreshToken: true`, `refreshTokenMaxReuse: 0`, `ssoSessionIdleTimeout` 7 days, `ssoSessionMaxLifespan` 30 days, `passwordPolicy: "length(12) and notUsername and notEmail"` (12 equals `BootstrapRunner.MIN_PASSWORD_LENGTH`).
- Validator rules and 11 mutation tests (rotation off or absent, reuse allowed, unbounded or missing session times, policy absent, shorter than 12, no length clause, no `notUsername`, no `notEmail`).
- Real-Keycloak ITs: a refresh token works once and its replay returns 400; passwords of 8 and 11 characters and the email itself are refused with 400, a 16 character password is accepted. The token client gained `signInForTokens` and `refresh` for this.

### WR-04: Compose ports on all interfaces

**Commit:** 561d127. Files: `deploy/docker-compose.yml`, `deploy/scripts/compose-policy.test.mjs` (new).
All five published ports (5432, 8080, 9000, 8081, 8082) are bound to `127.0.0.1`. The new node test fails on any port without `127.0.0.1:` (mutation cases included). Confirmed on a real stack: `docker ps` shows `127.0.0.1:...` for all four containers.

### WR-05: no timeouts on the Keycloak admin client

**Commit:** 33ef29d. Files: `KeycloakIdentityAdmin.java`, `KeycloakIdentityAdminTimeoutTest.java` (new).
The client is built with `ClientBuilderWrapper.create(null, false)` with a 5 s connect and 15 s read timeout (package-private constructor lets a test shorten them). The new test (no Docker) uses a local socket that accepts and never answers: the call fails with `IdentityAdminException`, no cause, no secret, in about 1 s. Not covered: a connect-timeout test against a blackholed address (it needs an unroutable address and would be environment dependent); the connect timeout uses the same builder call.

### WR-06: JaCoCo report never generated

**Commit:** 4b6708a. Files: `backend/pom.xml`, `.github/workflows/backend.yml`, `docs/CI.md`, `deploy/scripts/ci-jacoco.test.mjs` (new).
A `report` execution (same excludes as the gate) is declared before `check-coverage`, so the report exists when the 80 percent gate fails. The upload step now uses `if-no-files-found: error`, runs on success, and on failure only when a report exists (`hashFiles`), so a failing test run does not add a second misleading error. `docs/CI.md` states exactly that. Confirmed: `clean verify` produced `backend/target/site/jacoco/index.html`. Policy checks still pass (`workflow-policy.mjs`: 7 workflow files comply).

### WR-07: Maven wrapper without checksum

**Commit:** 868b14c. Files: `backend/.mvn/wrapper/maven-wrapper.properties`, `deploy/scripts/maven-wrapper-checksum.test.mjs` (new), `docs/CI.md`.
`distributionSha256Sum=b917e5e8c9f86a063e621241392f43619f414e68de93c1a6753cd56594cdac40` for `apache-maven-3.9.10-bin.zip`. Maven Central publishes only a `.sha512` for this file; I downloaded the zip, confirmed its SHA-512 equals the published one, then computed the SHA-256. Proven in scratch copies: the right value lets `./mvnw -v` download and run Maven 3.9.10; a wrong value stops with "Failed to validate Maven distribution SHA-256". The Docker image build, which runs `./mvnw`, also succeeded with the pin.

### WR-08: long name claim gives a 500

**Commit:** 53a748a. Files: `AppUserService.java`, `AppUserServiceTest.java` (new), `AppUserIT.java`, `MeControllerTest.java`.
The stored display name is cut at 255 characters (by code point, never inside a surrogate pair); an email longer than 320 is stored as null (a cut address would be a different, wrong one). `/api/me` still returns the full name. Tests: 400 character name, exact limit, emoji boundary, overlong email against real PostgreSQL 18; unit tests of the bounds; a controller test with a 601 character name answering 200 with the full value.

## Partial

### WR-03: `verifyEmail: false` enables pre-claiming an email

**Commit:** d468007. **Status: partial. `verifyEmail` was NOT changed in the realm file.**
**Files:** `deploy/scripts/validate-realm.mjs`, `deploy/scripts/validate-realm.test.mjs`, `docs/KEYCLOAK-HARDENING.md` (new), `docs/CI.md`.

What changed:
- The validator has a `--production` profile (`validateRealm(realm, { production: true })`) that requires `verifyEmail: true`, a configured `smtpServer` and `sslRequired` of `external` or `all`. Run on the committed local realm file it fails on purpose (tested, including the CLI exit code); a realm with `verifyEmail` and an SMTP host passes; each rule has a mutation test. The default profile is unchanged.
- `docs/KEYCLOAK-HARDENING.md` records the residual risk (pre-claim plus Google email linking), why it is not switched on locally (no SMTP, so no self-registered customer could finish signing in), and the steps before any non-local environment. `docs/CI.md` links it. `docs/PILOT-READINESS.md` was not touched.

What did not change: the local realm file still has `verifyEmail: false`, so the pre-hijack path via open registration and Google linking still exists locally. No second realm file or CI step applies the production profile because the hosting target is undecided (D-14); someone must wire it in when hosts are chosen. The staff-email variant of the attack is closed by CR-02.

## Verification run (all in the main checkout on this Windows machine)

| Check | Result |
|-------|--------|
| `cd backend && ./mvnw -B clean verify` | BUILD SUCCESS. Unit tests 134 run, 0 failures, 2 skipped (skips are in existing tests, not caused by these changes). Integration tests 114 run, 0 failures. JaCoCo report generated, "All coverage checks have been met". |
| `node deploy/scripts/validate-realm.mjs` | PASS |
| `node --test "deploy/scripts/*.test.mjs"` | 77 pass, 0 fail (includes the repository scan CLI test, which passes with the receipt image unstaged) |
| `node --test ".github/scripts/*.test.mjs"` | 27 pass, 0 fail; `node .github/scripts/workflow-policy.mjs` passes |
| Compose smoke, project `myaward-fix`, scratch env copied from `deploy/.env.example`, `--profile app up -d --build --wait` | All containers healthy; ports on 127.0.0.1; `smoke-stack.mjs` and `smoke-app.mjs` all PASS (14 + 25 checks); bootstrap created admin, company and shopper; after `restart backend` the log shows UNCHANGED for all three (idempotent re-run through the group marker). Torn down with `down -v` for my own project only; no containers of it remain. The default project and `deploy/.env` were not used. |

The intermittent `Not a managed type ... AppUser` failure did not appear in the full verify or in the targeted IT runs.

Not run: iOS (not applicable to this scope), the Playwright specs, the CI workflows themselves on GitHub (only their policy checks and local equivalents), and a Google sign-in linking test (no Google credentials).

## Notes for the reviewer

- `git status` still shows `.gitignore`, `check-no-secrets.mjs` and `check-no-secrets.test.mjs` as modified; `git diff` for them is empty (line-ending stat noise from `core.autocrlf=true`, nothing to commit).
- Info items IN-01 to IN-05 were not touched.

---

_Fixed: 2026-12-12_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
