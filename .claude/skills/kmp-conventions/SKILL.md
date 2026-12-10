---
name: kmp-conventions
description: KOTLIN MULTIPLATFORM CLIENTS ONLY - conventions and mandatory rules for the Kotlin Multiplatform mobile apps (Android, iOS) with Compose Multiplatform - Gradle version catalog, module layout, Ktor client, kotlinx.serialization, coroutines/Flow, Koin, state holders, navigation, secure auth storage, expect/actual. Use for any *.kt, *.kts, libs.versions.toml, shared/, composeApp/, androidApp/ or iosApp/ work. Not for the Spring Boot backend or the web SPA.
metadata:
  version: "1.0.0"
  domain: mobile
  role: guide
  scope: conventions
---

# Kotlin Multiplatform Conventions

Rules for the mobile clients (Android and iOS) built with Kotlin Multiplatform and Compose Multiplatform. The backend is governed by `spring-conventions`, the web SPA by `web-spa-conventions`, the contract by `api-contract-sync`. The project `CLAUDE.md` and existing code win over this file; deviate only with a documented reason.

## Environment Reality

- iOS targets (`iosArm64`, `iosSimulatorArm64`, `iosX64`) compile and test only on macOS with Xcode. On Windows and Linux, Gradle skips them; do not claim iOS verified from such a machine. Verify shared code with the JVM/Android target locally; iOS is verified in CI on a macOS runner.
- Use the Gradle wrapper (`./gradlew`), JDK 21 for the build, and the Kotlin, Compose Multiplatform and AGP versions that the version catalog pins; never bump them as a side effect of an unrelated task.

## Project Layout

```
<repo>/
├── gradle/libs.versions.toml     # single version catalog, all versions here
├── settings.gradle.kts
├── shared/                       # KMP library: commonMain, androidMain, iosMain, commonTest
│   └── (or split) :shared:api, :shared:domain, :shared:data, :shared:ui
├── composeApp/                   # Compose Multiplatform UI (if not inside shared)
├── androidApp/                   # Android application module (entry point, manifest, signing)
└── iosApp/                       # Xcode project (SwiftUI host calling the Compose entry point)
```

- **This product uses two apps over one `shared/` module:** `composeApp-customer` and `composeApp-shopper` (Compose UI, thin), each with its own `androidApp-customer` / `androidApp-shopper` application module and `iosApp-customer` / `iosApp-shopper` Xcode project. The generated API client, auth and the `QrScanner` wrapper live in `shared/`; the single `composeApp/`, `androidApp/`, `iosApp/` of the tree above are read as the pair of modules per app.
- Business logic in `commonMain`. Platform code only where an API truly differs, behind an interface, with the implementation in `androidMain` / `iosMain`.
- Prefer **interfaces + dependency injection** over `expect`/`actual`. Use `expect`/`actual` only for small, stable platform primitives (platform name, secure-storage driver, file path), never for features or UI.
- One feature = one package (`feature/orders/`) with `ui/` (composables), `presentation/` (state holder), `domain/` (use cases, models), `data/` (repository, mappers). Dependencies point inward: ui → presentation → domain ← data.
- No Android or iOS framework class in `commonMain`. No `java.*` in `commonMain` (use `kotlinx-datetime`, `okio`, Kotlin stdlib).

## Mandatory Rules

