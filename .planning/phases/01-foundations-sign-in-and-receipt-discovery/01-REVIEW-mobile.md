---
phase: 01-foundations-sign-in-and-receipt-discovery
reviewed: 2026-12-12T00:00:00Z
depth: standard
files_reviewed: 101
files_reviewed_list:
  - androidApp-customer/build.gradle.kts
  - androidApp-customer/src/debug/AndroidManifest.xml
  - androidApp-customer/src/debug/res/xml/network_security_config.xml
  - androidApp-customer/src/main/AndroidManifest.xml
  - androidApp-customer/src/main/kotlin/pl/piomin/services/myaward/customer/android/CustomerApplication.kt
  - androidApp-customer/src/main/kotlin/pl/piomin/services/myaward/customer/android/MainActivity.kt
  - androidApp-customer/src/main/res/drawable/ic_launcher_foreground.xml
  - androidApp-customer/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
  - androidApp-customer/src/main/res/values-bs/strings.xml
  - androidApp-customer/src/main/res/values/colors.xml
  - androidApp-customer/src/main/res/values/strings.xml
  - androidApp-customer/src/main/res/xml/data_extraction_rules.xml
  - androidApp-shopper/build.gradle.kts
  - androidApp-shopper/src/debug/AndroidManifest.xml
  - androidApp-shopper/src/debug/res/xml/network_security_config.xml
  - androidApp-shopper/src/main/AndroidManifest.xml
  - androidApp-shopper/src/main/kotlin/pl/piomin/services/myaward/shopper/android/MainActivity.kt
  - androidApp-shopper/src/main/kotlin/pl/piomin/services/myaward/shopper/android/ShopperApplication.kt
  - androidApp-shopper/src/main/res/drawable/ic_launcher_foreground.xml
  - androidApp-shopper/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
  - androidApp-shopper/src/main/res/values-bs/strings.xml
  - androidApp-shopper/src/main/res/values/colors.xml
  - androidApp-shopper/src/main/res/values/strings.xml
  - androidApp-shopper/src/main/res/xml/data_extraction_rules.xml
  - build.gradle.kts
  - composeApp-customer/build.gradle.kts
  - composeApp-customer/src/commonMain/kotlin/pl/piomin/services/myaward/customer/CustomerApp.kt
  - composeApp-customer/src/commonMain/kotlin/pl/piomin/services/myaward/customer/CustomerModule.kt
  - composeApp-customer/src/iosMain/kotlin/pl/piomin/services/myaward/customer/MainViewController.kt
  - composeApp-shopper/build.gradle.kts
  - composeApp-shopper/src/androidMain/kotlin/pl/piomin/services/myaward/shopper/scanner/CameraPermission.android.kt
  - composeApp-shopper/src/commonMain/composeResources/values-bs/strings.xml
  - composeApp-shopper/src/commonMain/composeResources/values/strings.xml
  - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/ShopperApp.kt
  - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/ShopperModule.kt
  - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/scanner/CameraPermission.kt
  - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/scanner/KScanQrScanner.kt
  - composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/scanner/ScannerTestScreen.kt
  - composeApp-shopper/src/iosMain/kotlin/pl/piomin/services/myaward/shopper/MainViewController.kt
  - composeApp-shopper/src/iosMain/kotlin/pl/piomin/services/myaward/shopper/scanner/CameraPermission.ios.kt
  - gradle.properties
  - gradle/libs.versions.toml
  - gradle/wrapper/gradle-wrapper.properties
  - gradlew
  - gradlew.bat
  - settings.gradle.kts
  - shared/build.gradle.kts
  - shared/src/androidMain/kotlin/pl/piomin/services/myaward/shared/auth/AndroidSecureTokenStore.kt
  - shared/src/commonMain/composeResources/values-bs/strings.xml
  - shared/src/commonMain/composeResources/values/strings.xml
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/ApiClientFactory.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/ApiError.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/BearerAuth.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/MeRepository.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/ProblemDetails.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/AppIdentity.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/AuthClient.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/AuthConfig.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/ClaimParser.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClient.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/Role.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/RoleGate.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/TokenStore.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/Tokens.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/TokensJson.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/di/SharedModule.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/model/Me.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/scanner/QrScanner.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/scanner/ScanResult.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/scanner/ScannerTestState.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/scanner/ScannerTestViewModel.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionState.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModel.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/AppRoot.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/AppTheme.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/Previews.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/ProfileScreen.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/RefusedScreen.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/SignInScreen.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/uimodel/SessionUiModel.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/api/BearerAuthTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/api/MeRepositoryTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/auth/ClaimParserTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClientTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/auth/RoleGateTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/auth/TokensJsonTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/di/SharedModuleTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/fakes/FakeAuthClient.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/fakes/FakeMeRepository.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/fakes/FakeQrScanner.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/fakes/FakeTokenStore.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/fakes/FakesTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/scanner/ScannerTestViewModelTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModelTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/uimodel/SessionUiModelTest.kt
  - shared/src/iosMain/kotlin/pl/piomin/services/myaward/shared/auth/IosKeychainTokenStore.kt
  - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/auth/AppIdentityRealmTest.kt
  - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/auth/CustomerAppConfigTest.kt
  - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/auth/OidcSpikeTest.kt
  - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/auth/ShopperAppConfigTest.kt
  - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/ui/StringsParityTest.kt
