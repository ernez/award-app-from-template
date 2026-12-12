---
phase: 01-foundations-sign-in-and-receipt-discovery
fixed_at: 2026-12-12
review_path: .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-REVIEW-mobile.md
iteration: 1
findings_in_scope: 3
fixed: 3
skipped: 0
status: all_fixed
---

# Phase 1 (part B, mobile): Code Review Fix Report

**Source review:** `01-REVIEW-mobile.md` (0 Critical, 3 Warning; 6 Info left alone as instructed)
**Where verification ran:** the main checkout on Windows (no worktree; the three fixers share it).

## Fixed Issues

### WR-01: sign-out after an app restart cannot send `id_token_hint`

**Status:** fixed (logic fix: requires human verification of the real Keycloak end-session behaviour)
**Commit:** dc2f3bd
**Files:** `shared/.../auth/AuthClient.kt`, `auth/OidcAuthClient.kt`, `session/SessionViewModel.kt`, tests `SessionViewModelTest`, `OidcAuthClientTest`, `BearerAuthTest`, `fakes/FakeAuthClient`, new `session/SessionSignOutWithOidcClientTest`
**Applied fix:** `AuthClient.signOut` now takes `idTokenHint: String? = null`. `SessionViewModel.signOut()` reads the stored ID token before wiping the store and passes it as the hint; the refused-sign-in path passes the ID token of that sign-in. `OidcAuthClient` prefers the caller's hint, then the in-memory token, then the store. Tokens stay redacted in `toString` and are not logged.
**Tests:** SessionViewModel-level tests (restore then sign-out sends the stored token; no stored token sends no hint; unreadable store still signs out; refused sign-in passes its ID token) and a SessionViewModel + real `OidcAuthClient` test (only the browser flow factory faked) asserting the end-session request carries the stored token and the store is wiped. Checked to fail without the fix: with the hint forced to null, 2 tests failed.

### WR-02: a network-only refresh failure wiped the stored session

**Status:** fixed (logic fix: requires human verification)
**Commit:** 2bc9fdd
**Files:** `shared/.../api/BearerAuth.kt`, `api/MeRepository.kt`, tests `BearerAuthTest`, new `session/SessionRefreshIntegrationTest`
**Applied fix:** when the refresh fails with `network`, `installBearerAuth` no longer returns `null` (which surfaced the original 401 as `ApiError.Unauthorized`); it throws an internal `RefreshUnavailableException`, which `ApiMeRepository` maps to `ApiError.Network`, so `SessionViewModel` shows `Failed("network")` and keeps the tokens (retry needs no browser). Definitive failures (access_denied, cancelled, throwing refresh, no refresh token) still clear the store, signal sign-out once and surface Unauthorized.
**Tests:** `SessionRefreshIntegrationTest` runs `SessionViewModel` + `ApiMeRepository` + `installBearerAuth` + MockEngine: refresh success restores the session with renewed tokens (positive); network failure keeps the stored tokens, no sign-out, no browser (negative); retry after the provider is back succeeds without the browser; rejected refresh token and a missing refresh token still end the session. The existing `BearerAuthTest` case was changed to expect `RefreshUnavailableException` instead of a 401. Checked to fail without the fix: with `throw` replaced by `null`, 4 tests failed.

### WR-03: scanner state ignored camera permission across re-entry and rotation

**Status:** fixed (state-handling fix: requires human verification on a device; no Compose UI test exists in this module)
**Commit:** 06afc88
**Files:** `shared/.../scanner/ScannerTestViewModel.kt`, `composeApp-shopper/.../ShopperApp.kt`, `composeApp-shopper/.../scanner/ScannerTestScreen.kt`, test `ScannerTestViewModelTest`
**Applied fix:** the unconditional reset on dispose is removed (a rotation disposes the composition, so it dropped a held scan). New `ScannerTestViewModel.leave()` (to `Idle`, payload forgotten) is called by `ShopperApp` only when the screen is really left (Back, or the session ending), so the next visit starts from the permission result. `clear()` (the user's Clear button) no longer moves `Idle`/`NeedsPermission` to `Scanning`. The preview is mounted only when `permission.granted` is true in addition to the state check. This differs from the review sketch (`forgetPayload()`/`reset()` on dispose) because a dispose-time reset cannot tell a rotation from a real exit.
**Tests:** clear never starts scanning without permission; clear before the permission result stays idle; leave then denied permission goes to `NeedsPermission` and never to `Scanning`; leave forgets the payload and a re-entry with permission starts fresh; a rotation (permission reported again) keeps the held scan; a revoked permission drops it. The "clear while denied" test fails against the old `clear()`.

## Skipped Issues

None. Info items IN-01 to IN-06 were out of scope and are untouched.

## Verification

Run from the main checkout on Windows with `OIDC_ISSUER=http://localhost:8080/realms/myaward API_BASE_URL=http://localhost:8081`:

| Command | Result |
|---------|--------|
| `./gradlew :shared:jvmTest :shared:koverVerify :androidApp-shopper:assembleDebug :androidApp-customer:assembleDebug :androidApp-shopper:lintDebug :androidApp-customer:lintDebug` | BUILD SUCCESSFUL (run after WR-03; jvmTest was also run after WR-01 and WR-02) |
| Kover (bound 70) | holds; line coverage 87.8 %, branch 75.2 % (`shared/build/reports/kover/report.xml`) |
| `:shared:compileKotlinIosSimulatorArm64`, `:shared:compileTestKotlinIosSimulatorArm64`, `:composeApp-customer:compileKotlinIosSimulatorArm64`, `:composeApp-shopper:compileKotlinIosSimulatorArm64` | ran and compiled (Kotlin/Native klib compile works on Windows) |
| `:shared:iosSimulatorArm64Test`, `:composeApp-*:linkDebugFrameworkIosSimulatorArm64` | NOT RUN: skipped by Gradle on Windows (needs macOS); `ios.yml` on the macOS runner is the check |

Not verified: behaviour on a device or emulator (rotation, permission denial, real Keycloak end-session with `id_token_hint`).

Commits touch only `shared/` and `composeApp-shopper/`; `.planning/state.json`, `docs/` and the other fixers' paths were not staged.

---

_Fixed: 2026-12-12_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
