---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 10
subsystem: mobile-shopper-app
tags: [android, compose-multiplatform, kscan, qr-scanner, oidc, network-security-config, koin]
status: complete

requires:
  - phase: 01-foundations-sign-in-and-receipt-discovery
    provides: ":shared" sessions, OIDC client, token stores, sharedModule (plan 01-09); AppRoot, AppIdentity, string catalogs (plan 01-15); realm with myaward-shopper (plan 01-02)
provides:
  - "composeApp-shopper: ShopperApp, ShopperModule (Koin), KScanQrScanner, ScannerTestScreen, camera permission expect/actual, iOS MainViewController (klib compile only)"
  - "androidApp-shopper: installable debug APK (applicationId pl.piomin.services.myaward.shopper), release variant that fails without OIDC_ISSUER and API_BASE_URL"
  - "shared: ScannerTestViewModel and ScannerTestState (suppression state machine), AppRoot and ProfileScreen signedInSlot"
  - "ShopperAppConfigTest: static configuration guard with 14 mutation cases"
affects: [01-11, 01-12, 01-14]

actuals:
  tokens: 17185
  tasks: 2
  commits: 2
plan_head_before: b7ab69819d06fa09a721279dd34721de6736329b
plan_head_after: 8d268a3e5504ce9a1cad3325805c8de8b31d1d9f

tech-stack:
  added: [KScan 0.10.0 (composeApp-shopper only), androidx.activity:activity-compose 1.12.2, io.insert-koin:koin-android 4.2.2, com.android.application plugin (AGP 9.5.3)]
  patterns:
    - "Build-time config reaches the app as build config fields set lazily per variant through androidComponents.onVariants; the release provider throws when the variable is unset, so only a release build without it fails"
    - "A scanner library is named in exactly one class (KScanQrScanner); everything else sees the shared QrScanner interface"
    - "Configuration rules are assertion functions over file text, each paired with a mutated-copy test that must fail them"

key-files:
  created:
    - composeApp-shopper/build.gradle.kts
    - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/ShopperApp.kt
    - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/ShopperModule.kt
    - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/scanner/KScanQrScanner.kt
    - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/scanner/ScannerTestScreen.kt
    - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/scanner/CameraPermission.kt
    - composeApp-shopper/src/androidMain/kotlin/pl/piomin/services/myaward/shopper/scanner/CameraPermission.android.kt
    - composeApp-shopper/src/iosMain/kotlin/pl/piomin/services/myaward/shopper/scanner/CameraPermission.ios.kt
    - composeApp-shopper/src/iosMain/kotlin/pl/piomin/services/myaward/shopper/MainViewController.kt
    - composeApp-shopper/src/commonMain/composeResources/values/strings.xml
    - composeApp-shopper/src/commonMain/composeResources/values-bs/strings.xml
    - androidApp-shopper/build.gradle.kts
    - androidApp-shopper/src/main/AndroidManifest.xml
    - androidApp-shopper/src/debug/AndroidManifest.xml
    - androidApp-shopper/src/debug/res/xml/network_security_config.xml
    - androidApp-shopper/src/main/res/xml/data_extraction_rules.xml
    - androidApp-shopper/src/main/res/values/strings.xml
    - androidApp-shopper/src/main/res/values-bs/strings.xml
    - androidApp-shopper/src/main/res/values/colors.xml
    - androidApp-shopper/src/main/res/drawable/ic_launcher_foreground.xml
    - androidApp-shopper/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
    - androidApp-shopper/src/main/kotlin/pl/piomin/services/myaward/shopper/android/ShopperApplication.kt
    - androidApp-shopper/src/main/kotlin/pl/piomin/services/myaward/shopper/android/MainActivity.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/scanner/ScannerTestState.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/scanner/ScannerTestViewModel.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/scanner/ScannerTestViewModelTest.kt
    - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/auth/ShopperAppConfigTest.kt
  modified:
    - gradle/libs.versions.toml
    - build.gradle.kts
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/AppRoot.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/ProfileScreen.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/scanner/QrScanner.kt

