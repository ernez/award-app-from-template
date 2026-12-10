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
