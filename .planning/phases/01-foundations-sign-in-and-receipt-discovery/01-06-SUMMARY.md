---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 06
subsystem: mobile-shared
tags: [kotlin-multiplatform, gradle, openapi-generator, ktor, kover, role-gate]
status: complete

requires:
  - phase: 01-foundations-sign-in-and-receipt-discovery
    provides: contract/openapi.json (plan 01-01), realm roles and token matrix (plan 01-05)
provides:
  - Gradle 9.9.3 wrapper with verified distribution checksum and one version catalog
  - ":shared" KMP module (jvm, android, iosArm64, iosSimulatorArm64) with a Kotlin client generated from the contract on every build
  - ApiClientFactory, ApiError, ApiResult, MeRepository (typed results for every server outcome)
  - Role, ClaimParser, RoleGate (app-side half of D-02)
  - AuthClient, TokenStore, QrScanner interfaces with test fakes
  - Kover 70 percent line-coverage gate on shared/
affects: [01-09, 01-10, 01-11, 01-12, 01-15]

actuals:
  tokens: 10600
  tasks: 2
  commits: 3
plan_head_before: 3c924088a276c3a4fbcc2d0628c48f2e09c5a0fa
plan_head_after: 5060aa7e367a7637e0bf048829f5b4e65351ea70

tech-stack:
  added: [Gradle 9.9.3, Kotlin 2.4.21, Compose Multiplatform 1.13.0, AGP 9.5.3, Ktor 3.6.2, kotlinx-serialization 1.11.0, kotlinx-coroutines 1.11.0, kotlinx-datetime 0.8.0, OpenAPI Generator 7.28.0, Kover 0.9.11]
  patterns:
    - "Generated client lives in build/generated/openapi, wired as a commonMain srcDir with builtBy openApiGenerate; never committed"
    - "Repository catches every failure into ApiResult; only CancellationException is rethrown"
    - "Token-bearing types redact toString; ApiError carries the stable code only"

key-files:
  created:
    - gradlew, gradlew.bat, gradle/wrapper/gradle-wrapper.jar, gradle/wrapper/gradle-wrapper.properties
    - gradle/libs.versions.toml, settings.gradle.kts, build.gradle.kts, gradle.properties
    - shared/build.gradle.kts
    - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/ (api, model, auth, scanner)
    - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/ (api, auth, fakes)
  modified: []

key-decisions:
  - "The OpenAPI 3.1 contract is used as is; the D-16 3.0.3 fallback was not needed and contract/ and backend/ are untouched"
  - "Gradle runs on the default JDK 25 with Kotlin and Android bytecode target JVM 17"
  - "explicitApi() is not enabled in :shared (deviation from kmp-conventions, generated sources cannot satisfy it)"
  - "Any transport failure other than the typed decode errors maps to ApiError.Network, so platform-specific engine exceptions (Darwin) cannot crash a caller"

requirements-completed: [FND-01]

duration: about 3 hours elapsed including a rate-limit pause
completed: 2026-12-12
---

# Phase 1 Plan 06: Gradle build and `:shared` Kotlin Multiplatform module Summary

Contract-generated Kotlin client (OpenAPI Generator 7.28.0, kotlin/multiplatform) behind a typed `MeRepository`, plus the claim parser, role gate and the `AuthClient`/`TokenStore`/`QrScanner` abstractions, gated at 70 percent Kover coverage (92.3 percent measured).

## Tasks

| Task | Name | Commit |
|------|------|--------|
| 1 | Tracer: contract to generated Kotlin client to MeRepository | eb663ef |
| 2 | Role model, claim parsing, role gate, auth and scanner interfaces, 70 percent gate | 408799a |
| fix | gradlew executable bit (HEAD stored 100644 after the first commit) | 5060aa7 |

## D-16 generator spike result

- OpenAPI Generator 7.28.0, `kotlin` generator, `library=multiplatform`, `dateLibrary=kotlinx-datetime`, accepted `contract/openapi.json` as OpenAPI 3.1.0 (it logs "OpenAPI 3.1 support is still in beta").
- Output: `MeApi` (`getMe()` returning a wrapper with `body()`), models `MeResponse`, `Problem`, `FieldError`, and the `infrastructure` and `auth` support classes. `MeResponse.subject/displayName/roles` are `@Required`, `email` is `String? = null`. Generated sources compile on jvm, android (`compileAndroidMain`) and as an iOS klib (`compileKotlinIosSimulatorArm64`, klib compile only), with Kotlin 2.4.21 and Ktor 3.6.2. Only warnings: seven "unnecessary safe call" in generated `ApiClient.kt`.
- Verdict: the 3.1 spec was used as is. The 3.0.3 fallback was NOT applied: `contract/openapi.json` and everything under `backend/` are unchanged in this plan's commits, and the backend build was therefore not re-run for this plan.

## Verification results