- **Version catalog:** every dependency and plugin version in `gradle/libs.versions.toml`; no versions in module build files, no `+`/dynamic versions.
- **Kotlin style:** official Kotlin code style; `val` over `var`; immutable data classes; explicit visibility (`internal` by default for module-private API, `explicitApi()` in library modules); no `!!` (use `requireNotNull` with a message or safe handling); no `lateinit` for injected state.
- **Coroutines:** structured concurrency only. No `GlobalScope`. Inject dispatchers (`CoroutineDispatcher` parameter), never hardcode `Dispatchers.IO` in testable code (`Dispatchers.IO` is unavailable in common code on some targets: use `Dispatchers.Default` or an injected dispatcher). Expose `Flow`/`StateFlow`, collect with lifecycle awareness (`collectAsStateWithLifecycle` on Android; Compose's lifecycle-aware collection in common UI). Never swallow `CancellationException`.
- **Networking:** Ktor client with `ContentNegotiation` + `kotlinx.serialization`, engines `OkHttp` (Android) and `Darwin` (iOS), timeouts set, `HttpResponseValidator` mapping Problem Details to a typed `ApiError`. Request/response logging off in release.
- **Serialization:** `kotlinx.serialization` only (no Gson/Moshi/Jackson in shared code); `@Serializable` DTOs generated from the contract live in the API module and are mapped to domain models; the UI never sees a DTO.
- **Dependency injection:** Koin (or the project's chosen DI, recorded in `CLAUDE.md`); constructor injection; modules declared per layer; no service locator calls inside composables except through the provided `koinViewModel`/equivalent entry.
- **State:** unidirectional data flow. A state holder (`ViewModel` from `androidx.lifecycle` multiplatform) exposes one immutable `UiState` (a data class or sealed interface) via `StateFlow` and accepts `UiEvent`/intent functions; composables are stateless, receive state and lambdas, and are previewable. One-off effects (navigation, snackbars) go through an effect channel or state-consumed flags, not mutable globals.
- **Compose:** hoist state; no business logic or I/O in composables; stable/immutable parameters (`@Immutable`/`@Stable` only where the compiler cannot infer); `remember`/`derivedStateOf` for derived values; `key` in lazy lists; `Modifier` as the first optional parameter; Material 3 theming from one `AppTheme`, no hardcoded colors, dimensions or strings in composables.
- **Resources and i18n:** strings, images, fonts via Compose Multiplatform resources; all user-visible text localizable (`en` default, add locales as the project requires, e.g. `pl`); no string concatenation for sentences.
- **Navigation:** one navigation graph with typed routes (serializable route classes); deep links declared once and validated.
- **Persistence/offline (when needed):** SQLDelight or Room KMP behind a repository; the repository is the single source of truth, UI observes `Flow`; migrations versioned and tested.
- **Auth:** Authorization Code + PKCE through the system browser (AppAuth-based or equivalent) against the `<realm>-mobile` client; access/refresh tokens only in platform secure storage via an `expect`/interface `TokenStore`; one Ktor `Auth` plugin handles bearer + single refresh + sign-out on failure. Details in `api-contract-sync` and `security-engineer`.
- **Errors:** repository methods return a sealed `Result`-style type (`Success`, `Failure(ApiError)`), mapped to localized messages by `code` (never the server `detail` text); network, 401, 403, 404, 409, 5xx are distinct, handled cases.
- **Logging:** a small `Logger` abstraction (e.g. Napier or Kermit) with release no-ops; never log tokens, PII or full bodies.
- **Tests:** unit tests in `commonTest` with `kotlin.test`; both positive and negative cases (see `kmp-testing-patterns`).
- **Versioning:** app `versionName` follows the product's semantic version; `versionCode`/build number increments in CI only.

## Build Commands

```
./gradlew :shared:allTests                 # runs the targets available on this OS
./gradlew :shared:jvmTest                  # fast local run when a JVM target exists
./gradlew :androidApp:assembleDebug testDebugUnitTest lint
./gradlew :shared:iosSimulatorArm64Test    # macOS only (CI on Windows/Linux dev machines)
```

State which of these ran and which could not (iOS on Windows) in every completion report.

## Anti-Patterns

- Logic in composables; `mutableStateOf` in a repository; `GlobalScope.launch`; `runBlocking` on the main thread
- Platform checks (`if (isAndroid)`) in common code instead of an injected interface
- Hand-edited generated API code; DTOs leaking into UI; one giant `shared` module with no layering
- Hardcoded base URLs, realms, or client IDs; tokens in `Settings`/SharedPreferences/UserDefaults
- Disabling a failing iOS or lint check to get a green build
