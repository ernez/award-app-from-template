---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 11
subsystem: mobile-customer-app
tags: [android, compose-multiplatform, oidc, network-security-config, koin, static-config-tests]
status: complete

requires:
  - phase: 01-foundations-sign-in-and-receipt-discovery
    provides: ":shared" sessions, OIDC client, token stores, sharedModule (plan 01-09); AppRoot, AppIdentity.CUSTOMER, string catalogs (plan 01-15); the Shopper module pattern (plan 01-10); realm client myaward-customer (plan 01-02)
provides:
  - "composeApp-customer: CustomerApp, customerModule / customerAuthConfig (Koin), iOS MainViewController (klib compile only), framework ComposeAppCustomer"
  - "androidApp-customer: installable debug APK (applicationId pl.piomin.services.myaward.customer), release variant that fails without OIDC_ISSUER and API_BASE_URL"
  - "CustomerAppConfigTest: static configuration guard with 16 mutation cases"
affects: [01-12, 01-14]

actuals:
  tokens: 14500
  tasks: 2
  commits: 2
plan_head_before: 01bce19a873305c90f7ef443e2922ed6a75b699c
plan_head_after: 758c22d13eb979a769062ed6f5621cc5713a8330

tech-stack:
  added: []
  patterns:
    - "Customer app is the Shopper app pattern without the scanner: thin Compose module, Android application module, identity from AppIdentity.CUSTOMER, build-time inputs through androidComponents.onVariants"
    - "A second app's static test also compares against the first app's build file so a copied scheme or application id fails"

key-files:
  created:
    - composeApp-customer/build.gradle.kts
    - composeApp-customer/src/commonMain/kotlin/pl/piomin/services/myaward/customer/CustomerApp.kt
    - composeApp-customer/src/commonMain/kotlin/pl/piomin/services/myaward/customer/CustomerModule.kt
    - composeApp-customer/src/iosMain/kotlin/pl/piomin/services/myaward/customer/MainViewController.kt
    - androidApp-customer/build.gradle.kts
    - androidApp-customer/src/main/AndroidManifest.xml
    - androidApp-customer/src/debug/AndroidManifest.xml
    - androidApp-customer/src/debug/res/xml/network_security_config.xml
    - androidApp-customer/src/main/res/xml/data_extraction_rules.xml
    - androidApp-customer/src/main/res/values/strings.xml
    - androidApp-customer/src/main/res/values-bs/strings.xml
    - androidApp-customer/src/main/res/values/colors.xml
    - androidApp-customer/src/main/res/drawable/ic_launcher_foreground.xml
    - androidApp-customer/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
    - androidApp-customer/src/main/kotlin/pl/piomin/services/myaward/customer/android/CustomerApplication.kt
    - androidApp-customer/src/main/kotlin/pl/piomin/services/myaward/customer/android/MainActivity.kt
    - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/auth/CustomerAppConfigTest.kt
  modified: []

key-decisions:
  - "composeApp-customer has no Compose resources, no compose-resources dependency and no androidResources of its own: it has no strings, because every screen text comes from :shared"
  - "The Android launcher label is 'My Award' in both English and Bosnian (brand name, not translated); the shared catalog's in-app title 'My Award Kupac' is unchanged"
  - "CustomerApp does not wrap AppRoot in AppTheme: AppRoot already applies it, so the plan's 'composes AppTheme and AppRoot' is satisfied by AppRoot alone"

requirements-completed: [AUTH-01, FND-01]

duration: 14 min
completed: 2026-12-12
---

# Phase 1 Plan 11: Customer Android app Summary

The Customer app is its own Android application (`pl.piomin.services.myaward.customer`) hosting the shared sign-in, profile and refusal screens for the customer role, with no scanner and no camera; the debug APK builds and lints, the configuration is guarded by tests with negative cases, and every step that needs a phone is written below as NOT RUN.

## Status at a glance

| Part | Status |
|------|--------|
| Modules, manifest, build config, tests, debug APK, lint, coverage, iOS klib compile | Done and verified on this machine |
| Register, Google, refusal and Bosnian-text checks on a device or emulator | NOT RUN: no Android device attached (`adb devices` lists nothing) and no emulator was started |
| iOS (link, run, sign-in) | NOT RUN (macOS only); Kotlin compiled as iOS klibs only |

