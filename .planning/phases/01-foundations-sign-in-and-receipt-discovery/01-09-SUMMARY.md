---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 09
subsystem: mobile-shared
tags: [kotlin-multiplatform, kmp-oidc, pkce, session, ktor-auth, koin, secure-storage]
status: complete

requires:
  - phase: 01-foundations-sign-in-and-receipt-discovery
    provides: ":shared" module, RoleGate, AuthClient/TokenStore interfaces, ApiClientFactory.configure hook, MeRepository (plan 01-06)
provides:
  - kmp-oidc 0.18.4 verified against Kotlin 2.4.21 and Ktor 3.6.2 (spike verdict: keep, AppAuth fallback not needed)
  - SessionViewModel state machine (SignedOut, SigningIn, SignedIn, Refused, Failed) with the app-side role gate and the profile load from GET /api/me
  - OidcAuthClient (PKCE S256, system browser, refresh, end-session) behind the AuthClient interface
  - installBearerAuth: Ktor bearer plugin with one refresh and one retry, sign-out on definitive refresh failure
  - TokensJson, AndroidSecureTokenStore (Keystore AES-GCM), IosKeychainTokenStore
  - sharedModule (Koin) wiring HttpClient, MeApi, MeRepository, RoleGate, SessionViewModel
affects: [01-10, 01-11, 01-12, 01-15]

actuals:
  tokens: 26300
  tasks: 2
  commits: 2
plan_head_before: f85cb033d6d778d12e8dae5663f326991b077abc
plan_head_after: b6b2ac84e336a105422c934f0c3f2f777c81e700

tech-stack:
  added: [kmp-oidc 0.18.4 (oidc-appsupport, oidc-ktor), Ktor client auth 3.6.2, Koin 4.2.2 (core, core-viewmodel), AndroidX lifecycle-viewmodel 2.11.0, Kermit 2.2.0, Turbine 1.2.1]
  patterns:
    - "Session logic is a ViewModel built on an injected CoroutineScope(SupervisorJob + dispatcher), tested with StandardTestDispatcher and Turbine on the JVM"
    - "Tokens are read from the TokenStore on every request (Ktor cacheTokens=false), so a sign-out is effective at once"
    - "A token is saved only after the role gate admitted it; wrong-role sign-ins leave nothing in storage and end the identity-provider session"
    - "Failures are stable machine codes (network, invalid_response, access_denied, unknown, unauthorized, forbidden, malformed, server), never provider or server text"

key-files:
  created:
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/AuthConfig.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClient.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/TokensJson.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/BearerAuth.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionState.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModel.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/di/SharedModule.kt
    - shared/src/androidMain/kotlin/pl/piomin/services/myaward/shared/auth/AndroidSecureTokenStore.kt
    - shared/src/iosMain/kotlin/pl/piomin/services/myaward/shared/auth/IosKeychainTokenStore.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModelTest.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/api/BearerAuthTest.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/auth/TokensJsonTest.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClientTest.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/di/SharedModuleTest.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/fakes/FakeMeRepository.kt
    - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/auth/OidcSpikeTest.kt
  modified:
    - gradle/libs.versions.toml
    - shared/build.gradle.kts
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/Tokens.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/RoleGate.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/MeRepository.kt
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/api/MeRepositoryTest.kt

key-decisions:
  - "kmp-oidc 0.18.4 is kept (D-16): it compiles and loads on Kotlin 2.4.21 and Ktor 3.6.2, so the AppAuth fallback was not implemented"
  - "Bearer tokens are not cached by the Ktor provider (cacheTokens=false): the TokenStore is the single source, so sign-out cannot leave a stale token in the client"
  - "A refresh that failed only on the network (or a 5xx from the provider) keeps the session; only a rejected or missing refresh token signs the user out"
  - "OidcAuthClient keeps the id token of the current session in memory for id_token_hint, because the session layer clears the store before ending the provider session and a refused sign-in never reaches the store"
  - "The Android token store is Keystore AES-GCM plus a no-backup file instead of DataStore: no extra dependency, and the ciphertext is the only thing written"
  - "Android compileSdk is 37.1 (Compose Multiplatform 1.13.0 AARs require it)"

