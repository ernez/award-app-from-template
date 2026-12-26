# Receipt format description (RCPT-08)

Written from the committed fixtures `rcpt-001` to `rcpt-003` and the three source photos they were decoded from. **This is a substitute sample of three receipts, not the 30 to 50 receipts of the plan, and it is not from a pilot company** (no pilot access was arranged, plan 01-03 Task 2). Everything below is a finding about these three receipts. Where something is inferred or unknown it says so. No payload is reproduced here; receipts are referred to by fixture id, and shapes are shown with invented placeholders.

How the payloads were obtained: decoded offline from photos with zxing-cpp 3.2.2 (Python), not with KScan on a device. The device scanning step is NOT RUN, so nothing here says how KScan behaves on thermal paper.

## Summary

- Jurisdiction of the sample: two real Federation of Bosnia and Herzegovina (FBiH) fiscal receipts (`rcpt-001`, `rcpt-002`) and one Republika Srpska (RS) TaxCore receipt (`rcpt-003`) that comes from a **test environment**, is a published-style example and is not a real purchase. Vendors seen: no fiscal device vendor is printed on any of them; the FBiH receipts print the point-of-sale software name "SPIN Tuzla", and the RS receipt verifies against a TaxCore test host.
- Headline findings. (1) The FBiH QR is a plain, unsigned text string with four fields (device id, receipt counter, date and time, total): it carries a total and a device-plus-counter key, but no seller tax number, no signature and no security code, so anyone can print a QR with any total and the payload alone cannot prove the receipt is real or its amount unaltered. (2) The RS QR is a verification URL whose only parameter is an opaque, signed binary blob: no field is readable from the text, the issuer and total can only be found by reverse-engineering a binary layout or by asking the verification service. (3) The FBiH rulebooks supplied afterwards (see "Regulatory background") require this QR with these four fields on every fiscal and refund receipt, so the FBiH format is a regulated guarantee and not a quirk of one shop; they also show that the 32-character code printed under the QR is an unkeyed MD5 hash, so it does not repair the forgeability in (1). The supplied RS rulebook does not cover the RS sample at all.

Judgement criteria used for `structured`, `hasTotal` and `hasUniqueId` (the same for every receipt; unclear cases are judged false and listed in `GO-NO-GO.md`):

- `structured` is true when the payload can be split into identifiable fields without calling any external service (delimited fields, key-value pairs, or a URL whose query carries readable named values); a bare URL or a single opaque encoded blob is false.
- `hasTotal` is true when a field that is the receipt's total amount can be identified.
- `hasUniqueId` is true when the payload carries an identifier or combination of fields (for example issuer identifier plus receipt counter, or a signature) that distinguishes this receipt from every other.

## Regulatory background

Three rulebooks were supplied after the sample was decoded. They are kept outside version control (never committed) and are cited here by file name and gazette reference only. Article numbers below were checked against the extracted text of each file.

| Short name | File | Reference |
|------------|------|-----------|
| FBiH document rulebook | `pravilnik-o-fiskalnim-dokumentima-precisceni-tekst.pdf` (consolidated unofficial text of the Pravilnik o fiskalnim dokumentima) | Sl. novine FBiH 50/20 and 92/20 (the title of the file); the consolidated Pravilnik o fiskalnim sistemima below carries a 28/21 amendment in its page header |
| FBiH systems rulebook | `Pravilnik_o_fiskalnim_sistemima.pdf` | Pravilnik o fiskalnim sistemima, issued under the Law on Fiscal Systems (Sl. novine FBiH 81/09); pages headed Sl. novine FBiH 50/20, 92/20 i 28/21 |
| RS rulebook | `Pravilnik_o_izgledu_fiskalnih_dokumenata_i_znacenju_pojedinih-polja.pdf` | Pravilnik o izgledu fiskalnih dokumenata, znacenju pojedinih podataka sadrzanih u fiskalnim dokumentima i konturama fiskalnog loga, issued under the Law on Fiscal Cash Registers (Sl. glasnik RS 69/07) |

### FBiH: what the rulebooks fix

- **A QR on every fiscal and refund receipt** (FBiH document rulebook, Clan 31 stav 1: all fiscal receipts and `reklamirani` (refund or complaint) receipts contain a QR code). Duplicates of both also carry a QR block (Clan 35 and Clan 37); the text does not say what a duplicate's QR contains.
- **QR content** (Clan 31 stav 2): exactly four data items: the fiscal module number (IBFM), the fiscal receipt number, the date and time of issue, and the total turnover including tax. No seller tax number, no signature, no receipt type. This matches the two real FBiH samples (device id, counter, date and time, total). The rulebook does not define the field order or the `*` separator of the QR text; that layout is known only from the samples.
- **Encoding and print** (Clan 31 stav 3 and 4, Clan 34 stav 11): JIS X 0510/2004, minimum print size 7 mm x 7 mm, printed over five or more rows where necessary.
- **Formats**:
  - Date and time (FBiH document rulebook, Clan 7): date `dd.mm.gggg.`, one space, time `hh:mm`; no seconds and no time zone are defined.
  - Numbers (Clan 5 stav 2): the decimal separator is a comma.
  - Receipt number (Clan 17 stav 1): a six-digit counter, set to 0 when the device is fiscalized, increased by one after each receipt, and **set back to 0 after the receipt numbered 999999**. The counter therefore wraps.
  - Refund receipt number (Clan 17 stav 2): the `reklamirani` receipt has its **own, independent** six-digit counter with the same rules.
  - IBFM: the FBiH systems rulebook defines the fiscal module id (Clan 4) and the data-file formats show it as two characters followed by six digits (`XXNNNNNN`, for example Prilog DS); the taxpayer JIB has 13 digits (Clan 18 stav 3). The IBFM values in `rcpt-001` and `rcpt-002` match the two-letters-six-digits pattern; the JIB is not in the QR.
