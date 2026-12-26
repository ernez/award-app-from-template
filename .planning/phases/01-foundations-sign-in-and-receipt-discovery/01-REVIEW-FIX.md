---
phase: 01-foundations-sign-in-and-receipt-discovery
fixed_at: 2026-12-25T13:00:00Z
review_path: .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-REVIEW.md
iteration: 1
findings_in_scope: 2
fixed: 2
skipped: 0
status: all_fixed
---

# Phase 1: Code Review Fix Report

**Fixed at:** 2026-12-25
**Source review:** `.planning/phases/01-foundations-sign-in-and-receipt-discovery/01-REVIEW.md`
**Iteration:** 1

**Summary:**
- Findings in scope: 2 (CR-01, WR-01; IN-01 and IN-02 were excluded by the caller)
- Fixed: 2
- Skipped: 0

**Where the work ran:** the main checkout on branch `gsd/phase-01-foundations-sign-in-and-receipt-discovery`, with no isolated worktree. The caller required staying on the branch and staging only own paths, and Gradle needs `local.properties` and the Android SDK, which a fresh worktree lacks. Every gate below ran in the main checkout, so the numbers are reproducible from the tree you are looking at.

## Fixed Issues

### CR-01: tooling.yml runs a Maven end-to-end test with no JDK 21

**Files modified:** `.github/workflows/tooling.yml`, `docs/CI.md`, `docs/receipt-discovery/README.md`, `docs/receipt-discovery/tools/receipt-intake.test.mjs`, `docs/receipt-discovery/tools/receipt-intake.e2e.test.mjs` (new)
**Commit:** b558f52
**Applied fix:** Option 2 of the review. The last `describe` ("end to end: synthetic intake, ingest, validator and gate (Maven)") moved unchanged (same test, same assertions, same timeout) into the new `receipt-intake.e2e.test.mjs`, with the helpers it needs copied in. `receipt-intake.test.mjs` keeps the pure-Node tests (27 tests) and lost only the now-unused `unlinkSync` import. `tooling.yml` already names `receipt-intake.test.mjs` explicitly rather than by glob, so it does not run the new file; no `paths` filter needed changing (`docs/receipt-discovery/**` already triggers the job for the remaining tests). The workflow header comment now says the job runs no Maven test. `docs/CI.md` and `docs/receipt-discovery/README.md` explain that the two Maven tests (`results-docs.test.mjs`, `receipt-intake.e2e.test.mjs`) are local-only and that they share `backend/target`, so the local command is `node --test --test-concurrency=1 "docs/receipt-discovery/tools/*.test.mjs"`. A stale README sentence (the e2e test "overwrites the gate report"; it has used a temp report for a while) was corrected in the same edit.

**Verified (main checkout, Windows, Node 22.23.2):**
- `node --test docs/receipt-discovery/tools/receipt-intake.test.mjs`: 27 pass, 0 fail.
- `node --test --test-concurrency=1 "docs/receipt-discovery/tools/*.test.mjs"` (about 65 s, Maven ran): the moved e2e test passes (`ok 1 - 30 synthetic lines score GO; a deleted fixture fails the validator naming the file`), and so do the intake tests. See "Not green" below for `results-docs.test.mjs`.
- `node --test ".github/scripts/*.test.mjs"`: 27 pass, 0 fail.
- `node .github/scripts/workflow-policy.mjs`: "8 workflow file(s) comply".
- `node deploy/scripts/check-no-secrets.mjs`: PASS, no secret among 378 tracked files.
- No Maven-spawning test is left in the CI step's list: `grep -ln "mvn\|gradlew"` over `deploy/scripts/*.test.mjs`, `.github/scripts/*.test.mjs`, `receipt-intake.test.mjs` and `web/scripts/dependency-review.test.mjs` returns only `deploy/scripts/maven-wrapper-checksum.test.mjs`, which only reads `backend/.mvn/wrapper/maven-wrapper.properties` and runs no process. `grep mvnw` over the same files returns nothing; `mvnw` now appears only in `receipt-intake.e2e.test.mjs` and `results-docs.test.mjs`, neither of which `tooling.yml` runs.