requirements-completed: [AUTH-01]

duration: about 70 minutes of active work (start time was not recorded, so this is an estimate)
completed: 2026-12-12
---

# Phase 1 Plan 09: Sign-in session, OIDC client, secure token stores and bearer client Summary

kmp-oidc 0.18.4 verified and kept; a tested sign-in state machine (role gate, profile from the contract client), a PKCE OIDC client, Keystore and Keychain token stores and a one-refresh bearer client, all in `:shared`, at 83.6 percent line coverage.

## Tasks

| Task | Name | Commit |
|------|------|--------|
| 1 | Tracer: kmp-oidc spike, then sign-in state machine on fakes to a profile from the contract client | fd4a8c0 |
| 2 | Real OIDC client, secure token stores, refreshing bearer client and Koin wiring | b6b2ac8 |

## D-16 spike result: kmp-oidc 0.18.4 on Kotlin 2.4.21 and Ktor 3.6.2

Verdict: KEEP kmp-oidc. The AppAuth fallback was not needed and was not implemented.

Evidence (all run on this Windows machine, JDK 25 running Gradle 9.9.3, AGP 9.5.3):
- `oidc-appsupport` and `oidc-ktor` 0.18.4 plus `ktor-client-auth` 3.6.2 added to commonMain.
- `:shared:compileKotlinJvm`, `:shared:compileAndroidMain`: PASS.
- `:shared:compileCommonMainKotlinMetadata`: PASS.
- `:shared:compileKotlinIosSimulatorArm64` (klib compile only, includes the kmp-oidc iOS klibs): PASS.
- `OidcSpikeTest` (JVM) builds an `OpenIdConnectClient` with a discovery URI, S256 and a redirect URI: PASS, so the library classes load at runtime on the JVM.
- The published POM of 0.18.4 names kotlin-stdlib 2.3.0; Gradle resolves it to 2.4.21 and nothing needed forcing.
- The Maven module metadata of `oidc-appsupport`, `oidc-ktor` and `oidc-core` publishes android, jvm and iOS variants, so all targets of `:shared` resolve.
- `OidcAuthClientTest` additionally drives the real `DefaultOpenIdConnectClient` (discovery, token endpoint, refresh grant) through a Ktor `MockEngine`: 13 tests PASS.
- Context7 (MCP and `ctx7` CLI) was not available in this session. The API of 0.18.4 was read from the published `-sources.jar` files of `oidc-core`, `oidc-appsupport` and `oidc-ktor`, and the Ktor 3.6.2 auth plugin from its sources jar.

Not verified by the spike: the real browser round trip on a device (Custom Tabs on Android, `ASWebAuthenticationSession` on iOS), the Android and iOS platform `CodeAuthFlowFactory` classes (supplied by plans 01-10 and 01-11), and the Android end-session flow's behavior when the user closes the tab (the library throws `AuthenticationCancelled`, which `OidcAuthClient` maps to `Cancelled` and which the end-session path ignores; this mapping is covered by tests with a fake flow, not by a device).

## Verification results

