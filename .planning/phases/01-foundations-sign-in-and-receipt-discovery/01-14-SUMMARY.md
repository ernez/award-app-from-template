---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 14
subsystem: receipt-discovery
tags: [receipt-intake, jsonl, privacy, node-test, fixtures, zxing-cpp]
status: complete-adapted

requires:
  - phase: 01-foundations-sign-in-and-receipt-discovery
    provides: "FIXTURE-SCHEMA.md (plan 01-03), ManifestValidator, CorpusGate and the opt-in gate test (plan 01-08)"
provides:
  - "INTAKE-FORMAT.md: JSON Lines hand-off format kept outside the repository"
  - "tools/receipt-intake.mjs: intake validator and deterministic fixture writer (CLI, built-in Node modules only)"
  - "28 node:test cases including a 30-line synthetic corpus scored GO by the Maven gate and a deleted-fixture mutation"
  - "A 3-receipt SUBSTITUTE corpus (index.json, rcpt-001..003.json) that makes the previously skipped real-corpus manifest test run"
affects: [01-16, phase-3-receipt-parser]

actuals:
  tokens: 10700
  tasks: 1
  commits: 3
plan_head_before: c2070fa47f044e1983efc7688f85455003b8c018
plan_head_after: 6ffd55548f8e0cdd61742901971f2c9ff9878124

tech-stack:
  added: []
  patterns:
    - "Privacy rules enforced by code: refuse an in-repository intake path before parsing, drop intake-only fields, reject images, card-number-like runs and duplicate payloads, never echo a value in a message"
    - "Deterministic output: fixed key order, 2-space JSON, trailing newline, byte-identical reruns"

key-files:
  created:
    - docs/receipt-discovery/INTAKE-FORMAT.md
    - docs/receipt-discovery/tools/receipt-intake.mjs
    - docs/receipt-discovery/tools/receipt-intake.test.mjs
    - backend/src/test/resources/receipt-fixtures/index.json
    - backend/src/test/resources/receipt-fixtures/rcpt-001.json
    - backend/src/test/resources/receipt-fixtures/rcpt-002.json
    - backend/src/test/resources/receipt-fixtures/rcpt-003.json
  modified:
    - docs/receipt-discovery/README.md
    - backend/src/test/resources/receipt-fixtures/README.md

key-decisions:
  - "Plan executed ADAPTED: Task 1 (tool) executed as planned; Task 2 (human collection of 30 to 50 receipts on a physical Android device) was NOT done and is replaced by an offline decode of three user-supplied photos"
  - "Redaction marker follows FIXTURE-SCHEMA.md and the capture checklist (X of the same length), not the plan's literal [REDACTED]; the schema is authoritative"
  - "The rcpt-003 test-environment receipt is kept as receiptType sale, as printed, and marked in vendor and deviceModel plus the fixtures README, because the closed schema has no test-environment field"

requirements-completed: []

completed: 2026-12-13
---

# Phase 1 Plan 14: Receipt intake tooling and substitute sample Summary

**A privacy-enforcing intake format and ingest tool, proven end to end against the Maven gate on a 30-line synthetic corpus, plus a three-receipt substitute corpus decoded offline; the 30-receipt, device-scanned human collection did not happen, so RCPT-08 stays open.**

## Performance

- **Tasks:** Task 1 done as planned. Task 2 (human collection) replaced, see below.
- **Tests added:** 28 `node:test` cases, all pass (positive, determinism, one per rejection rule, end to end, mutation). The end to end test ran Maven twice.

## Accomplishments

- `INTAKE-FORMAT.md` with the five named headings, `JSON Lines` and a fictional example.
- `receipt-intake.mjs`: exports `parseIntake`, `validateIntake`, `buildCorpus`, `isInsideRepo`, plus `summarize`, `hasUnjudged`, `main`. It refuses an intake path inside the repository before reading it, drops `shop` and `notes`, rejects unknown fields, unknown receipt type or paper, invalid dates, missing vendor or model, a decoded line without payload or decoder data, an undecoded line without one of the five failure reasons or with a payload, image-like payloads, over-long payloads, NUL, Luhn-valid 16-digit runs and identical payloads on two lines. Errors name line and field and never contain a value (asserted by a test with a sentinel payload).
- End to end proof (`node --test`): 30 synthetic lines (25 qualifying sales, 3 undecoded sales with reasons, 2 copies) are ingested, `./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true -Dreceipt.corpus.dir=<tmp> -Djacoco.skip=true` exits 0 and the report says `Verdict: **GO**`; deleting `rcpt-005.json` makes the same command fail with a validator message naming that file.
- The three user-supplied samples were decoded offline (zxing-cpp 3.2.2, Python, run with `-I`), re-verified by me against the photos (printed total, BF, time, IBFM and the RS printed amount, PFR time and counter all agree with the payloads), written to an intake file outside the repository and ingested with the tool. `./mvnw -B test -Dtest=ReceiptFixtureManifestTest -Djacoco.skip=true`: 59 tests run, 0 failures, **0 skipped** (the real-corpus test now runs).

## Task Commits

