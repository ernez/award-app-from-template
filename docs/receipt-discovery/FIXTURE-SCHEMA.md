# Receipt fixture schema (schemaVersion 1)

This document is authoritative. The fixture validator in plan 01-08 and the parser tests in Phase 3 are implemented from it. If a field changes, change this document first and bump `schemaVersion`.

## What may be committed (D-09)

- Decoded QR payloads and metadata only. A fixture is a JSON text file.
- No receipt image, photo, scan or PDF may ever be committed. `.gitignore` blocks common image and PDF extensions under `backend/src/test/resources/receipt-fixtures/` and the folder `docs/receipt-discovery/raw/`; the plan 01-08 validator also rejects any such file.
- Raw images, if you keep them at all, live outside the repository (or in `docs/receipt-discovery/raw/`, which is git-ignored). Never rely on the ignore rule alone: check `git status` before every commit.
- Buyer identifiers are redacted before anything is written to the repository: a buyer tax number, a loyalty or membership number, a person's name, a card number fragment. Each redaction is named in the fixture's `redactions` array.
- The seller's tax identifier is NOT a buyer identifier. It stays in the payload, because Phase 3 must match the receipt issuer to the shopper's company.
- Never invent or "clean up" a payload. `payloadRaw` is the verbatim decoded text, with only the redactions applied (replace the redacted characters with `X` of the same length, so the payload keeps its shape).

## Location and naming

| Item | Path |
|------|------|
| Manifest | `backend/src/test/resources/receipt-fixtures/index.json` |
| Fixture file | `backend/src/test/resources/receipt-fixtures/rcpt-NNN.json` (NNN is three digits, for example `rcpt-017`) |

## Closed vocabularies

| Field | Allowed values |
|-------|----------------|
| `receiptType` | `sale`, `copy`, `proforma`, `training`, `refund` |
| `failureReason` | `qr-absent`, `undecodable`, `url-only`, `opaque-token`, `other` |
| `paper` | `thermal`, `plain`, `electronic` |
| `pilot.jurisdiction` | `FBiH`, `RS`, `BD`, `other` |

Meaning of the failure reasons:

| Value | Meaning |
|-------|---------|
| `qr-absent` | The document carries no QR code at all |
| `undecodable` | A QR is printed but no scanner (the Shopper app scanner and a second reader app) could decode it |
| `url-only` | It decodes, but only to a URL with no receipt data in the text itself |
| `opaque-token` | It decodes to a token or blob that carries no readable fields (total, identifier) |
| `other` | Anything else; explain it in the README log or the commit message |

## Manifest: `index.json`

| Field | Type | Rules |
|-------|------|-------|
| `schemaVersion` | integer | Always `1` for this version |
| `pilot` | object | Required |
| `pilot.company` | string | Company name or an alias; no personal data |
| `pilot.jurisdiction` | string | One of the jurisdiction values above |
| `receipts` | array | One entry per sampled receipt, **including receipts whose QR did not decode** |

Each `receipts[]` entry:

| Field | Type | Rules |
|-------|------|-------|
| `id` | string | `rcpt-` plus three digits; unique in the manifest |
| `vendor` | string | Fiscal device vendor. Required for every entry, including undecoded ones, so the per-vendor go/no-go breakdown can include failures |
| `receiptType` | string | One of the receipt types |
| `decoded` | boolean | `true` when a QR payload was decoded and committed as a fixture |
| `file` | string or null | The fixture file name (for example `rcpt-017.json`), or `null` |
| `failureReason` | string or null | `null` or one of the failure reasons |
| `structured` | boolean or null | Payload has parseable fields; `null` when not decoded |
| `hasTotal` | boolean or null | Payload yields a total amount; `null` when not decoded |
| `hasUniqueId` | boolean or null | Payload yields an identifier unique to this receipt; `null` when not decoded |

Consistency rules (the validator enforces them):

1. `decoded: true` requires a non-null `file`, a `null` `failureReason`, and non-null `structured`, `hasTotal`, `hasUniqueId`.
2. `decoded: false` requires a `null` `file`, a non-null `failureReason`, and `null` for `structured`, `hasTotal`, `hasUniqueId`.
3. Every `file` named in the manifest exists; every `rcpt-NNN.json` in the folder is named in the manifest.
4. The `id` inside a fixture equals the manifest entry's `id`; `receiptType` and `vendor` equal the manifest's.

## Fixture file: `rcpt-NNN.json`

| Field | Type | Rules |
|-------|------|-------|
| `id` | string | Same as the manifest entry |
| `payloadRaw` | string | Verbatim decoded QR text, non-empty, redacted only of buyer identifiers |
| `redactions` | array of strings | Names what was redacted (for example `buyer tax id`); empty array when nothing needed redacting |
| `capturedAt` | string | ISO date, `YYYY-MM-DD` |
| `vendor` | string | Fiscal device vendor |
| `deviceModel` | string | Fiscal device model |
| `softwareVersion` | string or null | Printed software version, or `null` |
| `receiptType` | string | Must equal the manifest's value |
| `paper` | string | `thermal`, `plain` or `electronic` |
| `scanner` | object | Required |
| `scanner.decoder` | string | For example `KScan 0.10.0 android` |
| `scanner.decodedOnFirstTry` | boolean | Whether the first attempt succeeded |
| `expect` | object | Required; what the Phase 3 parser is expected to find |
| `expect.structured` | boolean | Same meaning as in the manifest; must match it |
| `expect.hasTotal` | boolean | Same; must match the manifest |
| `expect.hasUniqueId` | boolean | Same; must match the manifest |
| `expect.total` | string or null | The total as printed on the paper, for example `"12.50"`; `null` if unknown. A string, never a float |
| `expect.issuerId` | string or null | The seller's tax identifier as it appears in the payload; `null` if unknown |

## Illustrative excerpt (FICTIONAL, made up for this document, not a real receipt)

Manifest excerpt:

```json
{
  "schemaVersion": 1,
  "pilot": { "company": "Example Shop d.o.o.", "jurisdiction": "other" },
  "receipts": [
    { "id": "rcpt-001", "vendor": "ExampleVendor", "receiptType": "sale", "decoded": true,
      "file": "rcpt-001.json", "failureReason": null,
      "structured": true, "hasTotal": true, "hasUniqueId": true },
    { "id": "rcpt-002", "vendor": "ExampleVendor", "receiptType": "sale", "decoded": false,
      "file": null, "failureReason": "undecodable",
      "structured": null, "hasTotal": null, "hasUniqueId": null }
  ]
}
```

Fixture `rcpt-001.json` (the payload is invented text, not any real fiscal format):

```json
{
  "id": "rcpt-001",
  "payloadRaw": "FICTIONAL-EXAMPLE;issuer=0000000000000;no=000123;total=12.50;buyer=XXXXXXXXXX",
  "redactions": ["buyer tax id"],
  "capturedAt": "2026-12-10",
  "vendor": "ExampleVendor",
  "deviceModel": "EX-100",
  "softwareVersion": null,
  "receiptType": "sale",
  "paper": "thermal",
  "scanner": { "decoder": "KScan 0.10.0 android", "decodedOnFirstTry": true },
  "expect": { "structured": true, "hasTotal": true, "hasUniqueId": true,
              "total": "12.50", "issuerId": "0000000000000" }
}
```
