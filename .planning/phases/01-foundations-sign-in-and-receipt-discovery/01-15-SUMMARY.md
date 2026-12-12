---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 15
subsystem: mobile-shared-ui
tags: [compose-multiplatform, material3, compose-resources, i18n, accessibility, kover]
status: complete

requires:
  - phase: 01-foundations-sign-in-and-receipt-discovery
    provides: "SessionViewModel, SessionState, RoleGate, Role, Me (plans 01-06 and 01-09)"
provides:
  - "ui.AppRoot(viewModel, role): the single composable both mobile apps host (sign-in, profile, refused, failure)"
  - "uimodel.SessionUiModel and UiMessage: pure state-to-screen mapping, unit-tested"
  - "auth.AppIdentity.CUSTOMER / SHOPPER: client id, redirect scheme, role once in shared/, checked against the realm file by a JVM test"
  - "English and Bosnian string catalogs with a parity test"
  - "ui.AppTheme with light and dark schemes and the only colour and size literals"
affects: [01-10, 01-11, 01-12]

actuals:
  tokens: 15000
  tasks: 2
  commits: 2
plan_head_before: 234be912dfee967119c7dbe4690152196cde851d
plan_head_after: 35ae356ffafb234637710ef368fabd979a155a94

tech-stack:
  added: [Compose Material 3 1.13.0, Compose resources (components-resources) 1.13.0, ui-tooling-preview 1.13.0, lifecycle-runtime-compose 2.11.0]
  patterns:
    - "Composables are stateless renderers of a SessionUiModel.Screen value; all mapping logic is in the pure uimodel package"
    - "UiMessage enum names string resources; the only UiMessage-to-Res mapping is one exhaustive when in ui/AppRoot.kt"
    - "Colour and size literals exist only in ui/AppTheme.kt (AppDimensions, light and dark schemes)"
    - "Catalog drift is caught by a JVM test that reads the XML sources; realm drift by a JVM test that reads deploy/keycloak/myaward-realm.json"

key-files:
  created:
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/AppIdentity.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/uimodel/SessionUiModel.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/AppTheme.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/AppRoot.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/SignInScreen.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/ProfileScreen.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/RefusedScreen.kt
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ui/Previews.kt
    - shared/src/commonMain/composeResources/values/strings.xml
    - shared/src/commonMain/composeResources/values-bs/strings.xml
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/uimodel/SessionUiModelTest.kt
    - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/ui/StringsParityTest.kt
    - shared/src/jvmTest/kotlin/pl/piomin/services/myaward/shared/auth/AppIdentityRealmTest.kt
  modified:
    - gradle/libs.versions.toml
    - shared/build.gradle.kts

key-decisions:
  - "Retry on the failure screen calls SessionViewModel.restore(), not signIn(): a stored session is picked up without the browser, and with none stored the user lands on the sign-in screen"
  - "Failure codes the session layer emits without a dedicated message (server, access_denied, invalid_response) map to the generic message; only network, unauthorized, forbidden and malformed have their own"
  - "AppRoot restores a stored session only when the state is still SignedOut, keyed on the view model, so a rotation while signed in does not reload the profile"
  - "Preview annotation is androidx.compose.ui.tooling.preview.Preview from org.jetbrains.compose.ui:ui-tooling-preview; the components-ui-tooling-preview artifact named in the plan marks its annotation deprecated"

requirements-completed: [AUTH-01]

duration: 13 min
completed: 2026-12-12
---

# Phase 1 Plan 15: Shared mobile screens Summary

One `AppRoot` composable in `:shared` renders sign-in, profile (name, email, role), a refused-role screen and a localized failure screen for both mobile apps, driven by a pure `SessionUiModel` mapping, in English and Bosnian, with a realm-versus-app identity drift test and a catalog parity test.

## Tasks

| Task | Name | Commit |
|------|------|--------|
| 1 | Tracer: SessionState to sign-in and profile screens through the pure UI model | 1fbda01 |
| 2 | Refused and failure screens, Bosnian catalog, parity test, previews, coverage filters | 35ae356 |

Tracer gate: `<verify>` carries only the automated command and `human_verify_mode` is `end-of-phase`, so the tracer verify was re-run end to end (green) before expansion.

## Verification results

