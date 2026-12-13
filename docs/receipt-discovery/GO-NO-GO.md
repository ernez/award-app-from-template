# Go/no-go record (RCPT-08, D-10)

**Status: the gate verdict is INVALID, which is neither GO nor NO-GO.** The corpus is a substitute sample of three receipts (pilot-company access was not arranged, plan 01-03 Task 2 BLOCKED), far below the minimum of 30 receipts and 20 sales. The tooling reports this honestly as a shortfall; it is not a failure of the tooling. The rate below is shown for transparency and must not be read as a result about a pilot company. The human decision is PENDING (see `## Decision`).

## Computation

Formula (DECODING-PROCEDURE.md, D-10): the rate is the number of sale-type receipts that decoded AND are structured AND have a total AND a unique identifier, divided by the number of sale-type receipts sampled, compared with the 80 percent line. Undecoded sales stay in the denominator. Figures copied from the gate report `backend/target/receipt-corpus-report.md`, produced by `(cd backend && ./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true)`:

- Receipts in the manifest: 3
- Denominator: 3
- Qualifying: 2
- Rate: 66.7 % (go line 80 %)
- Shortfall: only 3 receipts in the manifest, at least 30 required (short by 27)
- Shortfall: only 3 sale-type receipts, at least 20 required (short by 17)

The Surefire run of `ReceiptCorpusGateTest` executed (1 test run, not skipped) and failed with "Expecting value to be true but was false" because the corpus is too small; the fixtures validated without violation. Plan 01-16's verification line asks for a passing gate; it does not pass, by design of the gate, because the verdict is INVALID.

One of the three sales, `rcpt-003`, is a TaxCore TEST-environment receipt, not a real purchase. The closed fixture schema has no way to mark it (schema gap), so it counts as a sale. Without it the figures would be 2 of 2 (100 %), which is meaningless on two receipts from one shop.

## Per vendor

| Vendor (as in the manifest) | Sampled | Decoded | Qualifying | Rate |
|-----------------------------|---------|---------|------------|------|
| unknown (POS software printed: SPIN Tuzla) | 2 | 2 | 2 | 100.0 % |
| unknown (TaxCore test environment) | 1 | 1 | 0 | 0.0 % |

The fiscal device vendor is not printed on any of the three receipts, so these rows are by printed software name and test-environment host, not by device vendor. A per-vendor breakdown across real vendors is not possible yet.

## Failures

No receipt failed to decode, so no failure reason (of the five in the schema) applies and none is recorded.

Sale receipts that decoded but do not qualify:

| Id | Failed criteria | Why |
|----|-----------------|-----|
| rcpt-003 | structured, hasTotal, hasUniqueId (all false) | The payload is a URL whose only parameter is an opaque signed binary blob; no field is readable from the text. A reverse-engineered reading is described in `RECEIPT-FORMAT.md` but is inference and is not counted |

## Borderline judgments

Judgments were applied with the conservative rule (when not clear-cut choose false and do not round up to reach the line).

| Id | Judgment | Reason | Rate if judged the other way |
|----|----------|--------|------------------------------|
| rcpt-001, rcpt-002 | hasUniqueId true | The device id plus receipt counter is the kind of combination the criterion names, so it was judged true. It is borderline because two receipts cannot show that the counter never resets, and because the pair is unsigned and forgeable (a separate problem from the criterion, see below) | 0 of 3 (0.0 %) if both are judged false |
| rcpt-003 | structured, hasTotal, hasUniqueId false | The total (and a signature-sized block) can be found in the bytes only by reverse-engineering an undocumented layout | 3 of 3 (100.0 %) if all three are judged true |

Not a judgment about the rate but a finding that the criterion does not capture: the FBiH QR is unsigned text. A receipt that qualifies by the criterion (decoded, structured, total, unique id) can still be forged, so the rate says nothing about whether the amount is trustworthy. See `RECEIPT-FORMAT.md`, section "What a ReceiptParser and ReceiptVerifier must therefore do".

## Decoder evidence

- Decoder used: zxing-cpp 3.2.2 through Python, offline, on photos of the receipts. Decoded on the first try for all three (the second FBiH photo was upside down and creased and still decoded). This is not evidence about KScan.
- KScan 0.10.0 on a physical Android device (the decoder the project ships): NOT RUN. No Android device is attached (plan 01-10 left the same step NOT RUN), and no pilot receipts exist. Whether KScan reads thermal paper reliably is UNVERIFIED; the CameraX plus ML Kit fallback was not needed because there is no device evidence either way.
- Thermal paper problems: none observed by zxing-cpp on the photos; the photos are not a camera-preview test.
- iOS scanning was not run (macOS only, and no device); the decoder evidence is not iOS evidence either.

## Verdict

Verdict: INVALID

## Decision

Decision: pending

**PENDING USER DECISION.** Claude does not decide this (a blocking-human gate, never auto-approved). The three options of plan 01-16 Task 3, with the facts above:

1. `go`: proceed to design the parser from `RECEIPT-FORMAT.md`. Not supported by the evidence: three receipts are not a sample, and the FBiH QR cannot prove authenticity or amount without a verification step that is not yet established.
2. `no-go-change-pilot`: change the pilot location or company (for example to Republika Srpska) before planning Phase 3. Not supported either: the rate is not computable on this sample; the RS sample is a test-environment receipt with an opaque blob.
3. `collect-more`: collect more receipts first. This is what the INVALID verdict points to.

Recommendation (not a decision): collect-more, with these next actions:

- Collect at least 30 receipts including at least 20 sales across several fiscal device vendors, shops, days and paper conditions, plus copies, proformas, training and refund documents if available (RCPT-04 and the refund rule need them).
- Verify the FBiH QR against the Tax Administration verification service: whether a lookup exists, what it needs (device id, counter, total, the printed 32-character code) and what it returns. This decides whether the "amount cannot be edited" guarantee is achievable in FBiH.
- Confirm the production RS TaxCore verification host and the layout of the `vl` blob, and decide the buyer-data privacy question for real RS receipts.
- Scan on a physical Android device with the Shopper scanner test screen to settle KScan on thermal paper (D-11).
