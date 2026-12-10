# Decoding procedure

How each collected receipt turns into a manifest entry and, when its QR decodes, a fixture file. Field names and rules are in `FIXTURE-SCHEMA.md`; what to collect is in `CAPTURE-CHECKLIST.md`.

## Decoding with the Shopper scanner test screen

The decoder under test is KScan 0.10.0 behind the project's `QrScanner` interface (D-11). Scan on a physical Android device, not an emulator, because camera focus and thermal-paper contrast are what is being tested. iOS is not covered here and is reported as not run.

1. Install the Shopper app build that contains the scanner test screen (plan 01-10) on the Android device.
2. Open the scanner test screen. Hold the receipt flat, in good light, at a normal reading distance. Make the first attempt a plain one and note whether it decoded on that first try (`scanner.decodedOnFirstTry`).
3. Copy the decoded text exactly as shown. It is the verbatim `payloadRaw`. Do not retype by eye if the screen offers a copy action; copy it into a text file on your own machine, not into a chat.
4. Record the decoder per receipt: `KScan 0.10.0 android` (or the reader app's name if you used a different one, with its version).
5. Open the payload and judge three things, writing the answers as booleans:
   - `structured`: the payload has parseable fields (not a lone URL, not an opaque blob);
   - `hasTotal`: a total amount can be read from it;
   - `hasUniqueId`: an identifier unique to this receipt can be read from it (for example a receipt number or a signature).
   Put the total as printed on the paper into `expect.total` and the seller tax identifier into `expect.issuerId`.
6. Redact buyer identifiers in the payload (see the Privacy and redaction section of the checklist) and list each redaction in `redactions`.
7. Create `rcpt-NNN.json` and add the manifest entry in `index.json` with `decoded: true`. Each scan result is therefore recorded as an `index.json` entry and, when decoded, a fixture file.
8. Run the validator once plan 01-08 provides it. Until then, check the consistency rules in `FIXTURE-SCHEMA.md` by hand.

Worked example (FICTIONAL, invented text, not a real receipt or format): the first sale receipt `rcpt-001` from a made-up vendor "ExampleVendor" scans on the first try and shows `FICTIONAL-EXAMPLE;issuer=0000000000000;no=000123;total=12.50;buyer=1234567890`. The buyer value is a buyer identifier, so it is replaced by `XXXXXXXXXX` and `"buyer tax id"` goes into `redactions`. The payload has fields, a total and a receipt number, so `structured`, `hasTotal` and `hasUniqueId` are all `true`. The result is the fixture `rcpt-001.json` and the manifest entry shown in `FIXTURE-SCHEMA.md`.

## When a receipt does not decode

Never drop the receipt. A failure is a result and goes in the manifest.

1. Retry with changes: more light, no glare, a different distance, a flatter sheet, a steadier hand. Note that a retry was needed (`decodedOnFirstTry` is `false` if it eventually decoded).
2. If it still fails, scan the same QR with a second QR reader app on the same or another device. This tells you what is wrong:
   - no QR is printed at all: `qr-absent`;
   - a QR is printed but neither scanner decodes it: `undecodable`;
   - it decodes, but only to a URL with no receipt data in the text: `url-only`;
   - it decodes to a token or blob with no readable fields: `opaque-token`;
   - anything else: `other` (explain it).
3. Add a manifest entry with `decoded: false`, `file: null`, the `failureReason`, and `null` for `structured`, `hasTotal` and `hasUniqueId`. The `vendor` and `receiptType` are still required, so the per-vendor breakdown includes failures.
4. If a second reader decodes a receipt that KScan could not, record the receipt as decoded (the fixture is still useful), set `decodedOnFirstTry` to `false`, name the second reader in `scanner.decoder`, and keep a separate note of the KScan failure.
5. If KScan fails systematically on thermal paper (for example, most thermal receipts fail while the second reader succeeds), write that down with the count and tell the team. Plan 01-10 can then switch to the CameraX and ML Kit fallback behind the same `QrScanner` interface without touching callers (D-11).

## Go/no-go computation

The rate, over sale-type receipts only (`receiptType: sale`):

```
rate = (sale receipts where decoded = true AND structured = true AND hasTotal = true AND hasUniqueId = true)
       / (sale receipts sampled)
```

- The denominator is every sale-type receipt sampled, including those whose QR did not decode. Receipts that failed to decode count in the denominator and not in the numerator. `copy`, `proforma`, `training` and `refund` documents are outside the denominator.
- Compare the rate with the 80 percent line (D-10): fewer than about 80 percent is a no-go. On no-go the pilot location or company changes (for example to Republika Srpska) before Phase 3 is planned.
- Report all of the following in the decision record:
  - the denominator and the numerator;
  - the rate, and the comparison with 80 percent;
  - a per-vendor breakdown (sampled, passed, rate), failures included;
  - each failure with its reason (`qr-absent`, `undecodable`, `url-only`, `opaque-token`, `other`);
  - whether KScan failed systematically on thermal paper.
- Fewer than 20 sale-type receipts is too small a sample to decide: collect more rather than computing the rate.
- The decision and the format description are written to a Phase 1 document (`RECEIPT-FORMAT.md` in this folder) once the sample is in. Claude writes it from the redacted fixtures.