| Check | Result |
|-------|--------|
| Task 1 verify: `./gradlew --no-daemon :shared:jvmTest --tests "*SessionUiModelTest*" --tests "*AppIdentityRealmTest*" :shared:assemble` | PASS (run with `StringsParityTest` added to the filter) |
| Task 2 / plan verify: `./gradlew --no-daemon :shared:jvmTest :shared:assemble :shared:koverVerify` | PASS (final re-run after both commits, with `:shared:koverLog`) |
| JVM tests | 143 run, 0 failures, 0 skipped. New: SessionUiModelTest 18, AppIdentityRealmTest 10, StringsParityTest 8 |
| Kover line coverage (`koverLog`) | **85.9485 percent**, bound 70 |
| Kover filters | `koverXmlReport` lists packages auth, scanner, di, session, api, model, uimodel: the `ui` and `resources` packages are excluded, `uimodel` and `session` are measured |
| `:shared:assemble` | PASS: Android library (resources packaged), iosArm64 and iosSimulatorArm64 klibs, `compileTestKotlinIos*` |
| `grep -rn "TextField" shared/src/commonMain/kotlin` | no output. Guard mutation verified live: a scratch file containing the word made the grep print 1 line, and it was removed |
| `grep -rnE "Color\(0x\|[0-9]+\.dp"` over `ui/`, minus `AppTheme.kt` | no output: literals exist only in `AppTheme.kt` |
| Parity guard mutation | adding a key to `values-bs/strings.xml` only made `englishAndBosnianCatalogsAgree` fail; reverted (0 occurrences left) |
| Realm guard | `AppIdentityRealmTest` passes on the real realm and has 7 mutation cases (renamed client, other scheme, extra redirect URI, wrong role, extra role, confidential client, dead mutation) that each fail the same assertion |
| Screens rendered on a device or emulator | **NOT RUN.** No screen was rendered in this plan; the composables are checked only by compilation (JVM, Android, iOS klib) and by review. Rendering, TalkBack/VoiceOver behaviour, dark mode and large font scale are checked in plans 01-10 and 01-11 and the UAT |
| iOS tests and Xcode build | NOT RUN (macOS only). The iOS targets were compiled as klibs only |
| Compose previews | compiled, never opened in an IDE preview pane |

## Behavior delivered against the plan truths

- `AppRoot(viewModel, role)` collects the state with `collectAsStateWithLifecycle`, calls `restore()` once when the session is still signed out, and renders `SessionUiModel.from(state)`; buttons call `signIn`, `signOut`, `restore` (retry) and `signIn` (use another account).
- No text input exists in `shared/src/commonMain/kotlin`; the sign-in screen has a heading, one sentence and a button (disabled with a progress indicator while busy).
- Failure text is selected from the fixed set by exact code. Tests cover the four known codes, `unknown`, the codes the session layer also emits (`server`, `access_denied`, `invalid_response`), an empty and blank code, wrong-case codes and a server-like string with markup; each gives the generic message and the screen model holds a message key only, so nothing can be echoed.
- The refused screen names the audience of the app ("This app is for Customers") with the audience as a placeholder argument, lists the account's role labels in fixed order (none when the set is empty) and carries no profile data; the model type has only message keys.
- Accessibility: headings carry the heading semantic and take focus when a screen appears, error and failure text are polite live regions, buttons are at least 48dp high, text uses theme typography (sp), and colours come from one `AppTheme` with a light and a dark scheme. The colour pairs were chosen for contrast by reasoning, not measured with a tool.
- `AppIdentity.CUSTOMER` and `SHOPPER` hold client id, redirect scheme and role once; `redirectUri` is scheme plus `://oauth/callback`; the realm test asserts each client is public, has exactly that redirect URI and is scope-mapped to exactly that role.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking/avoidance] Preview dependency and import differ from the plan text**
- **Found during:** Task 2 (`:shared:compileKotlinJvm`)
- **Issue:** the plan names `components-ui-tooling-preview`. Its `org.jetbrains.compose.ui.tooling.preview.Preview` annotation is deprecated in 1.13.0 and produced warnings on every target; the common import `androidx.compose.ui.tooling.preview.Preview` did not resolve from it.
- **Fix:** the catalog entry `compose-ui-tooling-preview` points at `org.jetbrains.compose.ui:ui-tooling-preview` (same 1.13.0 version) and `Previews.kt` imports `androidx.compose.ui.tooling.preview.Preview`. Warning-free build.
- **Files modified:** `gradle/libs.versions.toml` (edited in both tasks; listed in Task 1 only)
- **Commit:** 35ae356

