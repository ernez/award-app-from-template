# Go/no-go record (RCPT-08, D-10)

**Status: the gate verdict is INVALID, which is neither GO nor NO-GO.** The corpus is a substitute sample of three receipts (pilot-company access was not arranged, plan 01-03 Task 2 BLOCKED), far below the minimum of 30 receipts and 20 sales. The tooling reports this honestly as a shortfall; it is not a failure of the tooling. The rate below is shown for transparency and must not be read as a result about a pilot company. The human decision is recorded in `## Decision`: go (FBiH), decided by the user on 2026-12-13 with the risks listed there.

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
| rcpt-001, rcpt-002 | hasUniqueId true | The device id plus receipt counter is the kind of combination the criterion names, so it was judged true. It is borderline because the FBiH document rulebook (Clan 17) confirms that the counter wraps to 0 after 999999, so the pair alone is not unique over time (the date and time and the total in the same QR complete the key, so the judgment is kept, and the fixtures are unchanged), and because the pair is unsigned and forgeable (a separate problem from the criterion, see below) | 0 of 3 (0.0 %) if both are judged false |
| rcpt-003 | structured, hasTotal, hasUniqueId false | The total (and a signature-sized block) can be found in the bytes only by reverse-engineering an undocumented layout | 3 of 3 (100.0 %) if all three are judged true |

Not a judgment about the rate but a finding that the criterion does not capture: the FBiH QR is unsigned text. A receipt that qualifies by the criterion (decoded, structured, total, unique id) can still be forged, so the rate says nothing about whether the amount is trustworthy. See `RECEIPT-FORMAT.md`, section "What a ReceiptParser and ReceiptVerifier must therefore do".

## Decoder evidence

- Decoder used: zxing-cpp 3.2.2 through Python, offline, on photos of the receipts. Decoded on the first try for all three (the second FBiH photo was upside down and creased and still decoded). This is not evidence about KScan.
- KScan 0.10.0 on a physical Android device (the decoder the project ships): NOT RUN. No Android device is attached (plan 01-10 left the same step NOT RUN), and no pilot receipts exist. Whether KScan reads thermal paper reliably is UNVERIFIED; the CameraX plus ML Kit fallback was not needed because there is no device evidence either way.
- Thermal paper problems: none observed by zxing-cpp on the photos; the photos are not a camera-preview test.
- iOS scanning was not run (macOS only, and no device); the decoder evidence is not iOS evidence either.

## Regulation findings and the no-go trigger

Three rulebooks were supplied after the sample was decoded (two FBiH, one RS; kept outside version control, cited in `RECEIPT-FORMAT.md`, section "Regulatory background"). They change the evidence on the no-go trigger of success criterion 4 but not the verdict.

- **No-go trigger of success criterion 4 ("Federation receipts carry no parseable QR"): NOT met.** The FBiH document rulebook (Clan 31) requires a QR on every fiscal receipt and every refund receipt, holding exactly four items: the fiscal module number (IBFM), the receipt number, the date and time of issue and the total including tax. Two of two real FBiH samples decoded and parse into those four fields. The sample is still two receipts from one shop, so this rests mainly on the regulation, not on a corpus.
- **The verdict INVALID stands.** The corpus is 3 receipts, 3 sales, against the minimum of 30 and 20. The regulation does not change the computation, and no figure above was altered.
- **Verification and forgeability are an explicit Phase 3 design blocker.** The FBiH QR is unsigned plain text. The printed 32-character code is an MD5 hash (FBiH systems rulebook, Clan 9 stav 5), an unkeyed hash that is not in the QR and whose inputs are not specified in the supplied texts: it can neither be verified by us nor does it prove authenticity. A QR can therefore be printed with any total, and the "amount cannot be edited by the shopper" guarantee needs an independent check that is not yet established.
- **The dedupe key is weaker than assumed.** The receipt counter wraps to 0 after 999999 (Clan 17) and the refund receipt has its own independent counter, so (device id, counter) is not unique over time; the key must also include the date and time and the total. A refund receipt has a QR of identical shape with no type field, so even then a refund cannot be told from a sale from the QR alone. Where the receipt type comes from is an open design question (a shopper-supplied type is manipulable).
- **Risk: regime change.** The supplied FBiH rulebooks are the old fiscal-device regime. Earlier research (not confirmed from these texts) indicates the new Law on Fiscalization of Transactions (Sl. novine FBiH 9/2026) has applied since February 2026, and its secondary regulations on receipt format were not supplied. The QR content and the printed code may change during the transition.
- **RS: nothing new about the sample.** The supplied RS rulebook is issued under the old Law on Fiscal Cash Registers (Sl. glasnik RS 69/07) and has no QR rules (0 matches in Latin or Cyrillic spellings). It does not describe `rcpt-003`, a TaxCore PFR receipt. The RS format stays documented by one test-environment sample.

