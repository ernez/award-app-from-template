---
phase: quick-261215-w6d-apply-pr-3-code-review-fixes
plan: 01
subsystem: ci, shared-kmp, backend, deploy
tags: [ci, kmp, keychain, spring, docker, keycloak, review-fixes]
status: complete
requirements: [PR3-F1, PR3-F2, PR3-F3, PR3-F4, PR3-F5, PR3-F6, PR3-F7]
key-files:
  created:
    - .github/workflows/tooling.yml
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionEndSignal.kt
    - deploy/scripts/web-image-args.test.mjs
  modified:
    - .github/workflows/backend.yml
    - .github/workflows/mobile.yml
    - .github/workflows/ios.yml
    - .github/workflows/images.yml
    - docs/CI.md
    - docs/LOCAL-RUN.md
    - docs/KEYCLOAK-HARDENING.md
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModel.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/di/SharedModule.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModelTest.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/di/SharedModuleTest.kt
    - shared/src/iosMain/kotlin/pl/piomin/services/myaward/shared/auth/IosKeychainTokenStore.kt
    - backend/src/main/java/pl/piomin/services/myaward/identity/AppUserRepository.java
    - backend/src/main/java/pl/piomin/services/myaward/identity/AppUserService.java
    - backend/src/test/java/pl/piomin/services/myaward/identity/AppUserServiceTest.java
    - backend/src/test/java/pl/piomin/services/myaward/identity/AppUserIT.java
    - backend/src/test/java/pl/piomin/services/myaward/identity/MeEndToEndIT.java
    - web/Dockerfile
    - deploy/docker-compose.yml
    - deploy/.env.example
    - deploy/scripts/validate-realm.mjs
    - deploy/scripts/validate-realm.test.mjs
    - .gitignore
commits: 7
plan_head_before: fb2c8c8b30f14b8c399d586667b2a117ee95a28c
plan_head_after: 9312c252bda5d197e29434e9fc66591e160dad35
actuals:
  tokens: 60000
  tasks: 7
  commits: 7
---

# Quick 261215-w6d: Apply the PR 3 code-review fixes Summary

Seven review findings fixed in seven atomic commits split by stack: CI path filters plus a Node tooling workflow, a session view model that follows the bearer client's sign-out, an update-or-add iOS Keychain write, an email-preserving upsert with a 401 for oversized subjects, a web image that requires its OIDC build arguments, a production realm rule against placeholder Google credentials, and a cleaned `.gitignore`.

## Per-finding report