### Plan-text deviations (recorded as requested)

- **`StringsParityTest.kt` was created in Task 1, not Task 2.** Task 1's acceptance needs "every `UiMessage` has an English entry", which has to be a jvmTest reading the XML, so the file started with the English-coverage and blank-value tests; Task 2 added the Bosnian parity, placeholder-count and negative tests. For Task 2's red step, the parity and mapping tests were written first and the run failed to compile (missing `Failure`/`Refused` models and messages) before any implementation existed. A separate failing-test commit was not made.
- **Two extra audience keys and one extra app-name key** (`audience_administrators`, `audience_companies`, `app_name`) exist so the total mappings `UiMessage.audience(role)` and `appName(role)` cover all four roles without a crash or a wrong sentence. The apps use only the customer and shopper entries.
- **Audience strings are plain nouns in English ("Customers") and in the dative case in Bosnian ("kupcima")**, because each language uses them only inside `refused_message` ("This app is for %1$s." / "Ova aplikacija je namijenjena %1$s."). No sentence is concatenated in code.
- **`FailureScreen` lives in `SignInScreen.kt`** (the plan allowed "a failure screen or a state of `SignInScreen`" and listed no separate file). `SignIn(busy, error)` keeps its `error` field as the plan specifies, but the mapping now always passes `null`; failures are rendered by `FailureScreen`.
- **Task 2 `<files>` budget:** `gradle/libs.versions.toml` is outside the list (deviation 1). Task 1 `<files>` was matched exactly except that `StringsParityTest.kt` was added (above).
- **Kover:** the original exclusion comment now reads "Exclusion 1 of 3"; two exclusions were added, each with a comment above it, none for `uimodel` or `session`.
- **The Bosnian translations were written by the executor** and are not reviewed by a native speaker; formal address ("vi") is used throughout.

**Total deviations:** 1 auto-fixed (dependency artifact choice) plus the plan-text notes above. **Impact:** none on the plan goals.

## Known Stubs

None. `SignIn.error` is a real field rendered when non-null; the mapping currently never sets it (failures use `FailureScreen`). It is kept because the plan fixes the model shape; it is not a data stub.

## Threat surface

- T-01-38 (server text in the UI): mitigated and tested as above. The refused model has no personal data.
- T-01-39 (credential-capture lookalike): mitigated; grep gate for `TextField` is clean and verified against a deliberate violation.
- T-01-SC: Compose artifacts are pinned in the catalog at the existing Compose Multiplatform 1.13.0 and lifecycle 2.11.0 versions from Maven Central; no new publisher. Gradle dependency verification is not enabled.
- No new network endpoint, auth path or contract change.

## Notes for downstream plans

- Plans 01-10 and 01-11: host `AppRoot(viewModel, AppIdentity.CUSTOMER.role)` (or `SHOPPER`) inside the activity or `ComposeUIViewController`, and build `AuthConfig(clientId = identity.clientId, redirectUri = identity.redirectUri, requiredRole = identity.role, ...)` from `AppIdentity`. Android `applicationId` and the manifest redirect scheme must equal `identity.redirectScheme`.
- The Compose resources class is `pl.piomin.services.myaward.shared.resources.Res` (internal to `:shared`). Android resources are enabled on the KMP library target (`androidResources { enable = true }`).
- Any new string needs an entry in both catalogs and a `UiMessage` entry plus a `when` branch in `ui/AppRoot.kt`; the tests fail otherwise.
- Not verified here and needed from the apps: real rendering, system dark mode, font scale 200 percent, TalkBack and VoiceOver traversal, locale switch to `bs`.

## Self-Check: PASSED

- All 13 created files and 2 modified files exist on disk (checked by `git diff --numstat 234be91 HEAD`).
- Commits 1fbda01 and 35ae356 are on `gsd/phase-01-foundations-sign-in-and-receipt-discovery`; `git rev-list --count 234be91..HEAD` was 2 before this SUMMARY.
- Plan verification re-run green after the last code change.