key-decisions:
  - "KScan 0.10.0 is kept behind QrScanner on the strength of a compile check only; decoder behaviour on thermal paper is UNVERIFIED and the CameraX plus ML Kit fallback was NOT implemented, because there is no device evidence that KScan fails"
  - "Issuer and API origin are build config fields set per variant lazily (androidComponents.onVariants), because AGP 9.5.3 buildConfigField on a build type accepts only a String, not a Provider"
  - "The suppression window is sliding (measured from the last sighting of the same payload), so a code held steadily in view stays at one scan; a clock that moves backwards counts as a gap"
  - "KScan stops after its first match, so KScanQrScanner rebuilds the preview 700 ms after each decoded code to give continuous scanning; the view model suppresses the resulting repeats"
  - "The scanner state is cleared when the test screen leaves composition (also on rotation), so no payload outlives the screen"

requirements-completed: [AUTH-01, FND-01, RCPT-08]

duration: 22 min
completed: 2026-12-12
---

# Phase 1 Plan 10: Shopper Android app and scanner test screen Summary

The Shopper app is its own Android application (`pl.piomin.services.myaward.shopper`) hosting the shared sign-in screens for the shopper role, with a throwaway scanner test screen over KScan 0.10.0 behind the `QrScanner` interface; the debug APK builds and lints, and everything that needs a phone is written down below as NOT RUN.

## Status at a glance

| Part | Status |
|------|--------|
| Modules, manifest, build config, state machine, tests, debug APK, lint, coverage | Done and verified on this machine |
| Sign-in on a real phone, role refusal, scanner decoding on a phone | NOT RUN: no Android device attached (`adb devices` is empty) |
| KScan decoder on thermal receipt paper | UNVERIFIED pending the device test below |
| iOS (link, run, sign-in, scanning) | NOT RUN (macOS only); Kotlin compiled as iOS klibs only |

Requirements AUTH-01, FND-01 and RCPT-08 are listed under `requirements-completed` (copied from the plan); the shared-ID gate kept them open in REQUIREMENTS.md because sibling plans declare the same IDs. **The device-dependent halves of AUTH-01 (mobile sign-in on a phone) and RCPT-08 (reading a receipt from paper) are outstanding human verification** (see the checklist). Plan 01-14 must not rely on KScan decoding receipts until step 7 of the checklist passes.

## Tasks

| Task | Name | Commit |
|------|------|--------|
| 1 | Tracer: Shopper app assembles and signs in through the shared session to a profile | 681586b |
| 2 | KScan spike, QrScanner implementation and the throwaway scanner test screen | 8d268a3 |

Tracer gate: the tracer `<verify>` is automated-only and `human_verify_mode` is `end-of-phase`, so it was re-run end to end (green) before expansion, no checkpoint.

## Verification results

| Check | Result |
|-------|--------|
| Task 1 verify: `:shared:jvmTest --tests "*ShopperAppConfigTest*" :androidApp-shopper:assembleDebug :androidApp-shopper:lintDebug` | PASS (re-run after commit) |
| Task 2 / plan verify: `:shared:jvmTest :shared:koverVerify :androidApp-shopper:assembleDebug :androidApp-shopper:lintDebug` plus `:composeApp-shopper:compileKotlinIosSimulatorArm64` and `...IosArm64` | PASS (final run after both commits) |
| JVM tests | 184 run, 0 failures, 0 skipped. New: ScannerTestViewModelTest 19, ShopperAppConfigTest 22 |
| Kover line coverage (`koverLog`) | 87.5 percent, bound 70; no new exclusion |
| Debug APK | `androidApp-shopper/build/outputs/apk/debug/androidApp-shopper-debug.apk` exists (29,523,457 bytes), contains `libzxingcpp_android.so` for arm64-v8a, armeabi-v7a, x86 |
| Lint (`lintDebug`) | 0 errors; 9 warnings, all "newer version available" or `OldTargetApi` (see deviations). Nothing about manifest, resources or permissions |
| Merged debug manifest | `allowBackup="false"`, `dataExtractionRules`, `networkSecurityConfig` present; `HandleRedirectActivity` intent filter scheme resolved to `pl.piomin.services.myaward.shopper` |
| Release variant without variables | `env -u OIDC_ISSUER -u API_BASE_URL ./gradlew :androidApp-shopper:assembleRelease` exits 1: `Execution failed for task ':androidApp-shopper:generateReleaseBuildConfig' ... > OIDC_ISSUER must be set in the environment for a release build (no default)` |
| Release variant with variables | `assembleRelease` with both set: BUILD SUCCESSFUL, `androidApp-shopper-release-unsigned.apk`; merged release manifest has 0 matches for `cleartext` or `networkSecurityConfig` |
| AC `grep -c "cleartext" androidApp-shopper/src/main/AndroidManifest.xml` | 0. Guard mutation covered by `mutation - cleartext enabled in the main manifest is detected` |
| AC `grep -rn "KScan\|org.ncgroup" shared/src` | prints nothing (after a doc-comment edit, see deviations). Guard verified live: a scratch file importing `org.ncgroup.kscan` made it print 1 line; removed |
| AC `grep -rnE "println\|Log\.(d\|i\|v\|w\|e)\(" composeApp-shopper/src shared/.../scanner` | prints nothing. Guard verified live with a scratch `println(p)`; removed |
| AC `uses-permission` in main manifest | exactly `INTERNET` and `CAMERA`; enforced by `ShopperAppConfigTest` (mutation: an added `READ_CONTACTS` fails it) |
| AC no keystore, jks or local.properties | `git status --porcelain` lists none |
| AC `ShopperAppConfigTest` mutation cases | 14 mutation tests, each fails the assertion it targets (cleartext or network config in main manifest, backup on, extra permission, other redirect scheme, other application id, second domain, base-config plain HTTP, subdomains, localhost default in release, non-throwing release provider, remote debug default, include in extraction rules) |
| Strings parity of the composeApp-shopper catalogs (en vs bs) | same key set (checked with a one-off diff; not covered by an automated test) |
| `:composeApp-shopper` iOS | Compiled as klibs for iosSimulatorArm64 and iosArm64 only. NOT linked, NOT run. `MainViewController` and `CameraPermission.ios` never executed |

