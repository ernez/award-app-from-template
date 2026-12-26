# Receipt capture checklist

Use this from day one. It needs no code. The goal is 30 to 50 real fiscal receipts from the pilot company, recorded the same way every time so the decoded payloads can become test fixtures for the Phase 3 parser (RCPT-08).

## Before you start

- [ ] The pilot company has agreed that receipts may be scanned and that their decoded payloads may be kept in the project repository with buyer identifiers redacted. Informal written confirmation (a message or email) is enough. Do not start without it.
- [ ] You know the pilot jurisdiction (`FBiH`, `RS`, `BD` or `other`) and, if possible, which fiscal device vendors the shops use.
- [ ] A physical Android device is available for the scanning step (see `DECODING-PROCEDURE.md`). The Shopper app scanner test screen arrives with plan 01-10; until then, collect and photograph nothing into the repository: just gather the paper receipts and note the per-receipt record below. If you want a head start, you may also scan with any QR reader app and write down the text, but record that reader as the decoder.
- [ ] You know where raw images, if you keep any, will live: outside the repository, or in `docs/receipt-discovery/raw/` (git-ignored).
- [ ] You have read `FIXTURE-SCHEMA.md` so you know what is recorded and what is never committed.

## Sample mix

Target 30 to 50 receipts, of which at least 20 are sales (`sale`). Spread them across:

- fiscal device vendors (as many different ones as the pilot company has);
- fiscal device models;
- days (not all from one afternoon);
- shops (not all from one till);
- paper condition: fresh, folded, faded, small print.

In addition, collect as many copy (`copy`), proforma (`proforma`), training (`training`) and refund (`refund`) documents as you can obtain. They feed RCPT-04 later. They are recorded in the manifest like any other receipt but are outside the go/no-go denominator, which counts sale-type receipts only.

Do not drop a receipt because it looks bad or its QR is hard to scan. A receipt that will not decode is data and stays in the manifest as a failure.

## Per-receipt record

Write these down for every receipt, decoded or not:

| Field | Notes |
|-------|-------|
| Receipt id | Next free `rcpt-NNN` |
| Fiscal device vendor | Required, even if the QR does not decode |
| Fiscal device model | As printed |
| Software version | If printed, else none |
| Receipt type | `sale`, `copy`, `proforma`, `training`, `refund` |
| Paper | `thermal`, `plain`, `electronic` |
| Shop | Name or alias (kept in your private notes, not required in the fixture) |
| Date | Capture date, ISO `YYYY-MM-DD` |
| Total as printed | For `expect.total` (string, for example `12.50`) |
| Seller tax identifier as printed | For `expect.issuerId` |

The decode result (decoded or failure reason, first-try or not, decoder used) is recorded by following `DECODING-PROCEDURE.md`.

## Privacy and redaction

- Take only receipts the pilot company agrees to share.
- Never keep another customer's personal data. If a receipt shows a buyer, a card fragment, a loyalty number or a name, treat it as personal data.
- Write the decoded payload only. Never commit an image, photo, scan or PDF of a receipt (D-09). The repository ignores common image and PDF extensions in the fixtures folder, but do not rely on that: check `git status` before every commit.
- Redact buyer identifiers in `payloadRaw` before saving it in the repository: a buyer tax number, a loyalty or membership number, a name, a card fragment. Replace characters with `X` of the same length so the payload keeps its shape, and name every redaction in the fixture's `redactions` array.
- Do not redact the seller's tax identifier. Phase 3 needs it to match the receipt to the shopper's company.
- When unsure whether something is a buyer identifier, redact it and say so in `redactions`.
- Review every fixture yourself before committing it (plan 01-14 repeats this check).
- Do not paste real receipt data into a chat with Claude or any online service. Claude writes the format document later from the redacted fixtures in the repository.