## Verdict

Verdict: INVALID

## Decision

Decision: go (FBiH)

**Decided by the user on 2026-12-13** (plan 01-16 Task 3, a blocking-human gate; Claude did not decide it): proceed to design the parser from `RECEIPT-FORMAT.md` on the Federation of Bosnia and Herzegovina format.

The user chose `go` against Claude's recommendation (`collect-more`) and against the gate verdict (INVALID: three receipts, minimum 30 with 20 sales). That is a recorded acceptance of the following risks, which Phase 3 planning must carry as explicit blockers or acceptance criteria and not drop:

1. **Sample size.** Three receipts (two real FBiH receipts from one shop, one RS test-environment receipt) are not a sample. The 80 percent rule (D-10) has not been evaluated on real pilot data. Collect at least 30 receipts (at least 20 sales) from the pilot company before the pilot, and re-run `ReceiptCorpusGateTest`; a NO-GO or INVALID result then reopens this decision.
2. **Unsigned, forgeable QR.** The FBiH QR carries device id, counter, date-time and total with no signature. Without an independent verification step (Tax Administration lookup or equivalent) the core guarantee "the amount cannot be edited" is not achievable for FBiH. Phase 3 must settle verification first.
3. **Dedupe key.** The receipt counter wraps after 999999 and sale and refund counters are independent, so the key must include device id, counter, date-time and total.
4. **Refund detection.** The QR has no receipt-type field, so a refund receipt cannot be told from a sale by the QR. Where the type comes from is an open design question.
5. **Regulation transition.** The supplied FBiH rulebooks are the old fiscal-device regime; the new Law on Fiscalization of Transactions (Sl. novine FBiH 9/2026) and its receipt-format regulation were not supplied and may change the format.
6. **Unrun checks.** KScan on thermal paper on a physical Android device is NOT RUN. The RS format (current regulation, production host, buyer data in the signed blob) is undecided; this decision covers FBiH only.

The three options of plan 01-16 Task 3 as they stood, kept for the record:

1. `go`: proceed to design the parser from `RECEIPT-FORMAT.md`. Not supported by the evidence: three receipts are not a sample, and the FBiH QR cannot prove authenticity or amount without a verification step that is not yet established (the printed MD5 code does not provide it).
2. `no-go-change-pilot`: change the pilot location or company (for example to Republika Srpska) before planning Phase 3. Not supported either: the rate is not computable on this sample; the RS sample is a test-environment receipt with an opaque blob, and the supplied RS rulebook has no QR rules. The FBiH no-go trigger (no parseable QR) is not met.
3. `collect-more`: collect more receipts first. This is what the INVALID verdict points to.

Claude's recommendation at the time (not followed; the next actions below still apply as pre-pilot and Phase 3 prerequisites):

- Collect at least 30 receipts including at least 20 sales across several fiscal device vendors, shops, days and paper conditions, plus copies, proformas, training and refund documents if available (RCPT-04 and the refund rule need them).
- Obtain the new FBiH technical regulation on receipt format under the Law on Fiscalization of Transactions (Sl. novine FBiH 9/2026) and check whether the four-item QR and the printed code are kept; the supplied rulebooks are the old fiscal-device regime.
- Obtain the current RS regulation or technical guide for fiscal receipts and their verification, and the TaxCore documentation of the verification URL; the supplied RS rulebook (Sl. glasnik RS 69/07) has no QR rules.
- Verify the FBiH QR against the Tax Administration verification service: whether a lookup exists, what it needs (device id, counter, date and time, total) and what it returns. The printed 32-character code is an MD5 hash with unspecified inputs and cannot be used as proof. This decides whether the "amount cannot be edited" guarantee is achievable in FBiH.
- Settle where the receipt type (sale or refund) comes from, since the QR has none and the sale and refund counters are independent; include real refund receipts and duplicates in the collection to see their QR.
- Confirm the production RS TaxCore verification host and the layout of the `vl` blob, and decide the buyer-data privacy question for real RS receipts.
- Scan on a physical Android device with the Shopper scanner test screen to settle KScan on thermal paper (D-11).
