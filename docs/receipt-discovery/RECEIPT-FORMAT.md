# Receipt format description (RCPT-08)

Written from the committed fixtures `rcpt-001` to `rcpt-003` and the three source photos they were decoded from. **This is a substitute sample of three receipts, not the 30 to 50 receipts of the plan, and it is not from a pilot company** (no pilot access was arranged, plan 01-03 Task 2). Everything below is a finding about these three receipts. Where something is inferred or unknown it says so. No payload is reproduced here; receipts are referred to by fixture id, and shapes are shown with invented placeholders.

How the payloads were obtained: decoded offline from photos with zxing-cpp 3.2.2 (Python), not with KScan on a device. The device scanning step is NOT RUN, so nothing here says how KScan behaves on thermal paper.

## Summary

- Jurisdiction of the sample: two real Federation of Bosnia and Herzegovina (FBiH) fiscal receipts (`rcpt-001`, `rcpt-002`) and one Republika Srpska (RS) TaxCore receipt (`rcpt-003`) that comes from a **test environment**, is a published-style example and is not a real purchase. Vendors seen: no fiscal device vendor is printed on any of them; the FBiH receipts print the point-of-sale software name "SPIN Tuzla", and the RS receipt verifies against a TaxCore test host.
- Headline findings. (1) The FBiH QR is a plain, unsigned text string with four fields (device id, receipt counter, date and time, total): it carries a total and a device-plus-counter key, but no seller tax number, no signature and no security code, so anyone can print a QR with any total and the payload alone cannot prove the receipt is real or its amount unaltered. (2) The RS QR is a verification URL whose only parameter is an opaque, signed binary blob: no field is readable from the text, the issuer and total can only be found by reverse-engineering a binary layout or by asking the verification service.

Judgement criteria used for `structured`, `hasTotal` and `hasUniqueId` (the same for every receipt; unclear cases are judged false and listed in `GO-NO-GO.md`):

- `structured` is true when the payload can be split into identifiable fields without calling any external service (delimited fields, key-value pairs, or a URL whose query carries readable named values); a bare URL or a single opaque encoded blob is false.
- `hasTotal` is true when a field that is the receipt's total amount can be identified.
- `hasUniqueId` is true when the payload carries an identifier or combination of fields (for example issuer identifier plus receipt counter, or a signature) that distinguishes this receipt from every other.

## Per vendor

The manifest `vendor` strings are honest placeholders because the fiscal device vendor is not printed; the heading is exactly the manifest value.

### unknown (POS software printed: SPIN Tuzla)

Fixtures: `rcpt-001` (card payment), `rcpt-002` (cash payment, photo upside down and crumpled, still decoded). Same shop, same device id, one minute apart. Device model: not printed. Software version: not printed (only the name "SPIN Tuzla"). Paper: thermal (as photographed). Each receipt prints a header with the seller's name, address and two tax numbers, a device id line labelled `IBFM`, the title "FISKALNI RACUN", a receipt counter labelled `BF`, a date and time, the items, VAT lines, `TOTAL`, the payment lines, the QR, a long receipt number of the form shop/date/sequence, an employee line, a 32-character hexadecimal code under the QR and a small coat-of-arms logo.

Payload shape: delimited fields, separator `*`, no key names, fixed positions, ASCII text. Illustration with invented values (FICTIONAL, not a real receipt):

```
XX000000*000001*DD.MM.YYYY. HH:MM*00,00
```

| Position | Name (as printed on the paper) | Example fixtures | Notes |
|----------|-------------------------------|------------------|-------|
| 1 | Device id (`IBFM`): two letters and six digits | `rcpt-001`, `rcpt-002` (same value) | Equals the printed `IBFM` line. This is the fiscal device, not the seller: the QR has no seller tax identifier |
| 2 | Receipt counter (`BF`), six digits | `rcpt-001`, `rcpt-002` (consecutive values, one apart) | Equals the printed `BF` line. Consecutive receipts from one device differ by one in these two samples (inference from two receipts only) |
| 3 | Date and time | both | Format `DD.MM.YYYY. HH:MM`: a trailing full stop after the year, one space, minutes resolution, no time zone and no seconds. Equals the printed date and time |
| 4 | Total | both | Decimal comma, two decimals, no currency, no thousands separator. Equals the printed `TOTAL` (the paper prints a decimal point) |

