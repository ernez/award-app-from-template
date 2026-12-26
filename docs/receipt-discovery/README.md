# Receipt discovery (RCPT-08)

The pilot company's real receipt format is unknown today: the Federation QR format is unpublished. Before any parser is designed, 30 to 50 real fiscal receipts are collected, decoded and recorded as fixtures, and a go/no-go decision is taken on whether the QR carries enough data.

This workstream starts now. It gates Phase 3 (the receipt parser) but not the rest of Phase 1 (D-08).

## Kit

| Document | Purpose |
|----------|---------|
| [CAPTURE-CHECKLIST.md](CAPTURE-CHECKLIST.md) | What to collect, the sample mix, the per-receipt record, privacy and redaction rules |
| [DECODING-PROCEDURE.md](DECODING-PROCEDURE.md) | Scanning steps on a physical Android device, recording failures, the go/no-go computation |
| [FIXTURE-SCHEMA.md](FIXTURE-SCHEMA.md) | Authoritative manifest and fixture fields; read by the fixture validator in plan 01-08 |
| [INTAKE-FORMAT.md](INTAKE-FORMAT.md) | The JSON Lines hand-off file kept outside the repository and the ingest tool `tools/receipt-intake.mjs` that turns it into fixtures (run its tests with `node --test --test-concurrency=1 "docs/receipt-discovery/tools/*.test.mjs"`; the Maven end-to-end test is in `tools/receipt-intake.e2e.test.mjs` and needs JDK 21, so CI does not run it, see [docs/CI.md](../CI.md)) |

Where things live:

| Item | Location |
|------|----------|
| Fixtures and manifest (decoded payloads and metadata only) | `backend/src/test/resources/receipt-fixtures/` |
| Raw images, if kept at all | Outside the repository, or `docs/receipt-discovery/raw/` (git-ignored) |
| Format description | [RECEIPT-FORMAT.md](RECEIPT-FORMAT.md) (from the committed fixtures) |
| Go/no-go record and the user's decision | [GO-NO-GO.md](GO-NO-GO.md); consistency test `node --test docs/receipt-discovery/tools/results-docs.test.mjs` (it runs the real gate itself into a temp report, so it needs JDK 21 and is not run by CI; it and `tools/receipt-intake.e2e.test.mjs` both run Maven in `backend/`, so run them one after the other, not at the same time) |
| Corpus (currently a 3-receipt substitute sample, see its README) | `backend/src/test/resources/receipt-fixtures/` |

## Rules in one place

- Decoded payloads and metadata only; never an image, photo, scan or PDF in git (D-09).
- Buyer identifiers are redacted and named in `redactions`; the seller's tax identifier stays.
- A receipt that will not decode stays in the manifest with a failure reason; it is never dropped.
- Go/no-go: decoded AND structured AND total AND unique identifier, over sale-type receipts sampled, against 80 percent (D-10).
- Scanner: KScan 0.10.0 on a physical Android device; iOS is not run (D-11).

## Who does what

| Who | What |
|-----|------|
| The user | Arranges access with the pilot company and the privacy permission, collects the receipts, scans them on a physical Android device, redacts and commits the fixtures |
| Claude | Provides this kit, the fixture validator (plan 01-08) and the scanner test screen (plan 01-10), then writes `RECEIPT-FORMAT.md` and the go/no-go record from the redacted fixtures |

Do not paste real receipt data into a chat. Claude works from the redacted fixtures in the repository.