| Check | Result |
|-------|--------|
| `./gradlew :shared:jvmTest :shared:koverVerify` | PASS: 49 tests (MeRepositoryTest 17, ClaimParserTest 19, RoleGateTest 9, FakesTest 4), 0 failures, 0 skipped |
| Kover line coverage (generated package excluded) | 92.3 percent (96 of 104 lines); bound 70; the rule is live: with `minBound(99)` temporarily set koverVerify failed ("Rule violated: ... 92.307700 ... minimum is 99"), then restored to 70 |
| Single exclusion | only `pl.piomin.services.myaward.api.generated`, commented in `shared/build.gradle.kts` |
| `:shared:compileAndroidMain` | PASS (JDK 25 running Gradle, compileSdk 37, AGP 9.5.3) |
| `:shared:compileKotlinIosSimulatorArm64` | PASS as klib compile only |
| iOS linking, iOS tests (`iosSimulatorArm64Test`), Xcode builds | NOT RUN (needs macOS); left to the macOS CI job. Not claimed as verified |
| Android unit tests (`withHostTest`), lint, `assembleDebug` | NOT RUN: no Android host tests are enabled in `:shared` and no app module exists yet (plans 01-10, 01-11) |
| `grep -c 'version = "' shared/build.gradle.kts` | 0 |
| `git ls-files -- shared/build` | empty |
| `grep -rn "Dispatchers.IO\|GlobalScope\|!!" shared/src/commonMain` and `grep -rn "java\." shared/src/commonMain` | no matches |
| `git ls-tree HEAD gradlew` | 100755 (after fix commit 5060aa7) |

JDK choice: Gradle 9.9.3 with Kotlin 2.4.21 and AGP 9.5.3 ran on the default JDK 25.0.3 without issue; Kotlin and Android bytecode target is JVM 17. kmp-conventions says "JDK 21 for the build"; JDK 25 was used because it is the installed default, and the build works on it. CI should pin Temurin 21.

Android SDK: `ANDROID_HOME` has platforms android-36.1 and android-37.0 and build-tools 36.0.0, 36.1.0, 37.0.0; compileSdk 37 compiled without an AGP rejection.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 1 - Bug] gradlew committed without the executable bit**
- **Found during:** wrap-up check of Task 1 commit
- **Issue:** `git commit --only` re-read the working tree and stored mode 100644 although `git update-index --chmod=+x` had been run.
- **Fix:** staged the mode and committed it separately.
- **Commit:** 5060aa7 (touches only `gradlew`)

### File-budget deviations

- Task 1: 15 paths, within budget, none outside `<files>`; the D-16 fallback conditional file was not touched.
- Task 2: 18 paths against a budget of 16. The two extras: `shared/src/commonTest/.../fakes/FakesTest.kt` (new, tests the three fakes and token redaction, added so the fakes are exercised and the coverage gate rests on real behavior) and `shared/src/commonTest/.../api/MeRepositoryTest.kt` (listed in Task 1 only; it had to change because `Me.roles` became `Set<Role>`, plus one new test that unknown role names are dropped). No test was added purely to reach the 70 percent gate (coverage was 92.3 percent at first measurement).
- `.gitignore` was not edited; it already covers `**/build`.

### Plan-text deviations (recorded as requested)

- `explicitApi()` is not enabled in `:shared`: generated sources live in the module and cannot satisfy it (kmp-conventions deviation).
- The hand-written client wiring uses the generated `MeApi(baseUrl, httpClient)` constructor with the HttpClient from `ApiClientFactory`; `defaultRequest { url(baseUrl) }` is installed as the plan states but the generated client also builds the full URL itself.
- `api(...)` instead of `implementation(...)` for Compose runtime and foundation, because `QrScanner`'s public signature uses `Composable` and `Modifier`.
- `ApiError.Server` is also used for 4xx statuses without a dedicated case (for example 400), carrying the status.
- `PLAN_HEAD_BEFORE` was recorded when Task 1 was about to be committed (3c92408, an 01-07 commit); commits by plans 01-07 and 01-08 interleave on this branch, so `commits: 3` is counted by `git log --grep='(01-06)'`, not by `rev-list` over the range.

## Known Stubs

None. `QrScanner` and `AuthClient` are interfaces by design; their implementations (KScan, kmp-oidc) belong to plans 01-09 and 01-10.

## Threat surface

T-01-23: distribution downloaded from services.gradle.org, SHA-256 `4f2135b7...b1e4b` compared to the published `.sha256` before unpacking, and recorded as `distributionSha256Sum` in `gradle-wrapper.properties`. T-01-24: client generated into `build/`, never committed, compile tasks depend on `openApiGenerate`, `MeRepositoryTest` proves a missing `subject` is Malformed. T-01-25: `ClaimParser` and `RoleGate` KDoc state the claims are unverified and for UI decisions only. T-01-26: `ApiError` carries only `code` (asserted by the 500 test), no Ktor logging plugin, `Tokens.toString` is redacted (tested). T-01-SC: all versions pinned in the catalog; KScan and kmp-oidc not added. No new threat flags.

Dependency verification of newly resolved artifacts was not reviewed artifact by artifact beyond version pinning; Gradle dependency verification metadata is not enabled in this plan.

## Notes for downstream plans

- Plan 01-09 installs bearer authentication through `ApiClientFactory.create(..., configure = { ... })`.
- Darwin engine failures were not exercised (iOS not runnable here); the repository maps any unexpected transport exception to `ApiError.Network`, to be confirmed by the macOS CI job.
- `:shared` has no Android host test source set enabled; Gradle prints a warning about it. Enable `withHostTest {}` if Android-specific tests are wanted.

## Self-Check: PASSED

Commits eb663ef, 408799a and 5060aa7 are ancestors of HEAD; all listed source files exist; `./gradlew :shared:jvmTest :shared:koverVerify` was green on the final tree.
