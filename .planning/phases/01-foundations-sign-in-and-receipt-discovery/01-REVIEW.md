---
phase: 01-foundations-sign-in-and-receipt-discovery
reviewed: 2026-12-25T00:00:00Z
depth: standard
files_reviewed: 43
files_reviewed_list:
  - .github/workflows/backend.yml
  - .github/workflows/images.yml
  - .github/workflows/ios.yml
  - .github/workflows/mobile.yml
  - .github/workflows/tooling.yml
  - .gitignore
  - backend/src/main/java/pl/piomin/services/myaward/identity/AppUserRepository.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/AppUserService.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/AppUserIT.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/AppUserServiceTest.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/ConcurrentFirstLoginIT.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/MeEndToEndIT.java
  - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/ReceiptCorpusGateTest.java
  - backend/src/test/java/pl/piomin/services/myaward/shared/ProblemDetailsFrameworkErrorsIT.java
  - backend/src/test/resources/receipt-fixtures/README.md
  - backend/src/test/resources/receipt-fixtures/index.json
  - backend/src/test/resources/receipt-fixtures/rcpt-001.json
  - backend/src/test/resources/receipt-fixtures/rcpt-002.json
  - backend/src/test/resources/receipt-fixtures/rcpt-003.json
  - deploy/.env.example
  - deploy/docker-compose.yml
  - deploy/scripts/validate-realm.mjs
  - deploy/scripts/validate-realm.test.mjs
  - deploy/scripts/web-image-args.test.mjs
  - docs/CI.md
  - docs/KEYCLOAK-HARDENING.md
  - docs/LOCAL-RUN.md
  - docs/receipt-discovery/GO-NO-GO.md
  - docs/receipt-discovery/INTAKE-FORMAT.md
  - docs/receipt-discovery/README.md
  - docs/receipt-discovery/RECEIPT-FORMAT.md
  - docs/receipt-discovery/tools/receipt-intake.mjs
  - docs/receipt-discovery/tools/receipt-intake.test.mjs
  - docs/receipt-discovery/tools/results-docs.test.mjs
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/di/SharedModule.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionEndSignal.kt
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModel.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/di/SharedModuleTest.kt
  - shared/src/commonTest/kotlin/pl/piomin/services/myaward/shared/session/SessionViewModelTest.kt
  - shared/src/iosMain/kotlin/pl/piomin/services/myaward/shared/auth/IosKeychainTokenStore.kt
  - web/Dockerfile
  - web/e2e/auth-states.spec.ts
  - web/e2e/helpers.ts
findings:
  critical: 1
  warning: 1
  info: 2
  total: 4
  necessity: 0
status: issues_found
---

# Phase 1: Code Review Report (delta since the first review, 435abde..HEAD)

**Reviewed:** 2026-12-25
**Depth:** standard
**Files Reviewed:** 43
**Status:** issues_found

## Summary

I reviewed the changes made after the first Phase 1 review. These are the CI workflow changes, the PR #3 fixes from quick task 261215-w6d, the identity upsert and subject limit, the session end signal, the iOS Keychain store, the realm validator, Compose and web image build arguments, the receipt fixtures and the intake tooling. I read each change in the context of its whole file. I also traced callers across modules where a change altered behaviour (BearerAuth, OidcAuthClient, ApiExceptionHandler, MeController).

Most of the delta is sound.