| Check | Result |
|-------|--------|
| `./gradlew :shared:jvmTest :shared:assemble :shared:koverVerify` | PASS (final run after the last code change) |
| Tests | 107 JVM tests, 0 failures, 0 skipped: SessionViewModelTest 22, MeRepositoryTest 17, ClaimParserTest 19, OidcAuthClientTest 13, BearerAuthTest 11, RoleGateTest 9, TokensJsonTest 9, FakesTest 4, SharedModuleTest 2, OidcSpikeTest 1 |
| Kover line coverage (`koverLog`, generated package excluded) | 83.6158 percent, bound 70; no new exclusion |
| `:shared:assemble` | PASS: includes the Android library (AAR metadata check, art profile), iOS klibs for iosArm64 and iosSimulatorArm64 and `compileTestKotlinIos*` |
| `:shared:compileAndroidMain` with `AndroidSecureTokenStore` | PASS (compiled; not run) |
| iOS: `IosKeychainTokenStore` | compiled as a klib for iosSimulatorArm64 and iosArm64 (type-checked against the Security and Foundation platform libraries). NOT RUN: not linked, not executed, no Keychain call was ever made. The macOS CI job is the check. |
| Android token store behavior (Keystore key creation, encrypt/decrypt round trip, unreadable-file recovery) | NOT RUN: the Android Keystore does not exist on the JVM and no device or emulator test was run. Verified only by compilation and review. |
| Real browser sign-in round trip against Keycloak on a device or emulator | NOT RUN (belongs to plan 01-10 and the UAT in plan 01-12) |
| iOS tests (`iosSimulatorArm64Test`), Xcode builds | NOT RUN (macOS only) |
| `grep -rn "SharedPreferences\|getSharedPreferences\|UserDefaults" shared/src` | no matches (guard verified live on a scratch file containing the pattern) |
| `grep -rniE "println\|Log\.(d\|i\|v\|w\|e)\(" shared/src/commonMain shared/src/androidMain shared/src/iosMain` | no matches (guard verified live) |
| `grep -rn "localhost\|10.0.2.2" shared/src/commonMain` | no matches (guard verified live) |
| `grep -rn "Dispatchers.IO\|GlobalScope\|!!" shared/src/commonMain` | no matches |
| `AuthConfig` defaults | none for `issuer` or `clientId`; `grep -c 'version = "' shared/build.gradle.kts` is 0 |

## Behavior delivered against the plan truths

- A wrong-role or unreadable token ends in `Refused`, with the store empty, the profile never loaded and exactly one `authClient.signOut()` (four cases tested: shopper token on the customer gate, customer token on the shopper gate, a token with no role, an unreadable token). A cancelled browser gives `SignedOut`; a failed sign-in gives `Failed(code)`.
- After the gate the profile comes from `GET /api/me`; 401 and 403 clear the store and give `Failed("unauthorized")` / `Failed("forbidden")`; network, malformed and server errors give stable codes, and network and server failures keep the tokens so a retry needs no browser. A test with a token `name` claim that differs from the server name proves the displayed name is the server's.
- `restore()` goes through the same gate without opening the browser; stored wrong-role or unreadable tokens are cleared and give `SignedOut`; no stored tokens give `SignedOut`.
- `signOut()` clears the store first, then ends the provider session; a throwing remote sign-out or a throwing store clear does not stop the local sign-out.
- Bearer plugin: the stored token is sent to the API origin only; a 401 refreshes once and retries once and saves the new tokens; a rejected, cancelled, missing or throwing refresh clears the store and calls `onSignedOut` once; a refresh that failed on the network leaves the session alone; a second 401 after a successful refresh surfaces `Unauthorized` without another refresh; no stored tokens means no header and no refresh. All asserted in `BearerAuthTest`.
- No hard-coded issuer, client id, redirect or host in `shared/`; `AuthConfig` and `apiBaseUrl` come from the app.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking] `MeRepository` was a final class and could not be faked**
- **Found during:** Task 1 (FakeMeRepository for SessionViewModelTest)
- **Issue:** the plan wants the view model tested on a scripted fake, but `MeRepository` (plan 01-06) was a concrete class built over the generated `MeApi`.
- **Fix:** extracted `interface MeRepository { suspend fun me(): ApiResult<Me> }` and renamed the implementation to `ApiMeRepository`; the one constructor call in `MeRepositoryTest` was updated. Behavior unchanged, all 17 repository tests still pass.
- **Files modified (outside the plan list):** `api/MeRepository.kt`, `commonTest/.../api/MeRepositoryTest.kt`
- **Commit:** fd4a8c0

