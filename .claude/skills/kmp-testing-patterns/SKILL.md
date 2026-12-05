---
name: kmp-testing-patterns
description: KOTLIN MULTIPLATFORM CLIENTS ONLY - testing patterns for shared Kotlin and Compose Multiplatform code - kotlin.test, coroutine tests, Turbine for Flow, Ktor MockEngine, fakes over mocks, Compose UI tests, positive and negative cases, which tests can run on Windows versus macOS. Use when writing or fixing tests in shared/, composeApp/ or androidApp/, or asked about KMP test coverage.
metadata:
  version: "1.0.0"
  domain: mobile
  role: guide
  scope: testing
---

# KMP Testing Patterns

Both positive and negative cases for every behavior (the project rule, same as the backend). Rules in `kmp-conventions`; backend tests are in `spring-testing-patterns`.

## Where Tests Live

| Test | Source set | Runs on |
|------|------------|---------|
| Domain, use cases, mappers, state holders, repositories | `commonTest` (`kotlin.test`) | every target; locally JVM/Android, iOS in CI (macOS) |
| Platform implementations (`TokenStore`, drivers) | `androidUnitTest` / `iosTest` | Android local; iOS CI |
| Compose UI | `commonTest` with `runComposeUiTest` or `androidInstrumentedTest` | Android/desktop locally; iOS in CI |
| API client against the contract | `commonTest` with Ktor `MockEngine` | every target |
| End-to-end | separate (Maestro/Appium or Playwright for web) against Docker Compose backend | CI |

## Patterns

- **Fakes over mocks.** Write `FakeOrderRepository`/in-memory fakes in a shared `testFixtures`/test-support module; mocking libraries are JVM-centric and do not work in `commonTest`.
- **Coroutines:** `runTest` with an injected `TestDispatcher`; control virtual time with `advanceUntilIdle()`; never `delay()` for real in tests.
- **Flow:** assert emissions with Turbine (`flow.test { awaitItem() ... cancelAndIgnoreRemainingEvents() }`); test the loading → success and loading → error sequences of a state holder.
- **HTTP:** build the Ktor client with `MockEngine`, return fixture JSON taken from the contract examples; assert method, path, headers (bearer), query and body.
- **Problem Details:** one test per fixed `FieldError` code the screen handles, plus 401 (refresh once, then sign-out), 403, 404, 409 (reload offered), 5xx and no-network.
- **State holders:** event in → state out; initial state, success, failure, retry, and cancellation when the screen is left.
- **Compose:** test by semantics (`onNodeWithText`, `onNodeWithTag`), not by pixels; one test for each state of `UiState` (loading, content, empty, error); add `testTag` only where text is not stable.
- **Serialization:** round-trip test for each generated or hand-written DTO mapper; unknown JSON fields ignored deliberately (`ignoreUnknownKeys`) and tested.
- **Persistence:** repository + in-memory/driver-backed database, including a migration test.

## Commands and Honest Reporting

```
./gradlew :shared:allTests
./gradlew :shared:jvmTest --tests "*OrderRepositoryTest*"
./gradlew :androidApp:testDebugUnitTest
```

- On Windows/Linux `allTests` silently skips iOS test tasks. Report "iOS tests not run locally (needs macOS); CI job `<name>` is the check", never "all tests pass" for iOS.
- A test that was skipped, ignored (`@Ignore`) or made flaky by a real clock is a failure to report, not to hide.

## Coverage

Kover (or the project's tool) with a threshold set in `CLAUDE.md`; exclude generated API code and previews. Coverage is a signal, not the goal: untested error paths are the finding that matters.