**Could not run:** `actionlint` (not installed on this machine; `workflow-policy.mjs` is the only workflow check that ran). The workflow edit is a comment-only change.

**Not green, unrelated to this change:** `results-docs.test.mjs` (suite "documents match the corpus and the gate report", and "mutations are detected") fails because its real gate run for the committed corpus returns verdict INVALID: the committed corpus is the 3-receipt substitute sample, and the gate requires at least 30 receipts and 20 sale receipts. The file is untouched and was already not run by CI. node reports these suite failures as `not ok` lines while the summary still counts `fail 0`, so read the log, not only the totals. It is a corpus-size issue to resolve when the real receipts are collected.

### WR-01: an unreadable token store ended the session on the refresh path

**Files modified:** `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClient.kt`, `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/BearerAuth.kt`, `shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClientTest.kt`, `shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/api/BearerAuthTest.kt`, `shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/fakes/FailingLoadTokenStore.kt` (new, tests only)
**Commit:** 295d405
**Status:** fixed: requires human verification (the review classes it as a session-handling logic error, and the iOS Keychain behaviour itself cannot run here)
**Applied fix:**
- `OidcAuthClient.refresh()` now wraps `tokenStore.load()`. A non-cancellation exception returns `AuthOutcome.Failed("store_unavailable")`; `CancellationException` is rethrown. `IosKeychainTokenStore` was not changed: its `readData()` still throws on unexpected statuses, which is what restore relies on.
- `BearerAuth` gets an internal constant `REFRESH_FAILED_STORE_UNAVAILABLE = "store_unavailable"` next to `REFRESH_FAILED_NETWORK` and treats both as retryable: it throws the existing `RefreshUnavailableException`, so the store is not cleared and `onSignedOut` (`sessionEnd.notifyEnded()`) is not called. No new public API: the code is an internal string constant in the same pattern as the existing `network` code, and `RefreshUnavailableException` is unchanged. KDoc of both files updated.
- Tests (commonTest): `OidcAuthClientTest` has the refresh-with-unreadable-store case (outcome `store_unavailable`, no HTTP request, no save, no clear, stored tokens intact), a cancellation-propagation case, an end-to-end case over the real `OidcAuthClient` and the real `installBearerAuth` (the refresh sees an unreadable store; the call fails with `RefreshUnavailableException`, `onSignedOut` is not called, `clear()` and `save()` are not called, tokens intact), and a negative case (a provider-rejected refresh token, `invalid_grant`, still clears the store, signals sign-out once and surfaces `Unauthorized`). `BearerAuthTest` has a unit case for the `store_unavailable` code. The existing tests that sign out on `access_denied`, `Cancelled` and a throwing `AuthClient` are unchanged and pass.

**Verified (main checkout, Windows):**
- `./gradlew :shared:jvmTest :shared:koverVerify --no-build-cache`: BUILD SUCCESSFUL, all jvm tests pass (OidcAuthClientTest 18, BearerAuthTest 13, 0 failures), Kover 70 percent gate passes.
- Mutation check: with the two `commonMain` files stashed (the old code), the three new store-unavailable tests fail (3 of 244), so the tests do detect the bug; with the fix restored, all pass.
- `./gradlew :androidApp-customer:assembleDebug :androidApp-shopper:assembleDebug`: BUILD SUCCESSFUL.
- `./gradlew :shared:compileKotlinIosArm64`: BUILD SUCCESSFUL on Windows (a Kotlin/Native klib compile, which covers the changed common code and the iosMain sources for that target; only warnings from generated code).

**Could not run:** any iOS test or link step (`iosSimulatorArm64Test`, framework link) and a real Keychain failure: macOS CI is the iOS check. The end-to-end behaviour on a device (locked Keychain on a refresh) is therefore verified only through the commonTest fake store, not through the real `IosKeychainTokenStore`. Maven and Gradle were not run at the same time.

## Skipped Issues

None.

---

_Fixed: 2026-12-25_
_Fixer: Claude (gsd-code-fixer)_
_Iteration: 1_