| # | Finding | Decision | Commit | What ran | What did NOT run |
|---|---------|----------|--------|----------|------------------|
| 1 | CI path filters, Node tooling job | Accepted as planned | 2b49c6f | `workflow-policy.mjs` (8 files comply); all Node suites (165 tests pass after the later tasks); actionlint 1.7.12 via Docker, exit 0 | First GitHub run of `tooling.yml` and of the widened path filters: NOT RUN, unchecked |
| 2 | Session stays SignedIn after the tokens were cleared | Accepted, wired ONCE in `sharedModule` through an internal `SessionEndSignal` (the view model does not exist when `customerModule` and `shopperModule` are built); both app modules unchanged | 7143d9e | RED seen as a compile failure; `SessionViewModelTest` (31 tests), `SharedModuleTest` (4), `SessionRefreshIntegrationTest`, full `:shared:jvmTest`, `:shared:koverVerify`, both Android `assembleDebug` | iOS compilation of the common code: NOT RUN (`ios.yml` on macOS is the only check); Android `lintDebug` not run (not requested in this task's verify) |
| 3 | Non-atomic Keychain write, read errors read as no tokens | Accepted | 8a6b86c | grep acceptance criteria (no `deleteItem()` in `save`, no `else -> null`, `errSecDuplicateItem` present); `:shared:jvmTest` | **NOT compiled and NOT run**: the iOS file is built only on macOS and there is no iosTest source set. `ios.yml` is the only compile check; on-device behaviour (locked-device read, update path) stays in `docs/PILOT-READINESS.md` item 6 |
| 4 | Email erased by a token without email, 500 on a long subject | Accepted | 1090e39 | RED seen (3 IT failures, 1 end-to-end `500` instead of `401`, 2 unit failures); then `AppUserServiceTest`, `MeControllerTest`, `AppUserIT`, `MeEndToEndIT`, `ConcurrentFirstLoginIT` pass; full `./mvnw -B -ntp verify` BUILD SUCCESS including the JaCoCo 80 percent gate | nothing skipped |
| 5 | Web image bakes defaulted OIDC values | Accepted | d68c75b | `web-image-args.test.mjs` and `compose-policy.test.mjs`; `docker compose config` checks (below); `docker build` without arguments fails naming `VITE_OIDC_AUTHORITY`; with an empty client id fails naming it; with both arguments succeeds; test image removed | Compose `up` of the app profile not run (not requested) |
| 6 | Google provider with the unset marker can reach a non-local realm | Deviated from nothing, took the finding's second alternative: the production profile rejects the marker; realm file untouched | f74f6fc | RED seen against the pre-change validator (4 of the new tests fail there); 49 realm tests pass; default profile PASS; `--production` exits 1 and prints both Google errors; `AppIdentityRealmTest`; backend `RealKeycloakTokenIT`, `IdentityAdminIT`, `BootstrapStartupIT` (32 tests) | Implementation was written before the tests for this task; RED was demonstrated afterwards by running the new tests against the old validator |
| 7 | `.gitignore` ignores itself and lists stale IDE files | Accepted | 9312c25 | `git check-ignore` negative, `git ls-files` positive, secret scan PASS, grep criteria (0 stale lines, `/.idea/` kept) | nothing skipped |

## Checks recorded for task 5 (Docker, `deploy/.env.example` only, `deploy/.env` never read)

| Command | Result |
|---------|--------|
| `docker compose --profile app --env-file deploy/.env.example -f deploy/docker-compose.yml config -q` | exit 0 |
| same with `VITE_OIDC_AUTHORITY=` set empty | exit 1, error names `VITE_OIDC_AUTHORITY` |
| same two commands WITHOUT `--profile app` | exit 0 and exit 1: **Compose evaluates required variables of inactive-profile services**, so the base stack also refuses to start when the VITE values are missing |
| env file without the two VITE lines, no profile | exit 1, error names `VITE_OIDC_CLIENT_ID` |
| `docker build -f web/Dockerfile` with no arguments | fails at the guard, message names `VITE_OIDC_AUTHORITY` |
| build with an empty `VITE_OIDC_CLIENT_ID` | fails at the guard, message names it |
| build with both arguments | succeeds |

`docs/LOCAL-RUN.md` now says that the base stack needs the two values too and that they come from `deploy/.env.example`.

## Web sign-in check (task 6, read only)

`web/src/pages/SignInPage.tsx` renders the Google button unconditionally. It only calls `signinRedirect` with `kc_idp_hint: google`; nothing at startup depends on the provider being configured. `web/src/App.test.tsx` and `web/e2e/auth-states.spec.ts` assert the button and the hint only. So locally without credentials the button is shown and Keycloak, holding the client id `unset`, sends the browser to Google, which is expected to refuse the placeholder client; email and password sign-in is unaffected. The Google error page itself was not observed, only inferred from the code and configuration. No web code was changed.

## Open option (not implemented)

Importing the Google provider disabled whenever no credentials are set would remove the dead button locally. The `enabled` flag is a boolean and an import placeholder was not verified to drive it, so the reliable route is an extra admin-API step after import (next to `deploy/scripts/set-backend-secret.mjs`). Not done here; the production-profile rule covers the non-local risk.

## Deviations from Plan

- Task 2 wires the signal once in `sharedModule` instead of per app (planned decision, documented in the plan).
- Task 6 uses the production-profile alternative of the finding (planned).
- Task 6 was not RED-first: the validator change was written before the tests; RED was then shown against the pre-change validator.
- [Rule 1 - Bug] A literal secret-looking value in the new realm test tripped `check-no-secrets.mjs` (the CLI test in `deploy/scripts` failed); replaced by a placeholder with a non-unset default before the task 5 commit. Found during task 6 test authoring, fixed in the same working tree before commit f74f6fc.

## Not verifiable on this machine

- iOS compile and run of `IosKeychainTokenStore` and of the common Kotlin code on iOS: NOT RUN.
- First GitHub run of `tooling.yml` and the changed path filters: NOT RUN.
- Android `lintDebug` for both apps: NOT RUN in this task.

## Known Stubs

None.

## Threat Flags

None. `sharedModule`'s new `httpEngine` parameter is a test seam that production hosts never set; it adds no endpoint or trust boundary.

## Self-Check: PASSED

- Created files found: `.github/workflows/tooling.yml`, `SessionEndSignal.kt`, `deploy/scripts/web-image-args.test.mjs`.
- Seven commits are ancestors of HEAD (2b49c6f, 7143d9e, 8a6b86c, 1090e39, d68c75b, f74f6fc, 9312c25); `deploy/keycloak/myaward-realm.json` and `contract/openapi.json` are unchanged since `plan_head_before`; the working tree is clean apart from the untracked quick-task planning directory.
