# Intake format

The one hand-off format that carries receipt-collection results into the repository. Collection is human work (D-08). A tool, `docs/receipt-discovery/tools/receipt-intake.mjs`, turns the intake file into the `index.json` manifest and `rcpt-NNN.json` fixtures that `FIXTURE-SCHEMA.md` defines and that the fixture validator and the corpus gate (plan 01-08) accept. Privacy rules (D-09) are enforced by the tool, not by care alone.

## What the intake file is

- A JSON Lines file: UTF-8, one JSON object per line, one receipt per line, blank lines ignored.
- It lives **outside the repository**. The tool refuses an intake path inside the repository (the error says `inside the repository`) before it reads the file.
- It may hold more than the repository may keep (`shop`, `notes`). Those two fields are the human's own bookkeeping and are dropped on ingest; nothing else is ever written that is not in `FIXTURE-SCHEMA.md`.
- The tool assigns the ids `rcpt-001`, `rcpt-002`, ... in line order. An id cannot be supplied, so an id collision cannot occur; a line that tries to supply `id` is rejected as an unknown field.
- Receipt images, photos and PDFs never go into this file or into the repository (D-09).

Commands (run from the repository root):

```
node docs/receipt-discovery/tools/receipt-intake.mjs --check --intake <path>                 # validate, print counts, write nothing
node docs/receipt-discovery/tools/receipt-intake.mjs --check --allow-unjudged --intake <path> # same, judgement fields may be null
node docs/receipt-discovery/tools/receipt-intake.mjs --intake <path> --company <alias> --jurisdiction <FBiH|RS|BD|other> [--out <dir>] [--replace]
```

The tool prints counts and ids only. It never prints a payload, and its error messages name the line and the field, never the value.

## Fields

| Field | Type | Rules |
|-------|------|-------|
| `vendor` | string | Fiscal device vendor, required on every line (also undecoded ones). Write `unknown (...)` when it is not printed; do not guess |
| `deviceModel` | string | Required. `unknown` when not printed |
| `softwareVersion` | string or null | Printed version, else null (or leave out) |
| `receiptType` | string | `sale`, `copy`, `proforma`, `training`, `refund` |
| `paper` | string | `thermal`, `plain`, `electronic` |
| `capturedAt` | string | Calendar date `YYYY-MM-DD` |
| `decoded` | boolean | True exactly when a decoder returned text for the QR |
| `payloadRaw` | string | Decoded lines only: verbatim text, 1 to 4096 characters, no NUL, not image data |
| `redactions` | array of strings | Decoded lines: required, may be empty; names what was redacted |
| `decoder` | string | Decoded lines: required, for example `KScan 0.10.0 android` |
| `decodedOnFirstTry` | boolean | Decoded lines: required |
| `failureReason` | string or null | Undecoded lines: required, one of `qr-absent`, `undecodable`, `url-only`, `opaque-token`, `other` |
| `structured`, `hasTotal`, `hasUniqueId` | boolean or null | Judgement fields (below) |
| `total` | string or null | Total as printed, for example `"12.50"`; a string, never a number |
| `issuerId` | string or null | The seller's tax identifier as it appears in the payload, else null |
| `shop`, `notes` | string | Intake only, dropped on ingest |

Unknown fields are rejected. `structured`, `hasTotal`, `hasUniqueId`, `total` and `issuerId` are judgement fields: the human may leave them null and the plan 01-16 judging step fills them from the payloads (`--allow-unjudged` for the check; writing a corpus requires them to be set on every decoded line).

## Recording a receipt that does not decode

A failure is a line, never a dropped receipt (D-10). Set `decoded` to false and give `failureReason`. Do not supply `payloadRaw` (it is rejected). A second QR reader app is used only to classify the failure as `qr-absent`, `undecodable`, `url-only`, `opaque-token` or `other`; the payload of a failure is not kept. The `vendor` and `receiptType` are still required so the per-vendor go/no-go breakdown includes failures.

## Redaction

- Replace each buyer identifier (buyer tax number, loyalty number, name, card fragment) inside `payloadRaw` with `X` of the same length, as `FIXTURE-SCHEMA.md` and `CAPTURE-CHECKLIST.md` require, and list what was removed in `redactions`.
- Keep the seller's tax identifier. Do not edit any other character: the parser must be tested on the verbatim text.
- The tool rejects a payload that holds a 16-digit run passing the Luhn check (a possible card number); redact it and try again.
- Two lines with an identical `payloadRaw` are rejected (the same receipt scanned twice would skew the sample).
- A payload that is signed or opaque cannot be redacted without breaking it. Do not edit it; record the privacy question in `notes` and decide before real receipts of that kind are committed.

## Hand-over

1. Keep the intake file outside the repository and do not paste payloads into a chat.
2. Run the check command above. Fix every rejected line.
3. Claude judges the decoded lines (plan 01-16), runs the tool in writing mode, and runs the gate.
4. Only the generated fixtures and manifest enter git. Check `git status` before committing.

## Example line (FICTIONAL: invented text, not a real receipt or format)

```
{"vendor":"ExampleVendor","deviceModel":"EX-100","softwareVersion":null,"receiptType":"sale","paper":"thermal","capturedAt":"2026-12-10","decoded":true,"payloadRaw":"FICTIONAL-EXAMPLE;issuer=0000000000000;no=000123;total=12.50;buyer=XXXXXXXXXX","redactions":["buyer tax id"],"decoder":"KScan 0.10.0 android","decodedOnFirstTry":true,"failureReason":null,"structured":true,"hasTotal":true,"hasUniqueId":true,"total":"12.50","issuerId":"0000000000000","shop":"Example shop 1","notes":""}
```
