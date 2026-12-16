---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 16
subsystem: receipt-discovery
tags: [receipt-format, go-no-go, fixtures, fbih, taxcore, decision-checkpoint]
status: complete except human decision

requires:
  - phase: 01-foundations-sign-in-and-receipt-discovery
    provides: "corpus validator and gate (plan 01-08), intake tool and the 3-receipt substitute corpus (plan 01-14)"
provides:
  - "docs/receipt-discovery/RECEIPT-FORMAT.md: format findings for FBiH and RS TaxCore, field tables, parser and verifier requirements, open questions"
  - "docs/receipt-discovery/GO-NO-GO.md: computation, per vendor, failures, borderline judgments, decoder evidence, verdict INVALID, decision PENDING"
  - "docs/receipt-discovery/tools/results-docs.test.mjs: 12 tests tying the documents to the corpus and the gate report, with mutations"
affects: [phase-3-receipt-parser, RCPT-02, RCPT-04, RCPT-08]

actuals:
  tokens: 14000
  tasks: 2
  commits: 1
plan_head_before: 6e98f361b1c1b5c392dbd5d678f457b11d041fd1
plan_head_after: d7b4e850385e234d7b4a4617370bdeb50335c318

tech-stack:
  added: []
  patterns:
    - "A documentation consistency test that parses sections of Markdown, compares figures with the gate report, and rejects any pasted payload (whole, or more than 80 characters of one)"

key-files:
  created:
    - docs/receipt-discovery/RECEIPT-FORMAT.md
    - docs/receipt-discovery/GO-NO-GO.md
    - docs/receipt-discovery/tools/results-docs.test.mjs
  modified:
    - docs/receipt-discovery/README.md

key-decisions:
  - "Task 3 (go / no-go-change-pilot / collect-more) is NOT decided: it is a blocking-human gate. GO-NO-GO.md records 'Decision: pending' and the three options"
  - "The gate verdict is INVALID (shortfall), recorded as such; it is not rounded to GO or NO-GO"

requirements-completed: []

completed: 2026-12-13
---

# Phase 1 Plan 16: Receipt format and go/no-go record Summary

**The receipt format is described for the two jurisdictions seen (FBiH unsigned four-field QR, RS TaxCore opaque signed URL blob) and the gate verdict is INVALID on a 3-receipt substitute sample; the human go / no-go / collect-more decision is pending and RCPT-08 stays open.**

## Gate result (exact)

Command run: `cd backend && ./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true` (also with `-Dreceipt.corpus.dir=src/test/resources/receipt-fixtures`).

- Surefire: 1 test run, 1 failure, 0 skipped (the gate executed; it fails because the corpus is too small). Message: "Expecting value to be true but was false".
- Report (`backend/target/receipt-corpus-report.md`): receipts in the manifest 3; sale-type receipts sampled (denominator) 3; qualifying sale receipts (numerator) 2; rate 66.7 % (go line 80 %); per vendor: "unknown (POS software printed: SPIN Tuzla)" 2 of 2, "unknown (TaxCore test environment)" 0 of 1; failures: `rcpt-003` incomplete.
- Gate: **Verdict: INVALID**; Shortfall: only 3 receipts in the manifest, at least 30 required (short by 27); Shortfall: only 3 sale-type receipts, at least 20 required (short by 17).
- The fixtures themselves validated without a violation: `ReceiptFixtureManifestTest` 59 tests, 0 failures, 0 skipped.
- Plan 01-16's verification line (`... ReceiptFixtureManifestTest,CorpusStatsTest,ReceiptCorpusGateTest ... && test -s report`) is therefore NOT passing, and cannot pass on this sample: "an INVALID verdict, a shortfall of receipts or sales" is a failure condition of that verification. This is reported, not worked around.

## Findings carried into RECEIPT-FORMAT.md (verified against the photos and payloads)

1. **FBiH**: plain unsigned text `IBFM*BF*DD.MM.YYYY. HH:MM*TOTAL`; device id, receipt counter, date and time (minutes, no zone), total (decimal comma). All four values match the printed paper. Absent from the QR: seller JIB/PIB, any signature or security code (the 32-character hexadecimal code under the QR is not in it), receipt type, items. Consequence: anyone can print a QR with any total, so the parse-only verifier cannot give the "amount cannot be edited / receipt is real" guarantee for FBiH; the dedupe key candidate (device id plus counter) is itself forgeable and can be burned by a first wrong submission; the issuer-belongs-to-the-company check cannot come from the QR and needs a registered device id per company or a verification service.
2. **RS TaxCore**: `https://<host>/v/?vl=<percent-encoded base64 of a 575-byte blob>`; the host here is a TEST host (`intgv3-01.test.taxcore.dti.rs`); the production host is unknown and a host from a QR is never fetched (SSRF rule). Byte-level layout is inference from one sample compared with the paper: byte 0 is 3, 16 ASCII characters equal the printed PFR id, an int64 equals the printed total times 10000, a millisecond timestamp equals the printed PFR time, a length-prefixed buyer id equals the printed value, then about 272 unreadable bytes and a signature-sized 256-byte block. The printed receipt counter `46/50` was searched for and not found.
3. **Buyer data** inside the RS opaque blob cannot be redacted without breaking the signature: a privacy decision is needed before real RS receipts are stored (here the value is a test 123).
4. **Sample size** is far below the minimum (30 receipts, 20 sales), so INVALID is the honest result.