1. **Task 1: intake format, tool, tests** - `0a3ad4b` (feat)
2. **Fix: test variable renamed because the repository secret scan flagged the word secret** - `9b3674f` (fix)
3. **Adapted Task 2: substitute corpus of three samples** - `6ffd555` (test)

**Plan metadata:** the docs commit that adds this SUMMARY. A concurrent commit by another agent (`aa04ea8`, web e2e) sits inside the ledger range, so `git rev-list --count` over the range reads 4; this plan made 3.

## Adapted Task 2: what replaced the human collection

| Planned | Actually done |
|---------|---------------|
| 30 to 50 receipts from the pilot company, at least 20 sales | 3 receipts: two real FBiH receipts and one RS TaxCore TEST-environment receipt; 3 sales (one of which is not a real purchase) |
| Scan on a physical Android device with the Shopper scanner test screen (KScan 0.10.0) | **NOT RUN.** Decoded offline from photos with zxing-cpp 3.2.2 (Python); `decoder` recorded as `zxing-cpp 3.2.2 (Python, offline from a photo; NOT a KScan device scan)`, `decodedOnFirstTry: true` for all three |
| KScan behaviour on thermal paper | **NOT RUN.** The question of whether KScan fails on thermal paper is unanswered; no CameraX/ML Kit fallback decision can be made |
| Pilot-company permission and redaction review | No pilot company (plan 01-03, Task 2 BLOCKED). No buyer data appears in any payload; nothing redacted |
| iOS | NOT RUN |

Judgement fields (assigned by me with the plan 01-16 criteria, conservative where unclear): `rcpt-001`, `rcpt-002` structured true, hasTotal true, hasUniqueId true (borderline, see 01-16); `rcpt-003` structured false, hasTotal false, hasUniqueId false (opaque blob; the total could only be read by reverse-engineering a binary format).

## Deviations from Plan

**1. [Process] Task 2 replaced (human collection and device scan not possible)**
- User supplied three photos instead; see the table above. Dispatch instruction, not an auto-fix.

**2. [Rule 1 - Bug] Plan verify command does not run on Node 22 / Windows**
- **Found during:** Task 1. `node --test docs/receipt-discovery/tools/` fails with MODULE_NOT_FOUND because the directory is treated as a file.
- **Fix:** the working command is `node --test "docs/receipt-discovery/tools/*.test.mjs"` (quoted glob). Documented in `docs/receipt-discovery/README.md`. Plan 01-16's verification line has the same problem.

**3. [Rule 3 - Blocking] Repository secret scan flagged the test file**
- A test variable named `secret` held a sentinel payload and tripped `check-no-secrets.mjs` (rule secret-assignment). Renamed to `sentinel` (commit `9b3674f`). Scan afterwards: PASS, 362 tracked files.

**4. [Plan vs schema] Redaction marker**
- The plan says the literal `[REDACTED]`; `FIXTURE-SCHEMA.md`, `CAPTURE-CHECKLIST.md` and the fixtures README say `X` of the same length. The schema is authoritative, so INTAKE-FORMAT.md says `X`. No code depends on the marker.

**5. [Plan] "id collision" rule**
- Ids are assigned by the tool in line order, so a collision cannot occur; a line that supplies `id` is rejected as an unknown field (tested). The plan's acceptance count of at least 14 tests is exceeded (28).

**6. [Scope] Fixtures committed in this plan, not in 01-16**
- Plan 01-16 Task 1 commits the generated corpus; the dispatch asked for the fixtures here so the real-corpus test runs. Plan 01-16 re-verifies them.

## Schema gaps (reported, nothing invented)

- No field marks a test-environment receipt (rcpt-003 is marked via vendor, deviceModel and the fixtures README; its receiptType stays `sale`, so it counts in the sale denominator, which it should not).
- `pilot.jurisdiction` accepts one value; the corpus mixes FBiH and RS, so it is `other`, and `pilot.company` says there is no pilot company.
- `capturedAt` is the decode date (2026-12-13), not the receipt date.

## Acceptance checks

- `node --test "docs/receipt-discovery/tools/*.test.mjs"`: 28 tests, 28 pass, 0 fail (includes the Maven GO run and mutation).
- `node docs/receipt-discovery/tools/receipt-intake.mjs --check --intake docs/receipt-discovery/INTAKE-FORMAT.md` exits 1 with `inside the repository`.
- The tool source has no `console.log`; no output call receives a payload variable (asserted by a test).
- `git status --porcelain -- backend/src/test/resources/receipt-fixtures` was empty after the synthetic-corpus tests (they write to temp directories); it is non-empty only for the three intentional substitute fixtures, committed in `6ffd555`.
- No image, intake file or `docs/recepit-samples/` path is tracked (`git ls-files docs/recepit-samples` is empty; the secret scan passes).

## Known Stubs

None.

## Threat Flags

None. (T-01-56 to T-01-59 mitigations are implemented and tested.)

## Self-Check: PASSED

- Files exist: INTAKE-FORMAT.md, tools/receipt-intake.mjs, tools/receipt-intake.test.mjs, index.json, rcpt-001..003.json.
- Commits `0a3ad4b`, `9b3674f`, `6ffd555` are ancestors of HEAD.
