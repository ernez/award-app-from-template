# Receipt fixtures

Decoded fiscal receipt QR payloads and their metadata, used as parser test fixtures (RCPT-08). Nothing here is
production data, and nothing here may identify a buyer.

## What belongs in this directory

- `index.json`: the manifest. One entry per sampled receipt, including receipts whose QR did not decode.
- `rcpt-NNN.json`: one fixture per decoded receipt (`NNN` is three digits).
- This `README.md`.

Nothing else. The schema, the closed vocabularies and the redaction rules are in
[`docs/receipt-discovery/FIXTURE-SCHEMA.md`](../../../../../docs/receipt-discovery/FIXTURE-SCHEMA.md) (that document is
authoritative). The decoding steps are in `docs/receipt-discovery/DECODING-PROCEDURE.md`.

## Forbidden

- Receipt images, photos, scans and PDFs (D-09). `.gitignore` blocks the common extensions and the validator rejects
  any such file, but check `git status` before every commit.
- Buyer identifiers (tax number, loyalty or membership number, name, card number fragment). Redact them in
  `payloadRaw` with `X` of the same length and name each redaction in `redactions`.
- Any field the schema does not define, and any file not named above.

## Checking the corpus

The validator and the go/no-go computation are test code under
`backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/`.

- Every build: `ReceiptFixtureManifestTest` validates this directory when `index.json` exists, and reports the
  check as skipped while no real corpus is committed.
- The gate, run when the collection is finished (plan 01-16):

  ```
  (cd backend && ./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true)
  ```

  It requires at least 30 receipts and at least 20 sale-type receipts, prints GO or NO-GO against the 80 percent line
  and writes `backend/target/receipt-corpus-report.md` (not committed). Without `-Dreceipt.corpus.gate=true` the test
  is skipped, which is not a pass. `-Dreceipt.corpus.dir=<path>` points the gate at another directory.

## Current contents (log)

This is a **substitute sample, not the pilot corpus**: pilot-company access was not arranged (plan 01-03, Task 2
BLOCKED). Three receipts supplied by the user were decoded offline from photos with zxing-cpp 3.2.2 (Python), not
scanned with KScan on a device; the photos themselves are never committed (D-09).

| Id | What it is | Notes |
|----|------------|-------|
| `rcpt-001`, `rcpt-002` | Two real FBiH fiscal receipts (thermal paper, printed software "SPIN Tuzla", fiscal device vendor and model not printed) | Plain unsigned text QR; no buyer data in the payload, nothing redacted |
| `rcpt-003` | One Republika Srpska TaxCore **TEST-environment** receipt (a published example, not a real purchase, not a real fiscal device) | Verification URL with an opaque signed blob; a buyer id inside the blob cannot be redacted without breaking it, and here it is a test value |

Schema gaps recorded for the schema owner (`FIXTURE-SCHEMA.md` is closed, nothing was invented):

- There is no field that marks a test-environment receipt. `rcpt-003` is marked in the manifest `vendor` and the
  fixture `deviceModel` strings and in this file. Its `receiptType` is `sale` because the document printed is a sale
  (`ПП`); it therefore counts in the go/no-go sale denominator, which it should not (it is not a real purchase).
- `pilot.jurisdiction` takes one value; this corpus mixes FBiH and RS and has no pilot company, so it is `other`.
- `capturedAt` is the date the payload was decoded (2026-12-13), not the receipt date (which is inside the payload).