findings:
  critical: 0
  warning: 3
  info: 6
  total: 9
status: issues_found
---

# Phase 1 (part B, mobile): Code Review Report

**Reviewed:** 2026-12-12
**Depth:** standard
**Files Reviewed:** 101
**Status:** issues_found

## Summary

Reviewed the KMP mobile code: token stores, bearer/refresh logic, OIDC client, session view model, screens, scanner wrapper, manifests and Gradle files. The security posture is mostly sound: tokens are only in Keystore-encrypted storage or the Keychain, `Tokens` redacts itself in `toString`, nothing logs tokens, failure UI text comes only from fixed codes, `allowBackup` is false with extraction rules that exclude everything, cleartext is permitted only for `localhost` in the debug source set, the only permission in the Customer app is INTERNET, and the bearer header is host/port-restricted. I found no Critical issues.

Three behavioural defects are worth fixing before real devices are used. Two come from the session layer and the auth layer disagreeing with each other (sign-out loses `id_token_hint` after an app restart; a network-only refresh failure still wipes the session). The third is a scanner state bug that can mount the camera preview without permission.

Scope notes, stated honestly:
- Not read in depth: `Me.kt`, the test fakes, `FakesTest`, the remaining commonTest/jvmTest files other than those quoted below, the launcher drawables, the Android `strings.xml`/`colors.xml`, `gradlew`/`gradlew.bat`. No issue was looked for or found in them.
- I did not run anything. iOS code, device behaviour and KScan decoding were not assessed (already documented as unverified).
- The stale `androidApp-*/build/intermediates` manifests are git-ignored build output and were not treated as source.

## Warnings

### WR-01: After an app restart, sign-out cannot send `id_token_hint`; the identity-provider session is left alive

**File:** `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModel.kt:74-79` and `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClient.kt:41-44,67-86`
**Issue:** `SessionViewModel.signOut()` calls `clearTokens()` first and `endRemoteSession()` second. `OidcAuthClient.signOut()` takes the ID token from the in-memory `sessionIdToken`, and only falls back to `storedIdTokenOrNull()`, which reads the token store. `sessionIdToken` is set only by `signIn()` and `refresh()`. After a process restart the session is restored via `restore()`, which neither signs in nor refreshes (the happy path), so `sessionIdToken` is null. The store was already wiped one line earlier, so the "fall back to the stored id token after a restart" branch can never find anything in production. `endSession(null)` is then called. The unit test `sign-out falls back to the stored id token after a restart` (OidcAuthClientTest.kt:272-280) passes only because it uses a populated store and does not go through `SessionViewModel`, so it hides the ordering problem. The class comment itself says the in-memory copy exists "even though the session layer clears the token store first", but it covers only the sign-in-then-sign-out-in-one-process case.
Effect: on the common path (open app, restored session, tap Sign out) the end-session request has no `id_token_hint`, so Keycloak typically cannot identify and end the SSO session silently, or shows a logout confirmation, and the browser SSO cookie can survive. The Shopper app is meant for cashiers who may share a device, so the next "Sign in" in the system browser can reuse the previous user's session. That defeats the sign-out the code tries hard to provide elsewhere (see the Refused path comment "so another user can sign in on this device"). Whether Keycloak then ends the session or merely prompts depends on its handling of a missing hint; either way this is not the designed behaviour.
**Fix:** Capture the ID token before clearing the store. For example, read it in `SessionViewModel.signOut()` and hand it to the auth client, or reorder so the remote end-session runs before the local wipe but the local wipe still happens if it fails:
```kotlin
fun signOut() {
    viewModelScope.launch {
        val idToken = runCatching { tokenStore.load()?.idToken }.getOrNull()   // before the wipe
        clearTokens()
        endRemoteSession(idToken)          // AuthClient.signOut(idToken: String?) or a seed method
        mutableState.value = SessionState.SignedOut
    }
}
```
Alternatively seed `OidcAuthClient.sessionIdToken` from the store inside `restore()`. Add a `SessionViewModel` + real `OidcAuthClient` test that restores from a store and then signs out, asserting the hint is sent.

