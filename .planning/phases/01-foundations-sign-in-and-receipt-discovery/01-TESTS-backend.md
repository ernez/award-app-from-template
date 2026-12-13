# Phase 01 backend tests added (B1, B2)

## Tests added
- `backend/src/test/java/pl/piomin/services/myaward/identity/ConcurrentFirstLoginIT.java` (4 tests, real PostgreSQL 18)
  - 8 threads (CountDownLatch) record the same new subject through `AppUserService`: all succeed, one row, last_seen moves forward on a later call.
  - 8 threads call `GET /api/me` (MockMvc, valid test JWT) for the same new subject: all 200, one row, last_seen moves forward.
  - 8 threads with 8 different subjects: all 200, exactly one row each.
  - Negative control for the harness: a blank subject surfaces `DataIntegrityViolationException` (the harness does not swallow failures).
- `backend/src/test/java/pl/piomin/services/myaward/shared/ProblemDetailsFrameworkErrorsIT.java` (7 tests)
  - 404 unknown route, 405 on `DELETE /api/me` (Allow contains GET), 406 on `Accept: application/xml`, 415 (text/plain on probe POST), 400 malformed JSON on probe POST: each `application/problem+json`, status and title present, no `<html`, exception/class names, package names or stack text, no parser detail.
  - Positive control: valid JSON on the probe POST returns 201.
  - Unauthenticated unknown route returns 401 (not 404).

## Findings
- B1: the race is NOT real. `AppUserRepository.recordSeen` is one `INSERT ... ON CONFLICT (subject) DO UPDATE` statement. No production change was needed, so no fix commit.
- B2: the production handler already returns Problem Details for all five cases; no production change needed.
- The contract `Problem` schema requires only `title` and `status` (`type` optional; Spring omits the default `about:blank`). The test therefore accepts a missing `type` and does not require one.

## RED-GREEN evidence (production code mutated temporarily, restored afterwards; `git status` shows no main-source changes)
- B1 mutation: `recordSeen` replaced by check-then-insert (`findBySubject` empty -> plain `INSERT` without ON CONFLICT, 50 ms gap). Result: service test failed with `DataIntegrityViolationException ... uk_app_user_subject`; HTTP test failed with statuses `[200, 500 x7]`. The different-subject test and the harness control stayed green, as expected.
- B2 mutation: `handleExceptionInternal` overridden to return `text/plain` with exception class name and message. Result: 5 of 7 failed (content type `text/plain` instead of `application/problem+json`; 405 also lost its Allow header); the positive control and the 401 test stayed green.

## Full verify
`cd backend && ./mvnw -B clean verify`: BUILD SUCCESS. Surefire: 134 run, 0 failures, 1 skipped (pre-existing, `ReceiptCorpusGateTest`, not from this change). Failsafe integration tests: 125 run, 0 failures, 0 skipped (they ran). JaCoCo: "All coverage checks have been met" (80% gate). The "Not a managed type ... AppUser" flake did not appear (0 occurrences in the log). No H2.