Not in the payload (verified by comparing with the printed paper): the seller tax identifiers (the printed `JIB` and `PIB` lines), the shop or branch, any item or VAT data, the long receipt number, the 32-character hexadecimal code printed under the QR, any signature, any receipt-type marker, any buyer data.

Decoder behaviour: decoded first try by zxing-cpp (offline) on both photos, including the upside-down, creased one. KScan on a device: NOT RUN, so the first-try rate on a phone is unknown (offline first-try rate 2 of 2).

Judgement for `rcpt-001` and `rcpt-002`: `structured` true (delimited fields), `hasTotal` true (field 4), `hasUniqueId` true (device id plus counter). The `hasUniqueId` judgement is borderline, see `GO-NO-GO.md`.

### unknown (TaxCore test environment)

Fixture: `rcpt-003`. **Test environment, not a real purchase and not a real fiscal device**: the receipt shows a test business name and a verification host that contains `test` (`intgv3-01.test.taxcore.dti.rs`); its printed sale date is 2022 and its fiscal signing time 2026-03-19, and its buyer fields hold the value 123. It is marked as such in the manifest vendor, the fixture `deviceModel` and the fixtures README, because the closed schema has no test-environment field. Paper: `electronic` (the photo is a rendered image of a receipt, not thermal paper). Receipt type printed: sale (`ПП`).

Payload shape: an HTTPS URL, `https://<host>/v/?vl=<value>`, where `<value>` is the percent-encoded standard base64 of a binary blob (here 575 bytes after decoding, 882 characters of text). The query has no other parameter, so no value is readable from the text. Analysis of the decoded bytes (the layout is INFERENCE from one sample compared with the printed paper, not from a specification):

| Offset (bytes) | Content | Evidence | Confidence |
|----------------|---------|----------|------------|
| 0 | the value 3 | unknown meaning (possibly a version) | low |
| 1 to 16 | 16 ASCII characters | equal to the printed PFR receipt number without its dashes (two 8-character blocks) | high that it is the PFR id, as printed |
| 17 to 24 | two little-endian 32-bit integers, both 6 | the printed PFR number ends in `-6`; the printed receipt counter `46/50` was searched for and not found | the meaning is unknown; do not assume it is the counter |
| 25 to 32 | little-endian 64-bit integer 600000 | equals the printed total 60.00 times 10000 | medium: one sample |
| 33 to 40 | big-endian 64-bit integer, milliseconds since the Unix epoch | equals the printed PFR time 19.03.2026 16:46:30 (local, UTC+1) | high for this sample; note the mixed byte order |
| 41 to 46 | two zero bytes, then a length byte 3 and the three characters of the printed buyer id | equals the printed buyer id (123) | medium |
| 47 to 318 | about 272 bytes that look random | not interpreted | unknown |
| last 256 | high-entropy block, signature-sized | not verified as a signature | low |

Not found in the payload: the seller tax identifier (the printed header number), item or VAT data, the printed counter `46/50`. The decoded bytes were not validated against any specification or verification service.

Decoder behaviour: decoded first try by zxing-cpp (offline) from the supplied image. KScan on a device: NOT RUN.

Judgement for `rcpt-003`: `structured` false (a single opaque blob), `hasTotal` false and `hasUniqueId` false. These are conservative: the total and a signature-sized block are present in the bytes but only reachable by reverse-engineering an undocumented binary layout, which this document will not count as readable fields. The alternative judgement is shown in `GO-NO-GO.md`.

## Receipt types

- The payload of neither format carries a receipt-type marker. In FBiH, sale, copy, proforma, training and refund documents cannot be told apart from the payload; whether the printed title ("FISKALNI RACUN" on the two samples) or the sign of the total differs on other document types is unknown (only sales were sampled).
- In the RS sample the printed receipt states the document kind (`ПП`, a sale), but this is on the paper and not found in the readable text of the payload; whether the opaque blob encodes it is unknown (the first byte and the two counters are candidates, unverified).
- Consequence: copy, proforma, training and refund documents (RCPT-04 and the refund rule) cannot be recognised by a parser from these payloads. Phase 3 needs either a verification service that returns the document type or sample documents of each type, which this sample does not contain.

## Fields for the Phase 3 parser