- **The printed 32-character code is an MD5 hash**, not a signature in the cryptographic sense. FBiH systems rulebook, Clan 9 stav 5: every issued receipt and refund receipt gets a "digital signature" by the standard MD5 algorithm, stored in the electronic journal and printed in the prescribed layout; Clan 2 defines MD5 as the hash function of RFC 1321. FBiH document rulebook, Clan 34 stav 12: printed in two lines where necessary (this is the code under the QR on the samples). Consequences:
  - It is an unkeyed hash and is **not in the QR**, so the QR stays unsigned and forgeable as described above.
  - Its inputs are **not specified** in the supplied texts. The data-file formats call the checksum procedure "known to the manufacturer", and the type-testing application forms (Obrazac IFU and Obrazac IT) list the MD5 procedure among documents submitted with a written statement of confidentiality. We therefore cannot recompute it, and even if we could, anyone who knows the inputs can compute a matching hash for a forged receipt, so it proves nothing about authenticity.
- **No receipt-type field in the QR.** A refund receipt has its own title and counter on paper (Clan 36), but its QR has the same four items in the same shape (Clan 31 stav 2 applies to both). The receipt type is carried by the journal data files (Prilog DPPL has a type field `F` fiscal or `R` refund) and the printed title, not by the QR.

### FBiH: caveat on the regime

These rulebooks describe the fiscal-device regime (fiscal devices, fiscal memory, electronic journal). Earlier research in this project (not confirmed from the supplied texts) indicates that the new Law on Fiscalization of Transactions (Sl. novine FBiH 9/2026) has applied since February 2026 and that its secondary regulations on receipt format were not supplied. The QR content and the printed code may change during the transition. This is a risk for Phase 3; the new technical regulation on receipt format has to be obtained before the FBiH parser is finalised.

### RS: the supplied rulebook does not cover the sample

The RS rulebook is issued under the old Law on Fiscal Cash Registers (Sl. glasnik RS 69/07, Clan 89 stav 2 tacka a) and regulates the layout of fiscal cash register documents and the fiscal logo. It contains **no QR rules**: a search of the extracted text found 0 matches for `QR`, for the Cyrillic and Latin spellings of QR, bar code and two-dimensional code, for verification, for MD5, and for TaxCore or PFR. It does not describe `rcpt-003`, a TaxCore PFR receipt whose QR is a verification URL. The RS format therefore remains documented only by the one test sample. Needed instead: the current RS regulation or technical guide for fiscal receipts and their verification, and the TaxCore documentation of the verification URL.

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
| 2 | Receipt counter (`BF`), six digits | `rcpt-001`, `rcpt-002` (consecutive values, one apart) | Equals the printed `BF` line. Consecutive receipts from one device differ by one in these two samples (inference from two receipts only). The rulebook confirms it: +1 per receipt, and it wraps to 0 after 999999 (see "Regulatory background"), so it is not unique over time. The refund receipt counter is a separate sequence |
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
- The FBiH rulebooks confirm this for sales versus refunds: the QR of a `reklamirani` (refund or complaint) receipt has the same four items as a sale's QR and no type item, and the refund counter is independent of the sale counter, so a refund QR has the same shape as a sale QR and could carry a counter that equals a sale's. The type exists on paper (the title "REKLAMIRANI FISKALNI RACUN") and in the journal data files, not in the QR. Open design question for Phase 3: where the receipt type comes from, if not from the QR. A type supplied by the shopper is manipulable (a refund submitted as a sale), so it cannot be the only source; a verification lookup or the company's own sales system are the candidates.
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

