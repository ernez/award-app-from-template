---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 08
subsystem: testing
tags: [receipt-fixtures, json-schema, jackson-3, junit-5, go-no-go, privacy]

requires:
  - phase: 01-01
    provides: "backend Maven build, Boot-managed Jackson 3 and JUnit 5 on the test classpath, the 80 percent coverage gate"
  - phase: 01-03
    provides: "docs/receipt-discovery/FIXTURE-SCHEMA.md and DECODING-PROCEDURE.md (the schema and the go/no-go computation implemented here)"
provides:
  - "ManifestValidator.validate(Path): schema, manifest/fixture consistency and D-09 privacy validation, every violation as (file, field, message)"
  - "CorpusStats.compute(Path): the one go/no-go rate (sale-only, failures kept in the denominator), per-vendor rows, failures with reasons, Markdown report"
  - "CorpusGate.evaluate(dir, minReceipts, minSales): validate first, then size check, then GO / NO-GO / INVALID"
  - "ReceiptCorpusGateTest: opt-in (-Dreceipt.corpus.gate=true) gate over the real corpus, writes backend/target/receipt-corpus-report.md; skipped otherwise"
  - "SyntheticCorpus builder for fictional temporary corpora; README notice in backend/src/test/resources/receipt-fixtures/"
affects: [01-14 receipt collection, 01-16 go/no-go record, phase 3 parser tests]

actuals:
  tokens: 17600
  tasks: 3
  commits: 3
plan_head_before: 32035776e9b63d9741b07456b6d8349d2a6503ff
plan_head_after: 230900cc66c0f31494075a3c707e40f5b9dcf063

tech-stack:
  added: []
  patterns:
    - "Fixture JSON is read as a Jackson 3 tree (tools.jackson.databind.JsonNode), not bound classes, so unknown fields are detectable"
    - "Negative validator tests are one parameterised single-mutation case each, asserting file and field of the violation"
    - "Opt-in gates use @EnabledIfSystemProperty so Surefire reports them as skipped, not passed, with no pom change"

key-files:
  created:
    - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/FixtureSchema.java
    - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/ManifestValidator.java
    - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/CorpusStats.java
    - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/CorpusGate.java
    - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/SyntheticCorpus.java
    - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/ReceiptFixtureManifestTest.java
    - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/CorpusStatsTest.java
    - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/ReceiptCorpusGateTest.java
    - backend/src/test/resources/receipt-fixtures/README.md
  modified: []

key-decisions:
  - "A shortfall (fewer than 30 receipts or 20 sales) gives verdict INVALID with passed() false, not a GO/NO-GO: a corpus that is too small cannot support a decision either way"
  - "GO is decided in integer arithmetic (qualifying * 100 >= 80 * sampled), so 8 of 10 is exactly on the line and 79 of 100 is NO-GO"
  - "A manifest file value must match rcpt-NNN.json, which also rules out path traversal in the manifest"
  - "Violations of a manifest entry are reported against index.json with the field path receipts[i].field; violations of a fixture are reported against the fixture file name"
  - "The corpus directory resolver (receipt.corpus.dir property, default src/test/resources/receipt-fixtures) lives in ManifestValidator so Task 2's real-corpus test does not depend on Task 3's CorpusGate"

patterns-established:
  - "Test-only tooling under src/test: no production class, endpoint or contract change"

requirements-completed: [RCPT-08]

duration: not measured (run interrupted by a rate limit; start time not recorded across the pause)
completed: 2026-12-12
status: complete
---

# Phase 1 Plan 08: Receipt Corpus Validation and Go/No-Go Tooling Summary

**Test-only tooling that validates a receipt fixture corpus against FIXTURE-SCHEMA.md and the no-images/no-buyer-data rules, computes the sale-only go/no-go rate with undecodable receipts kept in the denominator, and gates the real corpus behind an opt-in property.**

## Performance

- **Tasks:** 3 of 3 (Task 1 tracer, Tasks 2 and 3 marked tdd)
- **Files:** 9 created (8 Java test sources, 1 README), 0 modified, none outside `backend/src/test`
- **Tests added:** 76 (Surefire total 121, 2 skipped; Failsafe 104)

## Accomplishments

- `ManifestValidator` implements every rule of the schema document: closed vocabularies, id pattern and uniqueness, decoded/failure consistency, file existence both ways, manifest/fixture agreement on id, receiptType, vendor and expect flags, ISO `capturedAt`, closed field sets at every level, and the D-09 file rules (no image or PDF extension, nothing off the allow-list, no subdirectories).
- `CorpusStats` computes `qualifying sale receipts / sale receipts sampled`; copy, proforma, training and refund are counted separately and excluded from both sides; vendors with only failures still get a row; every non-qualifying sale receipt is listed with its reason (`incomplete` for decoded-but-lacking).
- `CorpusGate` validates, then checks 30 receipts and 20 sales, then prints GO or NO-GO against the 80 percent line (D-10). NO-GO passes the gate; INVALID fails it. `ReceiptCorpusGateTest` writes `backend/target/receipt-corpus-report.md`.
- Command for plan 01-16: `(cd backend && ./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true)`.

## Task Commits