**2. [Rule 3 - Blocking] `RoleGate.required` was private**
- **Found during:** Task 1
- **Issue:** `Refused(required, actual)` needs the required role also for an unreadable token, where `GateDecision.Unreadable` carries none.
- **Fix:** `RoleGate(val required: Role)` (one word). **File (outside the plan list):** `auth/RoleGate.kt`. **Commit:** fd4a8c0

**3. [Rule 3 - Blocking] `:shared:assemble` failed on the Android library**
- **Found during:** Task 1 verify (plan 01-06 never ran `assemble`)
- **Issue 1:** `checkAndroidMainAarMetadata` rejected compileSdk 37.0: the Compose Multiplatform 1.13.0 Android artifacts require compileSdk 37.1.
- **Fix 1:** `compileSdk { version = release(37) { minorApiLevel = 1 } }` in `shared/build.gradle.kts`. AGP downloaded the platform `android-37.1` into `ANDROID_HOME` on first use (the SDK license was already accepted; no `cmdline-tools` are installed, so this happened through AGP's automatic SDK download). This changes the developer machine's Android SDK by one platform package; CI runners need the same (AGP downloads it there too when the license is accepted).
- **Issue 2:** Gradle rejected `prepareAndroidMainArtProfile` for reading the generated source directory without a declared dependency.
- **Fix 2:** the ArtProfile tasks now `dependsOn(openApiGenerate)` in `shared/build.gradle.kts`.
- **Commit:** fd4a8c0

**4. [Rule 1 - Bug, caught by tests] Bearer plugin never sent the token**
- **Found during:** Task 2, first run of `BearerAuthTest` (9 of 11 failed)
- **Issue:** `sendWithoutRequest` compared `request.url.port` of the `URLBuilder` with the parsed API port; the builder's port does not default like `Url.port`, so the host check was always false and no header was sent.
- **Fix:** compare `request.url.build()`'s host and port. All 11 tests pass; a test asserts the token is not sent to another host.
- **Commit:** b6b2ac8

### Plan-text deviations (recorded as requested)

- **Android token store is not kmp-oidc's `AndroidSettingsTokenStore` or DataStore.** The plan allowed either; it uses `java.security` and the Android Keystore directly (AES-256-GCM, 12-byte IV prefix, `AtomicFile` in `noBackupFilesDir`). Reason: no extra dependency and the on-disk bytes are ciphertext only. An undecryptable file is deleted and read as "no tokens". Not exercised on a device (see above).
- **`Tokens` gained `refreshToken: String? = null`.** Plan 01-06 defined `Tokens` without it, but the plan says refresh uses "the stored refresh token". Defaulted last parameter, so existing code and `toString` output are unchanged.
- **Bearer refresh keeps the session on a pure network failure.** The plan says a failing refresh clears the session; a failure whose code is `network` (also a 5xx from the provider) does not, because the refresh token may still be valid. A rejected (`invalid_grant`, `access_denied`, ...), missing, cancelled or throwing refresh does clear it, as the plan says. Tested both ways.
- **`oidc-ktor` is on the classpath but its API is not used.** The bearer plugin is the Ktor `Auth` plugin with the app's own `TokenStore`/`AuthClient` (so no second token store exists). The artifact is pinned because the plan lists it; it can be dropped later without touching code.
- **Koin `koin-compose` and `koin-compose-viewmodel` are in the catalog but not yet used** (needed by the two apps in plans 01-10 and 01-11). `shared` uses `koin-core` and `koin-core-viewmodel`.
- **Kermit is provided as a `Logger` with no writers unless `enableLogging` is true; nothing in `shared/` logs.** The Kermit dependency therefore exists for the apps; no token or claim is logged anywhere.
- **The refresh path of the id token for `id_token_hint`:** after an app restart the store has already been cleared when `signOut()` reaches the provider, so the end-session request carries no `id_token_hint` and Keycloak shows its logout confirmation page. Within one app session the hint is sent. Not changed because the plan fixes the order "clear the store, then end the session".
- **TDD ordering:** the plan marks Task 2 `tdd="true"`. Tests and code were written in the same pass and committed together; there is no separate failing-test commit. The first run of the tests did fail on a real bug (deviation 4), and the negative tests (refresh failures, other host, no tokens) were written alongside the positive ones.

### File-budget deviations

- Task 1 budget: 7 paths in `<files>`; 11 committed. The 4 extra paths are `MeRepository.kt`, `MeRepositoryTest.kt`, `RoleGate.kt` (deviations 1 and 2) and `shared/src/jvmTest/.../OidcSpikeTest.kt` (the D-16 "a trivial `OpenIdConnectClient` construction in a JVM test" evidence, kept as a regression guard for the library load).
- Task 2 budget: 10 paths in `<files>`; 12 committed. The 2 extras are `OidcAuthClientTest.kt` (drives the real library client against a mock engine, which is what brings `OidcAuthClient` under test) and `SharedModuleTest.kt` (proves the Koin graph resolves). `gradle/libs.versions.toml` was edited in both tasks (listed in Task 1 only).

**Total deviations:** 4 auto-fixed (3 blocking, 1 bug) plus the plan-text and file-budget notes above. **Impact:** none on the plan's goals; deviation 3 changes the required Android platform to 37.1 for every module that applies AGP with Compose 1.13.0 (plans 01-10 and 01-11 will need the same compileSdk).

## Known Stubs

None. `AndroidSecureTokenStore` and `IosKeychainTokenStore` are real implementations, not stubs; the two platform `CodeAuthFlowFactory` instances are intentionally supplied by each app (plans 01-10 and 01-11).

## Threat surface

- T-01-34 (redirect interception): PKCE S256 and `state`/`nonce` are the library's defaults (`codeChallengeMethod = S256` is set explicitly and asserted to build in the spike); the redirect is the exact custom-scheme URI registered for each client in plan 01-05. Not exercised on a device.
- T-01-35 (token persistence and logging): tokens only through the two secure stores; `Tokens.toString` redacts all fields (tested, including the refresh token); both store classes print only their class name; the grep gates for plain preferences and log calls are clean; `TokensJsonTest` covers every parse failure.
- T-01-36 (refresh loop): `BearerAuthTest` asserts exactly one refresh and no loop for a second 401, a failed refresh and a throwing refresh.
- T-01-37 (wrong role keeps tokens): tokens are saved only after the gate; refusal clears and ends the provider session; `restore()` re-checks; four refusal cases and four restore cases tested.
- T-01-SC (supply chain): all new artifacts pinned in the catalog from Maven Central or Google Maven; kmp-oidc compiled and loaded in the spike before use. Gradle dependency verification metadata is not enabled, so the artifacts were not hash-verified beyond version pinning.
- No new network endpoint or contract change.

## Notes for downstream plans

- Plans 01-10 and 01-11 supply the `CodeAuthFlowFactory` (Android: `AndroidCodeAuthFlowFactory` registered with the activity; iOS: `IosCodeAuthFlowFactory`) and a `TokenStore` (`AndroidSecureTokenStore(context)`, `IosKeychainTokenStore(service)`) in their own Koin module, then load `sharedModule(config, apiBaseUrl, enableLogging = <debug flag>, onSignedOut = { ... })`.
- The apps need compileSdk 37.1 (Compose 1.13.0). The Android manifest placeholder for the redirect scheme is `oidcRedirectScheme` per the kmp-oidc docs (research Pattern 6).
- The issuer must be identical for the device and the API (research Pitfall 4); `AuthConfig.issuer` is the single value.
- `:shared` Android host tests are still not enabled (`withHostTest {}`); the Kover figure measures the JVM target only.

## Self-Check: PASSED

Commits fd4a8c0 and b6b2ac8 are ancestors of HEAD; every file listed under key-files exists; `./gradlew :shared:jvmTest :shared:assemble :shared:koverVerify` was green on the final tree with 107 tests and 83.6 percent coverage.