- **Subject limit:** AppUserService throws `InvalidBearerTokenException` for an oversized subject. `ApiExceptionHandler.rethrowSecurityException` rethrows `AuthenticationException`, so the security chain answers 401 rather than the catch-all 500. `MeEndToEndIT` covers this. The limit counts code points, which matches PostgreSQL `varchar(64)`.
- **Email upsert:** `COALESCE(EXCLUDED.email, app_user.email)` is correct, and the three new integration tests assert the keep, replace and overlong cases.
- **Session end signal:** the signal is conflated and consumed at view model init, and `signedOut()` is a no-op outside SignedIn. A stale signal therefore cannot end a later session. There is one `SessionViewModel` per app root, so the single-consumer channel is not shared. The tests exercise the real Koin graph with a `MockEngine`.
- **Realm validator:** the production Google rule held up against my probes. Missing values, empty values, `unset` in any case or with whitespace, empty or unset placeholder defaults and an absent `enabled` flag are all rejected. A masked `**********` secret is caught by the existing literal-secret rule.
- **Web image arguments:** the Dockerfile, Compose file and `images.yml` agree, and `web-image-args.test.mjs` checks all three. `docs/LOCAL-RUN.md` documents the consequence that Compose evaluates `:?` for every service.
- **Fixtures:** `rcpt-001` to `rcpt-003` hold decoded payloads only, with no images and no buyer fields. The only buyer value is the opaque test blob of `rcpt-003`, which is documented as a TaxCore test-environment sample. `.gitignore` blocks image and PDF extensions under `docs/` and the fixtures directory, and blocks `recepit-samples`. No secret appears in the committed files I read. I did not read `deploy/.env`, `docs/recepit-samples/` or `docs/receipt-standards/`.
- **Not checked:** I could not run Maven, Gradle, Docker or an iOS build, so nothing here is confirmed by execution. The iOS Keychain code is unverified for compilation.

One CI defect would turn the new workflow red. There is one session-handling regression caused by a fix, and two minor items.

## Critical Issues

### CR-01: tooling.yml runs a Maven end-to-end test with no JDK 21, so the new workflow is likely to fail on first run

**File:** `.github/workflows/tooling.yml:151-179` (cause: `docs/receipt-discovery/tools/receipt-intake.test.mjs:238-265`)

**Issue:** `tooling.yml` runs `node --test … docs/receipt-discovery/tools/receipt-intake.test.mjs`. That file's last `describe` ("end to end: synthetic intake, ingest, validator and gate (Maven)") has no skip guard. It spawns `bash -c "cd backend && ./mvnw -B test -Dtest=ReceiptCorpusGateTest …"` twice and asserts exit status 0 on the first run.

The job installs only Node (`actions/setup-node`). It has no `actions/setup-java`. `backend/pom.xml` sets `<java.version>21</java.version>`, and `backend.yml` sets up Temurin 21 explicitly because the build needs it.

I believe the `ubuntu-latest` runner's default `JAVA_HOME` is JDK 17. That comes from my knowledge of the runner image, not from anything in the repository. On JDK 17 the compile fails with an unsupported-release error. The first assertion (`assert.equal(first.status, 0, …)`) then fails, so the whole `node-tests` job fails.

Two further problems hit even if the JDK is right:
- The test timeout is `900_000` ms, equal to the job's `timeout-minutes: 15`. A cold Maven download, OpenAPI generation and compile, run twice, can exceed the job limit.
- `docs/CI.md` lists the job's inputs as Node only, so it does not say that the job needs Java and network access.

**Failure scenario:** the first push or PR touching `deploy/**`, `.github/**` or `docs/receipt-discovery/**` starts `tooling`. The Maven e2e test fails (wrong JDK, or the job runs out of time). A required status check goes red, and it is red for reasons unrelated to the change. The fixes in the same workflow (realm validator, workflow policy) are then ignored or merged around.

**Fix:** pick one.
1. Add the JDK and a Maven cache before the test step, and raise the timeout:
```yaml
      - name: Set up Java 21
        uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6.3.0
        with:
          distribution: temurin
          java-version: '21'
          cache: maven
```
   Use `timeout-minutes: 30`, as `backend.yml` does.
2. Better: keep the Maven-dependent test out of `tooling.yml`. Run only the pure-Node tests of `receipt-intake.test.mjs` (split the end-to-end `describe` into its own file such as `receipt-intake.e2e.test.mjs`, like `results-docs.test.mjs`, which is already left out), and leave the e2e test to local runs. Update `docs/CI.md` to match.

## Warnings

### WR-01: the Keychain read error now ends the session on the refresh path, which contradicts the fix's intent

**File:** `shared/src/iosMain/kotlin/pl/piomin/services/myaward/shared/auth/IosKeychainTokenStore.kt:100-107`. The effect is in `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/OidcAuthClient.kt:56-65,104-112` and `shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/api/BearerAuth.kt:67-86`.