### WR-02: A refresh that failed only on the network still wipes the stored session

**File:** `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModel.kt:128-146` (with `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/BearerAuth.kt:58-63`)
**Issue:** `installBearerAuth` deliberately keeps the tokens when the refresh failed with `network` ("the session may still be valid", BearerAuth.kt:27-28, tested in `a refresh that only failed on the network keeps the session`). In that case `refreshTokens` returns null, the original 401 is surfaced, and `ApiMeRepository` returns `ApiResult.Failure(ApiError.Unauthorized)`. `SessionViewModel.loadProfile()` maps every `ApiError.Unauthorized` to `rejectSession(CODE_UNAUTHORIZED)`, which calls `clearTokens()`. So the sequence "API reachable, access token expired, identity provider unreachable or answering 5xx (`OidcAuthClient.tokenRequestCode` maps 5xx to `network`)" ends with the refresh token deleted and the user forced through the browser again, exactly what the BearerAuth contract says must not happen. The two layers each have tests, but no test covers them together, so the contradiction is not caught.
**Fix:** Let the bearer layer signal the difference, and have the session layer clear tokens only when the bearer layer already signed out (or when no refresh was possible). One option is a distinct `ApiError`/exception for "refresh unavailable" produced when `refreshTokens` returns null because of `network`, mapped in `loadProfile()` to `SessionState.Failed(CODE_NETWORK)` without `clearTokens()`:
```kotlin
is ApiError.Unauthorized -> if (result.error.code == REFRESH_UNAVAILABLE) {
    mutableState.value = SessionState.Failed(CODE_NETWORK)   // keep tokens, retry needs no browser
} else rejectSession(CODE_UNAUTHORIZED)
```
Add an integration test with a MockEngine API returning 401 and a refresh returning `Failed("network")` through `SessionViewModel`, asserting the store still holds the tokens.

### WR-03: Leaving the scanner screen resets state to `Scanning` regardless of camera permission

**File:** `composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/scanner/ScannerTestScreen.kt:75-76` with `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/scanner/ScannerTestViewModel.kt:57-59`
**Issue:** `DisposableEffect(viewModel) { onDispose { viewModel.clear() } }` calls `clear()`, which unconditionally sets `ScannerTestState.Scanning()`. The view model is obtained with `koinViewModel()` from the activity scope in `ShopperApp`, so it outlives the screen. Scenario: the user denies the camera, the state becomes `NeedsPermission`, the user taps Back (dispose, so `clear()`), and later reopens the screen. The first composition now sees `Scanning`, and `ScanningContent` mounts `scanner.Preview` (the KScan camera view) before the `LaunchedEffect(permission.granted)` has run `onPermission(false)`. The KScanQrScanner doc states that KScan does not request or check the permission, so the preview is mounted without it for at least one frame. The same reset also discards a legitimately held `Result` on every configuration change (rotation disposes and recomposes the screen), and `clear()` doubles as the user-facing "Clear" action, which conflates two intents.
**Fix:** Make the dispose path forget the payload without changing the permission-driven phase, and derive the initial state from the permission:
```kotlin
// ScannerTestViewModel
fun forgetPayload() = mutableState.update { if (it is ScannerTestState.Result) ScannerTestState.Scanning() else it }
// ScannerTestScreen
DisposableEffect(viewModel) { onDispose { viewModel.reset() } }   // reset() -> Idle, so the permission effect decides
```
Also render `Preview` only when `permission.granted` is true in addition to the state check. Add a view-model test for "clear on dispose while permission is denied".

## Info

### IN-01: Failure codes are string literals duplicated across four files and coupled by value

**File:** `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/BearerAuth.kt:15,59`, `.../auth/OidcAuthClient.kt:148-151`, `.../session/SessionViewModel.kt:169-174`, `.../uimodel/SessionUiModel.kt:107-111`
**Issue:** `REFRESH_FAILED_NETWORK = "network"` (BearerAuth) must equal `OidcAuthClient.CODE_NETWORK` (private) for the "keep the session on network failure" rule to work, and the UI mapping switches on the literals `"network"`, `"unauthorized"`, `"forbidden"`, `"malformed"` that SessionViewModel defines privately. A rename or typo in one place silently changes behaviour (BearerAuth would sign the user out on every network blip) and no test links them.
**Fix:** Define the codes once (for example `object FailureCode` or an enum in `auth`/`session`) and reference it from all four places; add a test asserting `OidcAuthClient` network failures produce `FailureCode.NETWORK`.