Requirements AUTH-01 and FND-01 are copied from the plan under `requirements-completed`. **The device half of AUTH-01 for the Customer (register, Google, refusal on a phone) is outstanding human verification** (checklist below).

## Tasks

| Task | Name | Commit |
|------|------|--------|
| 1 | Tracer: Customer app assembles and hosts the shared session for the customer role | 9ec4d2c |
| 2 | Static configuration tests with negative cases and the device sign-in check | 758c22d |

Tracer gate: the tracer `<verify>` is automated-only and `human_verify_mode` is `end-of-phase`, so it was re-run end to end (green) before expansion, no checkpoint.

## Verification results

| Check | Result |
|-------|--------|
| Task 1 verify: `OIDC_ISSUER=... API_BASE_URL=... ./gradlew --no-daemon :androidApp-customer:assembleDebug :androidApp-customer:lintDebug` | PASS (BUILD SUCCESSFUL, first run) |
| Task 2 / plan verify: `:shared:jvmTest :shared:koverVerify :androidApp-customer:assembleDebug :androidApp-shopper:assembleDebug :androidApp-customer:lintDebug` | PASS (final run after both commits) |
| `CustomerAppConfigTest` | 28 run, 0 failures, 0 skipped (12 positive checks, 16 mutation cases) |
| Whole `:shared:jvmTest` | 212 run, 0 failures, 0 skipped, 0 errors |
| Kover line coverage | 87.5 percent, bound 70; `:shared` only, no new exclusion |
| Debug APK | `androidApp-customer/build/outputs/apk/debug/androidApp-customer-debug.apk` exists (19,091,024 bytes; smaller than the Shopper APK because there is no scanner or CameraX) |
| Both APKs in one invocation | `:androidApp-customer:assembleDebug :androidApp-shopper:assembleDebug` BUILD SUCCESSFUL |
| Lint (`lintDebug`) | 0 errors, 4 warnings: `NewerVersionAvailable` (5 entries), `GradleDependency` (2), `AndroidGradlePluginVersion` (1), `OldTargetApi` (1). Nothing about manifest, resources or permissions. `OldTargetApi` is the same `targetSdk` 36 as the Shopper app (see deviations) |
| Merged debug manifest | one `uses-permission`: `INTERNET` (the other entry is the AndroidX dynamic-receiver permission named `pl.piomin.services.myaward.customer.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, added by the androidx.core merge, not requested by this app); `allowBackup="false"`; `networkSecurityConfig` only from the debug overlay; redirect activity scheme resolved to `pl.piomin.services.myaward.customer` |
| Release without variables | `env -u OIDC_ISSUER -u API_BASE_URL ./gradlew :androidApp-customer:assembleRelease` exits 1: `Execution failed for task ':androidApp-customer:generateReleaseBuildConfig' ... > OIDC_ISSUER must be set in the environment for a release build (no default)` |
| AC `grep -rn "KScan\|CAMERA\|camera" composeApp-customer androidApp-customer --include=*.kts --include=*.kt --include=*.xml` (build output excluded) | prints nothing (two comments that named the words were reworded first). Guard verified live: a `CAMERA` permission added to the manifest made it print 1 line; reverted with `git checkout`. The same mutation is covered in `CustomerAppConfigTest` |
| AC Customer scheme differs from the Shopper scheme | asserted twice (`the customer scheme and application id differ from the shopper ones` reads both build files; `the identity constants differ between the two apps`), plus two mutation tests |
| AC `git status --porcelain -- shared/src/commonMain composeApp-shopper androidApp-shopper` | prints nothing |
| `:composeApp-customer` iOS | `compileKotlinIosSimulatorArm64` and `compileKotlinIosArm64` pass as klibs only. NOT linked, NOT run. `MainViewController` never executed |

`CustomerAppConfigTest` mutation cases (each must fail the assertion it targets): cleartext enabled in the main manifest; network security config in the main manifest; backup enabled; CAMERA permission added (fails both the permission and the no-scanner rules); another extra permission; scanner dependency added to the compose module; Customer scheme equal to the Shopper's; Customer application id equal to the Shopper's; a different application id; a second domain in the network config; plain HTTP in `base-config`; subdomains of localhost; a localhost default in the release variant; a release provider that no longer throws; a remote debug default; an include in the extraction rules.

## Outstanding human verification (NOT RUN: no device attached)

The plan's human-check is **NOT RUN**. Record the device or emulator used (model, Android version) and each step as passed, failed or not run.

Prerequisites on this machine (Windows, `adb` at `C:\Users\Korisnik\AppData\Local\Android\Sdk\platform-tools\adb.exe`):

1. Connect a phone with USB debugging enabled (or start an emulator) and confirm it with `adb devices` (state `device`).
2. Start the local stack and the backend. Credentials come from the git-ignored `deploy/.env` and the environment, never from this document:
   - `docker compose -f deploy/docker-compose.yml up -d` (PostgreSQL and Keycloak; port 8080 is Keycloak).
   - `bash deploy/scripts/dev-backend.sh` (API on 8081).
   - The bootstrapped Shopper account for step 4 is created from the environment variables `MYAWARD_BOOTSTRAP_SHOPPER_EMAIL` and `MYAWARD_BOOTSTRAP_SHOPPER_PASSWORD` (set in `deploy/.env`). Use those two values; do not write them anywhere.
3. Forward the ports so `localhost` on the device reaches this machine (the issuer must be identical for the device and the API):
   - `adb reverse tcp:8080 tcp:8080`
   - `adb reverse tcp:8081 tcp:8081`
4. Build with the default debug values (`http://localhost:8080/realms/myaward`, `http://localhost:8081`; the build variables `OIDC_ISSUER` and `API_BASE_URL` unset) and install:
   - `./gradlew :androidApp-customer:assembleDebug`
   - `adb install -r C:\myDev\award-app-from-template\androidApp-customer\build\outputs\apk\debug\androidApp-customer-debug.apk`

Checks (NOT RUN, all):

1. Open "My Award" and tap Sign in: the system browser (Custom Tab) opens the Keycloak page.
2. Choose Register, create an account with email and password: the app returns and the profile shows that account's name and the customer role (read from the server).
3. Only if the Google client is configured (plan 01-03; the variables are named in `deploy/.env.example`): choose Google and complete consent: the profile shows the Google account name and the customer role. Otherwise report Google as not run.
4. Sign out, then sign in as the bootstrapped Shopper account: the refused screen names Customers, no profile data is shown; force-close with `adb shell am force-stop pl.piomin.services.myaward.customer` and reopen: the sign-in screen appears (no stale session).
5. Rotate the device and switch the system language to Bosnian: the screens stay usable and show Bosnian text.
6. Optional hygiene: `adb shell dumpsys package pl.piomin.services.myaward.customer | findstr /i "permission"` lists only INTERNET as requested; `adb shell run-as pl.piomin.services.myaward.customer ls` works on the debug build only.

iOS: NOT RUN. The macOS CI job must link `ComposeAppCustomer` and run the Gradle-level tests; the Xcode host project is not authored here.

## Behavior delivered against the plan truths

- Own Android application `pl.piomin.services.myaward.customer`, built from `:shared`, `:composeApp-customer` and `:androidApp-customer`; signs in only as `myaward-customer` and accepts only the customer role (the role gate lives in `:shared`, plan 01-09). Built and tested piece by piece; the end-to-end sign-in is NOT RUN on a device.
- Redirect scheme placeholder, `applicationId`, `AppIdentity.CUSTOMER` and the realm's registered redirect URI are identical and differ from the Shopper's, asserted by `CustomerAppConfigTest` (reads both build files and the realm file) together with the existing `AppIdentityRealmTest`.
- Issuer and API origin come from `OIDC_ISSUER` and `API_BASE_URL`; the release build fails when either is unset (verified); localhost defaults and plain HTTP exist only in debug, through a debug-only network security config for the single domain `localhost`.
- `allowBackup="false"`, data extraction rules excluding every domain, exactly `INTERNET` requested, no `uses-feature`.
- No scanner library, camera permission or the word "camera" or "scanner" in the Customer modules (guarded by a test and the plan's grep).
- iOS: `composeApp-customer` declares `iosArm64` and `iosSimulatorArm64` with the static framework `ComposeAppCustomer` and `MainViewController(issuer, apiBaseUrl)`; no Xcode project authored; nothing built or run.

## Deviations from Plan

### Auto-fixed Issues

None needed: the Shopper pattern transferred unchanged and the first build was green.

### Plan-text deviations

- **`composeApp-customer/build.gradle.kts` touched twice (Task 2 commit).** A comment in it contained the word "scanner", which the stricter no-scanner assertion in `CustomerAppConfigTest` (written in Task 2) flags; the comment was reworded in the Task 2 commit. This file is on the Task 1 list, not on Task 2's (budget 1 path, committed 2); comment-only change.
- **TDD ordering.** Task 2 is marked `tdd="true"` but, per the plan's own ordering, the modules existed from Task 1, so there was no honest red run: the test file was written against finished modules. Its first run was red once for a real reason (the no-scanner assertion tripped on a comment, fixed as above), then green. The mutation tests are the negative proof for every rule.
- **Extra rules beyond the plan's behavior list** (all within the single test file): the Customer compose module and manifests contain no `kscan`, `camera` or `scanner`; no `uses-feature`; application id (not only scheme) must differ from the Shopper's; a scanner-dependency mutation.
- **Compose resources omitted** from `composeApp-customer` (no `packageOfResClass`, no `components.resources`, no `androidResources { enable = true }`): the module has no resources, so none of it is needed.
- **`targetSdk` is 36** (the plan names none), as in the Shopper app; lint reports `OldTargetApi`. Raising it is left until behaviors can be checked on a device.
- **Bosnian app name** equals the English one ("My Award", brand name); the plan asks for localized `app_name` files, kept so a translated label can be dropped in later.
- **Commit message of Task 2** says "17 mutation cases"; the correct count is 16.
- **Context7** was not needed: no new library API. The OIDC registration pattern was copied from the Shopper app's final files.
- **File budgets:** Task 1: 16 paths committed (budget 16). Task 2: 2 paths committed (budget 1), see the first bullet. No file outside the plan lists was edited; `settings.gradle.kts` already includes the two modules by its directory loop.

**Total deviations:** 0 auto-fixed, plus the notes above. **Impact:** none on the plan's goals.

## Known limitations and stubs

- **Known Stubs:** none. The launcher icon (a diamond glyph) and colours are placeholders replaceable by design assets.
- Same limitation as the Shopper app: `onSignedOut` of `customerModule` is a no-op in the Android app, because Phase 1's only authenticated call is the profile load at sign-in; a phase that adds more API calls must route it to `SessionViewModel`.
- The Android token store, Custom Tabs flow and the `CustomerApplication` Koin graph have never run on a device or emulator; they are compiled, and the Koin graph shape is covered only by `SharedModuleTest` in `:shared`. The Android app module has no tests of its own.
- Self-registration in Keycloak (anyone can create a customer account) is the intended D-04 behavior; abuse controls on registration are a hosting and realm hardening item, not part of this plan.

## Threat surface

- T-01-44 (wrong role in the Customer app): mitigated by the shared RoleGate (plan 01-09), per-client scope mappings (plan 01-02) and server `hasRole` (plan 01-01). The on-device exercise with a Shopper account is checklist step 4: NOT RUN.
- T-01-45 (cleartext, backup, extra permissions in release): mitigated and tested with mutation cases; release verified to fail without the variables. Release build WITH variables was not repeated for this module (the Shopper's run is the evidence for the shared mechanism; the debug merged manifest and the tests cover the Customer's files).
- T-01-46 (redirect scheme collision): Customer scheme differs from the Shopper's and equals the realm's, asserted; PKCE S256 comes from plan 01-09. Not exercised on a device.
- T-01-SC (supply chain): no new dependency; no catalog change.
- No new network endpoint, contract change, secret, key, keystore or credential was added or printed.

## Notes for downstream plans

- Plan 01-12 and later can host additional customer screens in `composeApp-customer`; `CustomerApp` currently has no signed-in slot.
- The Kotlin test source sets and Kover measure only `:shared`; `:composeApp-customer` and `:androidApp-customer` have no unit tests.
- macOS CI should link `ComposeAppCustomer` alongside `ComposeAppShopper`.

## Self-Check: PASSED

- Commits 9ec4d2c and 758c22d are ancestors of HEAD on `gsd/phase-01-foundations-sign-in-and-receipt-discovery`; `git rev-list --count 01bce19..HEAD` was 2 before this SUMMARY.
- All files listed under key-files exist on disk (created by the two commits).
- The plan verification was green on the final tree (212 JVM tests, 87.5 percent coverage, both debug APKs built, lint 0 errors, iOS klibs compiled); the device checks are listed above as NOT RUN, not as passed.