**Issue:** the previous behaviour read any Keychain error as "no tokens". The change makes `readData()` throw `error("Keychain read failed with status …")` for any status other than success or not-found. Its stated goal is that the stored session is not dropped on a transient error, such as a locked device. That holds for `SessionViewModel.restore()`, where `guarded` turns the exception into `Failed("unknown")` and keeps the tokens.

It does not hold on the refresh path. `OidcAuthClient.refresh()` calls `tokenStore.load()` inside `guarded`. `guarded` catches the `IllegalStateException` and returns `AuthOutcome.Failed(CODE_UNKNOWN)`. In `BearerAuth`, only `REFRESH_FAILED_NETWORK` is treated as retryable. Every other failed outcome goes to `signOutLocally`, which calls `tokenStore.clear()` (`SecItemDelete`) and then `onSignedOut()`. That now includes `sessionEnd.notifyEnded()`, which sets `SessionViewModel` to SignedOut.

**Failure scenario:**
1. The Shopper app on iOS is signed in. The access token expires while a background-triggered request runs.
2. `SecItemCopyMatching` returns a non-not-found error. Examples are `errSecInteractionNotAllowed` after a reboot before first unlock, or a transient `errSecNotAvailable`.
3. The refresh attempt fails with `Failed("unknown")`.
4. The session is torn down. For any status where `SecItemDelete` succeeds, the stored refresh token is deleted as well.

The user is sent to the sign-in screen, and the session is lost permanently. This is the outcome the new `error(...)` was meant to prevent. Until this change, a failed read produced the same result through a different path (null, then `Failed(access_denied)`), so the change is not a regression in outcome. But it leaves the documented guarantee ("the stored session is not dropped") true only for restore.

**Fix:** make the refresh path treat a store failure as retryable. In `OidcAuthClient.refresh()`, catch the store exception around `tokenStore.load()` and return a code that `BearerAuth` handles as unavailable. For example, introduce a store-unavailable constant alongside `REFRESH_FAILED_NETWORK`, and map both to `throw RefreshUnavailableException()`. Add a `commonTest` case with a `TokenStore` whose `load()` throws, asserting that the tokens are kept, the hook is not called and the view model stays SignedIn. The existing `SharedModuleTest` rig can host it.

## Info

### IN-01: the production realm rule cannot reject non-placeholder literal values, such as a literal client id of `changeme`

**File:** `deploy/scripts/validate-realm.mjs:324-339`

**Issue:** `placeholderCredentialProblem` rejects missing, empty and `unset` values and placeholders with an empty or `unset` default. A literal `clientId` such as `changeme` or `your-client-id` passes, as does `${GOOGLE_CLIENT_SECRET:changeme}`. I confirmed this with a probe against the committed realm file. `clientSecret` is protected for literals by the existing rule `a secret must be a ${...} placeholder`, but only for literals, not for a placeholder default. The scope of the rule is a deliberate trade-off, and the docs describe what it covers. The gap is worth one line in `docs/KEYCLOAK-HARDENING.md` so nobody reads "passes `--production`" as "has working Google credentials".

**Fix:** add a sentence to the hardening note that the production check proves only that the placeholder state is gone, not that the credentials are valid. Optionally extend the unset check to a small deny-list (`changeme`, `todo`, `example`).

### IN-02: the two FBiH fixtures commit a real seller fiscal device id, and the README wording says only "buyer"

**File:** `backend/src/test/resources/receipt-fixtures/rcpt-001.json:3`, `rcpt-002.json:3`, `backend/src/test/resources/receipt-fixtures/README.md:3-4`

**Issue:** `payloadRaw` is `BT029080*…`. That is the fiscal module id of a real shop's device, taken from real receipts. The fixtures are decoded text only, with no image and no buyer data, so the stated rule is respected. The README sentence "nothing here may identify a buyer" does not mention that the seller device id is committed on purpose. The corpus is meant to grow to the pilot company's receipts, so the README (and `INTAKE-FORMAT.md`) should say whether seller identifiers may be committed or must be redacted. The current text leaves that to whoever runs the intake.

**Fix:** state the policy for seller and device identifiers in `README.md` and `INTAKE-FORMAT.md`. For example: "seller device id and receipt counter are kept, they are not personal data; buyer identifiers are redacted." Alternatively, redact them with `X` and list them in `redactions`.

---

_Reviewed: 2026-12-25_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