## KScan spike outcome (D-11, D-16)

- **Result: compiles; decoder behaviour on thermal paper UNVERIFIED pending device test.**
- Context7 (MCP and `ctx7` CLI) was not available. The 0.10.0 API was read from the published `KScan-0.10.0-sources.jar` and `KScan-android-0.10.0-sources.jar` on Maven Central: `ScannerView(codeTypes, modifier, cameraId, scannerController, filter, result)`, `BarcodeFormat.FORMAT_QR_CODE`, `BarcodeResult.OnSuccess(barcode)` / `OnFailed(exception)`, `Barcode(data, format, rawBytes)`. The OIDC Android factory API (`AndroidCodeAuthFlowFactory().registerActivity(activity)`, manifest placeholder `oidcRedirectScheme`) was read from the `oidc-appsupport-android-0.18.4` sources and AAR manifest in the same way.
- Compiled for the Android target (`:composeApp-shopper:compileAndroidMain`, and inside `assembleDebug`) and as iOS klibs. KScan is declared only in `composeApp-shopper` commonMain; `:shared` has no KScan reference (placement recorded as the plan asks: `:shared`'s JVM test target cannot resolve a mobile-only scanner).
- Known properties from the sources, relevant to the device test: Android decodes with zxing-cpp on a dedicated analysis thread at 1280x720, tries an inverted frame every few empty frames, and requires the same value on two frames before reporting (so a half-covered or blurred frame is rarely accepted). After the first match it unbinds the camera and holds the frame; `KScanQrScanner` therefore restarts the preview after 700 ms.
- The fallback (CameraX plus ML Kit behind the same interface) was **not** implemented. Per the executor brief it is switched to only on device evidence, and none exists. The change would be confined to `ShopperModule.kt` (one `single<QrScanner>` line) plus the new implementation.
- KScan is pre-1.0 and single-maintainer (T-01-SC): pinned in the catalog, from Maven Central, behind the interface. Gradle dependency verification is not enabled, so the artifacts are not hash-verified beyond version pinning.

## Outstanding human verification (NOT RUN: no device attached)

Do these on a physical Android phone (the emulator camera does not count). Record device model and Android version, and each step as passed, failed or not run. Until then the plan's human-check is **NOT RUN**.

Prerequisites on this machine (Windows, `adb` at `C:\Users\Korisnik\AppData\Local\Android\Sdk\platform-tools\adb.exe`):

1. Enable USB debugging on the phone, connect it, accept the RSA prompt, and confirm `adb devices` lists it as `device`.
2. Start the local stack and the backend. Credentials come from the git-ignored `deploy/.env` and the environment, never from this document:
   - `docker compose -f deploy/docker-compose.yml up -d` (PostgreSQL and Keycloak; port 8080 is Keycloak).
   - `bash deploy/scripts/dev-backend.sh` (listens on 8081 by default, `PORT` in the backend application config).
   - The bootstrapped Shopper account is created from the environment variables `MYAWARD_BOOTSTRAP_SHOPPER_EMAIL` and `MYAWARD_BOOTSTRAP_SHOPPER_PASSWORD` (set in `deploy/.env`, read by `dev-backend.sh` and the Compose file). Sign in with those two values; do not write them anywhere.
3. Forward the ports so `localhost` on the phone reaches this machine (the issuer must be identical for the phone and the API, research Pitfall 4):
   - `adb reverse tcp:8080 tcp:8080`
   - `adb reverse tcp:8081 tcp:8081`
4. Install the debug APK (built with the default debug values, `http://localhost:8080/realms/myaward` and `http://localhost:8081`):
   - `adb install -r C:\myDev\award-app-from-template\androidApp-shopper\build\outputs\apk\debug\androidApp-shopper-debug.apk`
   - If the APK was built with different `OIDC_ISSUER` or `API_BASE_URL` values, rebuild with the defaults: `./gradlew :androidApp-shopper:assembleDebug` with those two variables unset or set to the localhost values.

Checks:

1. Sign in as the bootstrapped Shopper through the system browser with email and password: the profile shows the Shopper's name and role from the server. Sign out.
2. Register a new account on the Keycloak page (it receives the customer role) and sign in: the refused screen names Shoppers, shows no profile data; force-close and reopen the app: the sign-in screen appears (no stale session, nothing in storage).
3. If the Google client is configured (plan 01-03), choose Google on the Keycloak page and confirm the same refusal for a new Google account; otherwise report Google as not run.
4. Signed in as the Shopper, open "Scanner test", deny the camera permission: the explanation and the "Grant camera access" button appear; grant it: the preview opens. If the system prompt does not appear a second time, allow the camera in the system settings and return to the app (the permission is re-read on resume).
5. Scan a QR code shown on another screen: the raw payload and the format `QR_CODE` appear, count 1. Keep it in view for several seconds: the count does not climb. Move away for more than 1.5 s and scan it again: count 2. Copy places the payload on the clipboard only after tapping (paste it elsewhere to confirm; before tapping, the clipboard must not contain it). Clear returns to scanning.
6. Check that the payload is not in the logs: `adb logcat -d | findstr /i "<a distinctive part of the payload>"` prints nothing from the app (no payload logging is expected).
7. **Decisive for D-11 / RCPT-08:** scan a QR printed on thermal paper (a real receipt if at hand) in normal indoor light, at several distances and angles, and note whether it decodes reliably. If it does not, implement the CameraX plus ML Kit fallback behind `QrScanner` and re-test; do not start plan 01-14 on KScan until this passes.
8. Optional: rotate the device on the scanner screen (the last payload is cleared on rotation by design), and check the Bosnian text by switching the device language to Bosnian.

iOS: NOT RUN. The macOS CI job must link `ComposeAppShopper` and run the Gradle-level tests; the Xcode host project (including `NSCameraUsageDescription`) is not authored here.

## Behavior delivered against the plan truths

- The Shopper app is its own Android application built from `:shared`, `:composeApp-shopper` and `:androidApp-shopper`; it signs in only as `myaward-shopper` and accepts only the shopper role (the role gate lives in `:shared`, plan 01-09). Verified by build and by tests of the pieces; the end-to-end sign-in is NOT RUN on a device.
- The redirect scheme (manifest placeholder), `applicationId`, `AppIdentity.SHOPPER` and the realm file's registered redirect URI are identical, asserted by `ShopperAppConfigTest` (reads the build file and the realm file) together with the existing `AppIdentityRealmTest`.
- Issuer and API base URL come from `OIDC_ISSUER` and `API_BASE_URL`; the release build fails when either is unset; localhost defaults and plain HTTP exist only in debug, through a debug-only network security config for the single domain `localhost` (no subdomains, no base-config permission).
- `allowBackup="false"`, data extraction rules excluding every domain for cloud backup and device transfer, and exactly `INTERNET` plus `CAMERA` (camera hardware not required).
- Scanner test screen reachable only from the signed-in Shopper profile (the screen closes when the session leaves `SignedIn`): last payload only, never logged (grep gate), repeats suppressed in a sliding 1500 ms window, denied permission explained, copy only on tap, state cleared when the screen is left.
- iOS: `composeApp-shopper` declares `iosArm64` and `iosSimulatorArm64` with the static framework `ComposeAppShopper` and a `MainViewController(issuer, apiBaseUrl)` entry point; no Xcode project authored; nothing built or run.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking] Root `build.gradle.kts` needed the `com.android.application` alias**
- **Found during:** Task 1 (the application module applies the plugin by alias, and AGP is already on the root plugin classpath through the other aliases, which would reject a second versioned request)
- **Fix:** added `alias(libs.plugins.android.application) apply false` to the root build script (and the plugin entry to the catalog, which the plan lists). **File outside the plan list:** `build.gradle.kts`.
- **Commit:** 681586b