### IN-02: Release builds enable neither shrinking nor any check that the issuer and API URL are https

**File:** `androidApp-customer/build.gradle.kts:28-65`, `androidApp-shopper/build.gradle.kts:28-65`
**Issue:** There is no `buildTypes { release { ... } }` block, so release APKs are not minified or obfuscated (AGP default `isMinifyEnabled = false`). The release providers also only check that `OIDC_ISSUER` and `API_BASE_URL` are set, not that they are `https://`. The platform default cleartext block and the debug-only `network_security_config` mean an `http://` release URL fails at runtime rather than leaking, so this is hardening, not an open hole. The BuildConfig value is also interpolated into a Java string literal without escaping.
**Fix:** Enable R8 for release (with kotlinx.serialization/Ktor keep rules verified on a release build) and validate the release values:
```kotlin
issuer.map { require(it.startsWith("https://")) { "OIDC_ISSUER must be https for release" }; BuildConfigField(...) }
```

### IN-03: Android store discards the token file on any `GeneralSecurityException`, including transient Keystore errors

**File:** `shared/src/androidMain/kotlin/pl/piomin/services/myaward/shared/auth/AndroidSecureTokenStore.kt:43-58`
**Issue:** `load()` treats every `GeneralSecurityException`/`IOException` as an unreadable file and calls `discard()`, which deletes it. A genuinely lost or invalidated key warrants that, but a transient Keystore failure (service busy, device mid-boot) also forces a full browser sign-in. It is a robustness trade-off the class documents ("reads as no tokens and is deleted"), but it is broader than needed. Separately, `java.security.ProviderException` (a `RuntimeException` thrown by some Keystore failures) is not in the catch list; callers (`SessionViewModel.guarded`) do catch it as `Failed("unknown")`, so it is not a crash.
**Fix:** Delete only for failures that are permanent (`KeyPermanentlyInvalidatedException`, `UnrecoverableKeyException`, `AEADBadTagException`, parse failure) and rethrow or return null without deleting for others, and add `ProviderException` handling.

### IN-04: iOS Keychain store replaces the item with delete-then-add, uses `!!`, and the item survives reinstall

**File:** `shared/src/iosMain/kotlin/pl/piomin/services/myaward/shared/auth/IosKeychainTokenStore.kt:69-81,135-138`
**Issue:** `save()` deletes the existing item before `SecItemAdd`; if the add fails the previously valid tokens are already gone (an `errSecDuplicateItem`-safe approach is `SecItemUpdate`, falling back to add). `NSData.toByteArray()` uses `bytes!!`, which `kmp-conventions` forbids (it is guarded by the `count == 0` check, so it cannot currently throw). Keychain items persist across an app delete and reinstall on iOS, so a reinstall can restore a previous user's refresh token into a fresh install. (iOS code is compile-only, so this is based on reading, not execution.)
**Fix:** Use `SecItemUpdate` first; replace `!!` with `requireNotNull(bytes) { "NSData has length but no bytes" }`; on first launch, clear the item when an `NSUserDefaults` "installed" flag is absent.

### IN-05: No back handling for the scanner test screen, and the scanner copy loses the explanation of a permanent denial

**File:** `composeApp-shopper/src/commonMain/kotlin/pl/piomin/services/myaward/shopper/ShopperApp.kt:33-44`, `composeApp-shopper/src/androidMain/kotlin/pl/piomin/services/myaward/shopper/scanner/CameraPermission.android.kt:40-41`
**Issue:** `scannerOpen` is plain Compose state with no `BackHandler`, so the system Back gesture on the scanner test screen leaves the whole app instead of returning to the profile screen. After a permanent denial, `launcher.launch(CAMERA)` does nothing visible; the only guidance is the sentence in the explanation text and there is no action that opens system settings. Low impact: the screen is throwaway (D-03).
**Fix:** Wrap the scanner branch in a platform back handler that sets `scannerOpen = false`; optionally add an "Open settings" action on Android.

### IN-06: String parity test does not cover the Shopper catalog

**File:** `shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/ui/StringsParityTest.kt:16`
**Issue:** The test reads only `src/commonMain/composeResources` of `:shared`. `composeApp-shopper/src/commonMain/composeResources/values{,-bs}/strings.xml` (13 strings, same placeholder rules) and the Android app `strings.xml` files have no parity check, so a missing or blank Bosnian key there would reach a device unnoticed. (The two shopper catalogs currently match key for key.)
**Fix:** Parameterise the test over the resource directories (`../composeApp-shopper/src/commonMain/composeResources`, plus the androidApp `res` directories).

---

_Reviewed: 2026-12-12_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