## Task outcomes

| Task | Outcome |
|------|---------|
| 1. Judge intake, ingest, run the gate | Done in plan 01-14 (judged intake outside the repository; re-ingest with `--replace` produced byte-identical fixtures, `git status` unchanged). Gate run here: INVALID, see above. No image, intake or judged file is tracked (`git ls-files` for images and `docs/recepit-samples` is empty; secret scan PASS over 366 tracked files). |
| 2. RECEIPT-FORMAT.md, GO-NO-GO.md, consistency test | Done, commit `d7b4e85`. `node --test docs/receipt-discovery/tools/results-docs.test.mjs`: 12 tests, 12 pass (2 consistency tests plus 10 mutation tests: vendor heading removed, rate, denominator, qualifying count, verdict, pasted payload, more than 80 characters of a long payload, non-qualifying sale dropped from Failures, failure reason missing, missing Decision section, wrong corpus directory). Whole `node --test "docs/receipt-discovery/tools/*.test.mjs"`: 39 pass, 0 fail. |
| 3. Decision go / no-go-change-pilot / collect-more | **NOT DECIDED. Awaiting the user** (blocking-human). GO-NO-GO.md `## Decision` says `Decision: pending`, marked PENDING USER DECISION, with the three options and a recommendation (collect-more) that is explicitly not a decision. |

## Deviations from Plan

**1. [Process] Adapted inputs.** The plan expects a user intake file of 30 to 50 device-scanned receipts. The input is three user photos decoded offline with zxing-cpp (see plan 01-14). Everything stated about decoder behaviour is about zxing-cpp on photos; KScan on a device, thermal paper, and iOS are all NOT RUN.

**2. [Rule 1 - Bug] Plan test commands.** `node --test docs/receipt-discovery/tools/` fails on Node 22 (directory form); the glob form is used and documented. The plan's gate verification expects a pass; with this sample the gate correctly fails with INVALID.

**3. [Rule 2 - Missing critical] Stricter pasted-payload rule.** The plan only forbids strings longer than 80 characters from a payload; the FBiH payloads are 39 characters, so that rule alone would allow pasting them whole. The test also fails when a complete payload appears.

**4. [Rule 2 - Robustness] Wrong-report guard.** The intake tool's synthetic end-to-end run writes the same `backend/target/receipt-corpus-report.md`, which would silently feed synthetic figures to the consistency test. The test now fails when the report is not for the committed corpus directory (mutation-tested). Re-run the gate after running the intake tool tests.

**5. [Schema gaps reported, not invented]** No field marks a test-environment receipt (rcpt-003 counts as a sale in the denominator though it is not a purchase); `pilot.jurisdiction` takes one value but the sample is FBiH plus RS (recorded as `other`); `capturedAt` is the decode date. See the fixtures README.

## Not run

- KScan decoding on a physical Android device (no device): NOT RUN. KScan on thermal paper: UNVERIFIED. CameraX/ML Kit fallback: not needed on any evidence.
- iOS scanning: NOT RUN.
- Any verification of the FBiH QR against the Tax Administration, any verification-service call for the RS blob, and any confirmation of the RS production host: NOT DONE (listed as next actions).
- Pilot-company access and privacy permission: NOT DONE (plan 01-03 blocked).

## Requirements

RCPT-08 stays OPEN (pending). It is not marked complete: there is no pilot corpus and no recorded decision.

## Known Stubs

None.

## Threat Flags

None. T-01-60 (payloads in documents) is mitigated by the consistency test; T-01-61 (rate rounding) by the conservative judgments, the borderline table with the alternative rates and figures tied to the gate report; T-01-62 (skipped or invalid gate recorded as a pass) by recording INVALID with the Surefire failure; T-01-63 (auto-approved decision) by not deciding.

## Self-Check: PASSED

- `RECEIPT-FORMAT.md`, `GO-NO-GO.md`, `results-docs.test.mjs` exist; commit `d7b4e85` is an ancestor of HEAD; `GO-NO-GO.md` carries `Verdict: INVALID` and `Decision: pending`.