**2. [Rule 3 - Blocking] `buildConfigField` takes only a String in AGP 9.5.3**
- **Found during:** Task 1, first build (script compilation error)
- **Issue:** the plan puts the fields in `buildTypes { debug, release }`; a lazy failing provider cannot be passed there, and an eager read would make the release check fail at configuration time even for a debug build.
- **Fix:** `androidComponents.onVariants` puts `OIDC_ISSUER` and `API_BASE_URL` into `variant.buildConfigFields` from a provider: the release variant reads `releaseValue(name)`, which throws a `GradleException` naming the variable; the debug variant uses `debugValue(name, localhostDefault)`. The release failure appears when the release `BuildConfig` is generated, which is the asserted behavior. `ShopperAppConfigTest` asserts this shape (and its mutations) instead of a `release { }` block.
- **Commit:** 681586b

**3. [Rule 3 - Blocking] iOS entry used an API that does not exist in common Koin; back handling and clipboard APIs differ in Compose Multiplatform 1.13.0**
- **Found during:** Task 1 (iOS klib compile) and Task 2 (Android compile)
- **Fix:** `KoinPlatform.getKoinOrNull()` instead of `GlobalContext`. The common `BackHandler` is deprecated and does not resolve on the Android target, so system-back handling was not added (see Known limitations). `ClipEntry.withPlainText` does not resolve on Android, so the screen uses `LocalClipboardManager.setText` (deprecated, suppressed with a comment) which works in common code on both targets.
- **Commits:** 681586b, 8d268a3