| Candidate | FBiH (`rcpt-001`, `rcpt-002`) | RS TaxCore (`rcpt-003`) |
|-----------|-------------------------------|-------------------------|
| Issuer identifier | Not in the payload. Only the device id (field 1); mapping a device id to a company needs a registry kept by the platform | Not readable; the PFR id (bytes 1 to 16) identifies the fiscal element, not the seller |
| Receipt number or counter | Field 2 (six digits in these samples) | Two integers whose meaning is unknown; the printed counter was not found |
| Signature | None | A signature-sized block, not verified, not usable without the verification service |
| Timestamp | Field 3, minutes resolution, no time zone | Milliseconds since the epoch (bytes 33 to 40) |
| Total | Field 4, decimal comma | Not readable; present in the bytes by inference |

- Dedupe fingerprint, FBiH: a canonical key over the normalised device id and the receipt counter, with the date as a guard (whether the counter ever resets is unknown, so the key may need the date; two samples cannot show it). The raw string must not be the key (date and number spacing and case can vary).
- Dedupe fingerprint, RS: unknown. A hash of the whole blob is the only key derivable without reverse-engineering, and it is unique per signed receipt but depends on the verification URL being the same text each time.
- Verification-URL host: the RS sample uses a test host, `intgv3-01.test.taxcore.dti.rs`. The production host is NOT known from the samples. Phase 3's allow-list needs the production host, configured in the environment. The host found in a scanned QR is never fetched (SSRF rule): the verifier maps the payload to a configured, allow-listed authority host, https only.
- Business checks needing the issuer (the receipt belongs to the shopper's company): impossible from the FBiH payload alone; it needs a registered device id per company or a verification response.

### What a ReceiptParser and ReceiptVerifier must therefore do

1. A `ReceiptParser` per jurisdiction format, a pure function with these fixtures as tests: FBiH splits on `*` into four fields; RS extracts the URL and its `vl` value without interpreting the blob unless the layout is confirmed.
2. A `ParseOnlyVerifier` is not enough for FBiH. The FBiH QR is unsigned text: a shopper (or a colluding pair) can print or display any device id, counter, time and total, and a reused counter of a real device is indistinguishable from a fresh one. Core value ("every point is tied to one real fiscal receipt whose amount cannot be edited by the shopper") is therefore not guaranteed by parsing. A verification against the tax authority or another independent check, such as confirmation from the pilot company's own sales system, is needed before points are trusted. Whether the FBiH tax authority offers such a lookup keyed by device id, counter and total is NOT established by this sample. The 32-character code printed under the QR is not in the QR; whether it is a security or signature code usable for verification is unknown.
3. The dedupe key for FBiH (device id plus counter) is forgeable too: an attacker can burn a legitimate receipt's key by submitting it first with a wrong total. First-come registration therefore needs the verification step above, or the dedupe row must be tied to a verified amount.
4. For RS the verifier has to call the TaxCore verification service on a configured host with the `vl` value (or validate the signature locally if the vendor publishes the key and layout); neither is established here.
5. Store the raw payload and all parsed fields with the reward, for later re-verification.

## Open questions for the parser

1. Which fiscal device vendors and models exist in the pilot company's shops, and do they all print the same FBiH text format? One shop, one software name and two receipts were seen.
2. Is the FBiH device-id and counter pair globally unique and monotonic, and does the counter ever reset (year end, device replacement)? Two consecutive receipts from one device were seen.
3. Does a verification service exist for FBiH receipts, what does it need (device id, counter, total, the printed 32-character code), and does it return the seller and the amount?
4. What are the copy, proforma, training and refund documents in FBiH: do they carry a QR, with what payload, and does the sign or the field layout change?
5. Which device id belongs to which company, and who maintains that registry (needed for the "issuer belongs to the shopper's company" check)?
6. Time zone and daylight saving handling of the FBiH `DD.MM.YYYY. HH:MM` field (assumed Europe/Sarajevo, not confirmed).
7. Is the pilot Republika Srpska rather than the Federation? What is the production TaxCore verification host, what is the layout of the `vl` blob, and which of its fields are the issuer, receipt number and signature?
8. Buyer data inside the opaque RS blob (a buyer id field exists) cannot be redacted without breaking the signature; a privacy decision is needed before real RS receipts are committed or stored (the test sample only holds the value 123).
9. How reliably does KScan decode receipts on thermal paper on a phone? NOT RUN: no device, no pilot receipts. Offline decoding of photos by zxing-cpp succeeded 3 of 3.
10. How does the rate in `GO-NO-GO.md` change with the real pilot sample (30 receipts, 20 sales, several vendors and paper conditions)? Not computable from three receipts.