1. **Task 1: tracer, a synthetic corpus validated and scored end to end** - `4d5ff39` (feat)
2. **Task 2: negative validation matrix, privacy rules and real-corpus manifest test** - `dfd7611` (test)
3. **Task 3: rate arithmetic tests, corpus gate and fixtures notice** - `230900c` (test)

**Plan metadata:** the docs commit that adds this SUMMARY.

## Verification

- Tracer (Task 1): `./mvnw -B test -Dtest=ReceiptFixtureManifestTest` passed (2 tests); `ModulithStructureTest` passed. Auto mode off, `human_verify_mode` end-of-phase, tracer `<verify>` automated only, so it was re-run end to end and expansion continued.
- Task 2: `ReceiptFixtureManifestTest` 59 tests run, 1 skipped (50 parameterised negative cases, each asserting file and field; 8 other tests; the real-corpus test skipped with "no real corpus committed yet"). Acceptance asked for at least 22 executed plus one skipped: PASS.
- Task 3: `CorpusStatsTest` 16 tests (the eight listed behaviours plus gate cases and the 79/80 of 100 boundary); `ReceiptCorpusGateTest` reported skipped (1 skipped) without the property: PASS.
- Gate not vacuous: `-Dreceipt.corpus.gate=true -Dreceipt.corpus.dir=<empty temp dir>` and the default directory (no corpus yet) both fail with "index.json is missing" and write the report with verdict INVALID: PASS.
- Mutation check of the matrix (temporary, reverted, not committed): disabling the forbidden-extension rule, the payload rule and the unknown-field rule made 7 negative cases fail: PASS (the tests bite).
- Plan-level: `git status --porcelain -- backend/src/main contract` prints nothing: PASS; this plan changed no file outside `backend/src/test`.
- Full `(cd backend && ./mvnw -B clean verify)`: BUILD SUCCESS, Surefire 121 tests (2 skipped: the real-corpus test and the gate test, both by design), Failsafe 104 tests, 0 failures, "All coverage checks have been met" (80 percent gate). Real Postgres 18 and Keycloak 26.8.2 Testcontainers ran (Docker 29.2.1). Not run: nothing in this plan was left unrun; iOS is not involved.

## Deviations from Plan

### Auto-fixed Issues

None to the plan's code. Two process deviations:

**1. [TDD ordering] Tasks 2 and 3 have no observable RED commit**
- **Found during:** Task 2 and Task 3
- **Issue:** The tracer already implemented the whole validator and rate computation from the fully specified schema, so the negative matrix and the arithmetic tests passed on first run. A failing-first commit was not possible without deliberately breaking working code.
- **Fix:** Proved the tests are not vacuous by a temporary mutation of three validator rules (7 cases failed, then reverted), and by running the gate against an empty directory. Test and implementation for Task 3 went into one commit.
- **Files modified:** none beyond the plan list
- **Commit:** `dfd7611`, `230900c`

**2. [Wording] Commit `dfd7611` message says "52" negative cases; the correct count is 50**
- **Issue:** miscounted in the commit message. Not amended, because other executors had committed on the same branch since.

### Differences from the schema document

None. All field names, enumerations and the file-name allow-list match `docs/receipt-discovery/FIXTURE-SCHEMA.md`. One interpretation: the document says the manifest `file` is "for example rcpt-017.json"; the validator requires the `rcpt-NNN.json` shape (path-traversal safe) but does not require it to equal `id + ".json"`.

**Total deviations:** 2 process notes, 0 code deviations. **Impact:** none on the outputs.

## Issues Encountered

- **Intermittent context-load failure in the full verify (unexplained, not caused by this plan's files as far as can be shown).** Two of four full `clean verify` runs failed with `IllegalArgumentException: Not a managed type: class ...identity.AppUser` while loading the Spring context: run 1 in Failsafe (`ActuatorAndErrorsIT`, `GeneratedContractIT`, `RoleMatrixIT`: 58 errors), run 3 in Surefire (`ContractDriftTest`, 4 errors). Run 2 failed because Docker Desktop was down ("Could not find a valid Docker environment"; it came back after the pause). Run 4, with no code change in between, passed fully. `ContractDriftTest` also passed alone with and without the JaCoCo agent and after `clean`. This plan adds only test sources in an unrelated package, and the failure sits in entity scanning of production code, so it looks like a pre-existing flaky condition in the 01-01/01-05 backend, but this was not proven (the baseline was not re-run many times). Worth watching in plan 01-13/01-16 verifies; if it recurs, investigate Hibernate entity scanning under load or after `clean`.
- The `.gitignore` entries and the validator both block images; the real corpus does not exist yet, so only synthetic corpora were exercised. No real receipt, image or payload was committed or used.

## Known Stubs

None. (`README.md` states what is pending: no real corpus committed yet, by design.)

## Threat Flags

None. No new endpoint, auth path or trust boundary; the plan only adds test code and mitigates T-01-31, T-01-32 and T-01-33 as listed in its threat model.

## Next Phase Readiness

Plan 01-14 can commit `index.json` and `rcpt-NNN.json` and every build then validates them; plan 01-16 runs the gate command above and records the figures and the decision.

## Self-Check: PASSED

- All 9 created files exist on disk.
- Commits `4d5ff39`, `dfd7611`, `230900c` are ancestors of HEAD.
- `git status --porcelain -- backend/src/main contract` empty.