### Plan-text deviations (recorded as requested)

- **`ShopperApp(viewModel)` takes no `signedInSlot` parameter.** Task 1 listed the slot, but the shared slot is added in Task 2; the Shopper app creates its own slot content (the "Scanner test" button) inside `ShopperApp`, so callers pass only the view model. The slot parameter exists on `AppRoot` and `ProfileScreen`.
- **File-budget deviations.** Task 1 budget 18 paths: 19 committed; the extra is the root `build.gradle.kts` (deviation 1). Task 2 budget 16 paths: 19 committed; the extras are `ShopperModule.kt` (registers `QrScanner` and `ScannerTestViewModel`, listed only under Task 1), `shared/.../scanner/QrScanner.kt` (doc comment reworded so the acceptance grep `grep -rn "KScan\|org.ncgroup" shared/src` prints nothing; the old comment named the library) and `ShopperAppConfigTest.kt` (the permission rule tightened from `{INTERNET}` to `{INTERNET, CAMERA}` once Task 2 added the camera permission). `gradle/libs.versions.toml` was edited in both tasks as the plan lists it for both.
- **TDD ordering.** `ScannerTestViewModelTest` was written first and the run failed to compile (no `ScannerTestViewModel` yet) before any implementation existed; the tests and the code were then committed together, not as separate test and feat commits. All 19 behavior cases pass.
- **State shape.** `ScannerTestState` is a sealed interface (`Idle`, `NeedsPermission`, `Scanning(error)`, `Result(payload, format, count, seenAt, error)`); `Result` redacts the payload in `toString`. The error message key is the enum `ScannerMessage.SCAN_FAILED`.
- **`targetSdk` is 36** (the plan names none); `compileSdk` is 37.1 as in `:shared`. Lint reports `OldTargetApi`; raising it was left until behaviors can be checked on a device.
- **Bosnian app name** is "My Award Prodavač", the same string as `app_name_shopper` in the shared catalog; the Bosnian texts are written by the executor and not reviewed by a native speaker.
- **`ScannerTestScreen` hoists a single preview call site** for the Scanning and Result states so the camera is not reopened when a code is read.
- **No automated test for the composeApp-shopper string catalogs** (the module has no JVM target); parity was checked once by hand.