- Dedupe fingerprint, FBiH: the pair (device id, receipt counter) is NOT unique over time: the counter wraps to 0 after 999999 (Clan 17 of the FBiH document rulebook), and the sale and refund counters are independent, so a sale and a refund of the same device can share a counter value. The key must at least include the normalised device id, the counter, the date and time and the total. Even that cannot separate a refund from a sale, because the QR has no type field (see "Receipt types"). The raw string must not be the key (date and number spacing and case can vary). Deduplicating on this key is also forgeable, see item 3 below.
- Dedupe fingerprint, RS: unknown. A hash of the whole blob is the only key derivable without reverse-engineering, and it is unique per signed receipt but depends on the verification URL being the same text each time.
- Verification-URL host: the RS sample uses a test host, `intgv3-01.test.taxcore.dti.rs`. The production host is NOT known from the samples. Phase 3's allow-list needs the production host, configured in the environment. The host found in a scanned QR is never fetched (SSRF rule): the verifier maps the payload to a configured, allow-listed authority host, https only.
- Business checks needing the issuer (the receipt belongs to the shopper's company): impossible from the FBiH payload alone; it needs a registered device id per company or a verification response.

### What a ReceiptParser and ReceiptVerifier must therefore do

1. A `ReceiptParser` per jurisdiction format, a pure function with these fixtures as tests: FBiH splits on `*` into four fields; RS extracts the URL and its `vl` value without interpreting the blob unless the layout is confirmed.
2. A `ParseOnlyVerifier` is not enough for FBiH. The FBiH QR is unsigned text: a shopper (or a colluding pair) can print or display any device id, counter, time and total, and a reused counter of a real device is indistinguishable from a fresh one. Core value ("every point is tied to one real fiscal receipt whose amount cannot be edited by the shopper") is therefore not guaranteed by parsing. A verification against the tax authority or another independent check, such as confirmation from the pilot company's own sales system, is needed before points are trusted. Whether the FBiH tax authority offers such a lookup keyed by device id, counter and total is NOT established by this sample. The 32-character code printed under the QR is not in the QR; per the FBiH systems rulebook it is an MD5 hash (Clan 9 stav 5) whose inputs the supplied texts do not give, so it can neither be verified by us nor does it prove authenticity, and it does not fix the forgeability of the QR.
3. The dedupe key for FBiH (device id, counter, date and time, total; see "Fields for the Phase 3 parser") is forgeable too: an attacker can burn a legitimate receipt's key by submitting it first with a wrong total. First-come registration therefore needs the verification step above, or the dedupe row must be tied to a verified amount.
4. For RS the verifier has to call the TaxCore verification service on a configured host with the `vl` value (or validate the signature locally if the vendor publishes the key and layout); neither is established here.
5. Store the raw payload and all parsed fields with the reward, for later re-verification.

## Open questions for the parser

1. Which fiscal device vendors and models exist in the pilot company's shops, and do they all print the same FBiH text format? One shop, one software name and two receipts were seen.
2. ANSWERED by the FBiH document rulebook (Clan 17): the counter is not unique over time; it wraps to 0 after 999999, and refunds have an independent counter. Still open: how often devices reach the wrap in practice (the systems rulebook requires a capacity of at least 500,000 receipts, Clan 9 stav 2), whether a replaced device keeps its device id, and what to do about the receipt type (see "Receipt types").
3. Does a verification service exist for FBiH receipts, what does it need (device id, counter, total, the printed 32-character code), and does it return the seller and the amount? The supplied rulebooks do not describe one. The printed code is an MD5 hash with unspecified inputs and does not substitute for a lookup.
4. What are the copy, proforma, training and refund documents in FBiH: do they carry a QR, with what payload, and does the sign or the field layout change? Partly answered by the rulebook: fiscal and refund receipts always carry the four-item QR (Clan 31), and duplicates have a QR block (Clan 35 and 37) whose content is not specified. The rulebook's list of fiscal documents (Clan 2) names the fiscal receipt, the refund receipt, the balance snapshot, the daily report and the periodic report; it has no proforma or training document. No real refund or duplicate has been sampled.
5. Which device id belongs to which company, and who maintains that registry (needed for the "issuer belongs to the shopper's company" check)?
6. Time zone and daylight saving handling of the FBiH `DD.MM.YYYY. HH:MM` field (assumed Europe/Sarajevo, not confirmed).
7. Is the pilot Republika Srpska rather than the Federation? What is the production TaxCore verification host, what is the layout of the `vl` blob, and which of its fields are the issuer, receipt number and signature?
8. Buyer data inside the opaque RS blob (a buyer id field exists) cannot be redacted without breaking the signature; a privacy decision is needed before real RS receipts are committed or stored (the test sample only holds the value 123).
9. How reliably does KScan decode receipts on thermal paper on a phone? NOT RUN: no device, no pilot receipts. Offline decoding of photos by zxing-cpp succeeded 3 of 3.
10. How does the rate in `GO-NO-GO.md` change with the real pilot sample (30 receipts, 20 sales, several vendors and paper conditions)? Not computable from three receipts.
11. Which technical regulation on receipt format applies under the new FBiH Law on Fiscalization of Transactions (Sl. novine FBiH 9/2026), and does it keep the four-item QR and the printed hash? The supplied rulebooks are the old fiscal-device regime. This is a risk for Phase 3 and needs the new regulation.
12. Which RS regulation or technical guide governs fiscal receipts and their verification today, and where is the TaxCore verification URL documented? The supplied RS rulebook (Sl. glasnik RS 69/07 regime) has no QR rules and does not describe the RS sample.
13. Where does the receipt type (sale or refund) come from if the QR has no type field, and how is a shopper prevented from submitting a refund receipt as a sale? Open design question for Phase 3.