**Total deviations:** 3 auto-fixed (all blocking) plus the plan-text and file-budget notes above. **Impact:** none on the plan's goals; the release-failure behavior is the same as specified, only the mechanism differs.

## Known limitations and stubs

- **Known Stubs:** none. `ScannerTestScreen` is intentionally throwaway (D-03) and is replaced in Phase 3; the launcher icon and colours are placeholders replaceable by design assets.
- `onSignedOut` of `shopperModule` is a no-op in the Android app: in Phase 1 the only authenticated call is the profile load at sign-in, so a later refresh failure has no screen to act on. A phase that adds more API calls must route this to `SessionViewModel` (recorded for plans 01-12 and later).
- System back on the scanner test screen leaves the app (no back handler); the on-screen Back button returns to the profile. Rotation clears the scanned payload.
- If the user permanently denies the camera, the "Grant camera access" button does nothing visible; the explanation tells them to use the system settings, and the permission is re-read on resume.
- The iOS camera permission actual reports "granted" and relies on the system prompt; the Xcode host must declare `NSCameraUsageDescription`.
- The Android token store, Custom Tabs flow and the whole `ShopperApplication` Koin graph have never run on a device or emulator; they are compiled and the Koin graph shape is covered only by `SharedModuleTest` in `:shared`, not by an Android test (the Android app module has no tests).

## Threat surface

- T-01-40 (payload disclosure): mitigated: only the last payload held, shown on screen, never logged (grep gate verified live, state `toString` redacts), clipboard only on tap, state cleared on leaving the screen. Not verified on a device (checklist step 5 and 6).
- T-01-41 (plain HTTP / localhost defaults in release): mitigated and tested; release build verified to fail without the variables and to contain no `cleartext` or `networkSecurityConfig` when built with them.
- T-01-42 (backup extraction): mitigated and tested (`allowBackup`, extraction rules for cloud backup and device transfer).
- T-01-43 (redirect scheme collision): the Shopper scheme differs from the Customer scheme and equals the realm value, asserted; PKCE S256 comes from plan 01-09; claimed https app links remain hardening in `docs/PILOT-READINESS.md`. Not exercised on a device.
- T-01-SC (supply chain): KScan 0.10.0, `activity-compose` 1.12.2 and `koin-android` 4.2.2 pinned in the catalog from Maven Central and Google Maven; the KScan sources were read before use; no hash verification (Gradle dependency verification is not enabled). KScan pulls zxing-cpp 3.1.1 and CameraX 1.6.2 transitively.
- No new network endpoint or contract change. No secret, key, keystore or credential was added or printed.

## Notes for downstream plans

- Plan 01-11 (Customer app) can copy the module layout: `androidApp-customer` applies `libs.plugins.android.application` and `kotlin.compose`, sets the issuer and API origin through `androidComponents.onVariants` the same way, and supplies `AndroidSecureTokenStore` plus `AndroidCodeAuthFlowFactory` registered in `MainActivity.onCreate`. `AppIdentity.CUSTOMER` is the identity source and `ShopperAppConfigTest` is the template for its own configuration test.
- Plan 01-14 (receipt discovery) needs the on-device decoder verdict from checklist step 7 before it relies on KScan; if the verdict is "fails", the fallback replaces `KScanQrScanner` behind `QrScanner`.
- The Kotlin test source sets and Kover only measure `:shared`; `:composeApp-shopper` and `:androidApp-shopper` have no unit tests.

## Self-Check: PASSED

- Commits 681586b and 8d268a3 are ancestors of HEAD on `gsd/phase-01-foundations-sign-in-and-receipt-discovery`; `git rev-list --count b7ab698..HEAD` was 2 before this SUMMARY.
- All files listed under key-files exist on disk (created by the two commits; `git show --name-only` of each commit checked).
- The plan verification was green on the final tree (184 tests, 87.5 percent coverage, debug APK built, lint 0 errors, iOS klibs compiled); the device checks are listed above as NOT RUN, not as passed.
