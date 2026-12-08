# Domain Pitfalls

**Domain:** Receipt-bound loyalty/reward platform (shopper scans customer QR identity plus fiscal receipt QR; auto-credit; customer alert and dispute; platform-wide points; company-funded settlement). Pilot: one company, Bosnia and Herzegovina (B&H).
**Researched:** 2026-12-08
**Overall confidence:** MEDIUM. Fraud-pattern and engineering pitfalls come from established domain knowledge and are HIGH for the mechanics (idempotency, ledgers, rounding, token replay). B&H fiscal-receipt specifics and the privacy-law details are web-sourced, partly draft or secondary sources, and are LOW to MEDIUM; they are flagged where they appear.

**Provisional phase labels used for mapping.** The roadmap may rename or merge these; the mapping is by topic.

| Label | Topic |
|-------|-------|
| P0 | Receipt-format discovery spike (B&H) and legal scoping |
| P1 | Foundation: roles, auth, tenancy, contract skeleton |
| P2 | Points ledger and reward engine |
| P3 | Receipt ingestion: parse, canonicalize, dedupe, verifier interface |
| P4 | Customer identity QR and shopper scan flow (backend, web, mobile) |
| P5 | Fraud signals, alerts, dispute, reversal |
| P6 | Company portal and admin console (review queues, analytics) |
| P7 | Redemption |
| P8 | Pilot hardening: privacy, settlement reports, ops |

---

## Honest Framing First (read before the pitfalls)

The Core Value says each point is tied to "one real, unique fiscal receipt". With **parse + dedupe only** (no authority check), v1 can prove the receipt is **unique** and **well-formed**, not that it is **real**. A forger who can print a QR in the right shape, with a plausible tax ID, time and amount, passes parse + dedupe. Everything below that depends on "real" is therefore a *risk-reduction* control (caps, windows, cross-checks, holds, detection), not a guarantee. The roadmap and pilot success metric ("fraud rules visibly blocking duplicate and altered receipts") should say "duplicate and malformed/inconsistent", and requirements should not use the word "verified" for v1 receipts. Use a status such as `PARSED_UNVERIFIED` and reserve `VERIFIED` for the future authority verifier.

---

## Critical Pitfalls

Mistakes that cause rewrites, fraud losses, or an unsettleable ledger.

### Pitfall 1: Dedupe key is the wrong thing (near-duplicates slip through)
**What goes wrong:** Uniqueness is enforced on the raw QR string, an image hash, or a receipt number alone. The same receipt is then re-credited by: re-photographing or screenshotting the QR; scanning a URL with reordered or extra query parameters; different casing, whitespace, URL-encoding or trailing characters; the printed-QR and electronic-link variants of the same receipt; or receipt numbers that repeat across fiscal devices or shops (sequence numbers are per device, not global).
**Why it happens:** Teams dedupe on whatever is easiest to hash. Also, check-then-insert logic is used instead of a database constraint (see Pitfall 2).
**Consequences:** Receipt reuse, the headline threat. Also false positives: two different shops' receipt number 000123 collide and an honest customer is refused.
**Prevention:**
- Define a **canonical receipt identity** after parsing, from the authoritative fields: issuer tax ID + fiscal device/ESIR/terminal ID (where present) + receipt sequence/verification number + issue date-time + total in minor units. Normalise (trim, case, decimal and locale handling, timezone) before building the key. Store both the raw payload and the canonical key.
- Enforce with a **unique constraint** on the canonical key (Flyway migration), and keep a secondary non-unique index on (issuer tax ID, total, timestamp) to power *near-duplicate* detection: same issuer, same total, timestamp within a few seconds, different number is a flag, not a hard block.
- Never use image or camera-derived hashes; the scanner decodes the QR, it does not store the photo.
- Keep a fixture corpus of real B&H receipts (see Pitfall 10) and unit-test canonicalization against variants of the same receipt (positive: all variants collapse to one key; negative: different receipts do not).
**Detection:** Rising counts of "same issuer + same total + near timestamp" pairs; duplicate-attempt rate per shopper; ledger entries sharing a raw-payload prefix.
**Phase:** P0 (collect real receipts and decide the identity fields), P3 (implement), P5 (near-duplicate flag).

### Pitfall 2: Race conditions on double-scan and retried requests
**What goes wrong:** Two shoppers (or one shopper tapping twice, or a mobile client retrying after a timeout) submit the same receipt concurrently. Check-then-insert passes in both transactions, so points are credited twice. The inverse also happens: a legitimate retry after a lost response is answered "duplicate receipt", and the customer is told the scan failed while the points were in fact credited.
**Why it happens:** Application-level "exists?" check; no idempotency key; ledger write and receipt claim in separate transactions.
**Consequences:** Double credit (direct monetary loss to the company and a settlement dispute), or confusing duplicate errors that train shoppers to re-scan.
**Prevention:**
- Receipt claim and ledger credit are **one database transaction**; the claim is an `INSERT` guarded by the unique constraint (insert-first, catch the violation). No prior `SELECT` decides anything.
- Every scan request carries a **client-generated idempotency key** (UUID per scan attempt). A repeat with the same key returns the *original result*; a different key with the same canonical receipt returns a specific "already claimed" outcome (same company vs other company vs same customer, for support, without leaking customer identity to the shopper).
- Concurrency test (positive and negative): N parallel submissions of one receipt produce exactly one ledger credit. Run against Testcontainers PostgreSQL, not H2 (the PRD's H2 would hide locking behaviour).
- Account balance updates use a row lock or a ledger-derived balance with serialisable semantics; see Pitfall 7.
**Detection:** Reconciliation job: count of credits per canonical receipt must be at most 1; alert on any violation. Logs showing unique-constraint hits spiking.
**Phase:** P2 (ledger transaction design), P3 (constraint and idempotency), P4 (client sends the key).

### Pitfall 3: Forged or foreign receipt QR passes because there is no authority check
**What goes wrong:** Anyone can synthesise a well-formed QR. Also real receipts from the wrong place are accepted: a competitor's receipt, another branch's, an old receipt, or a receipt for a purchase paid with a gift card or points.
**Why it happens:** "Parse and dedupe" is mistaken for verification. The issuer is not checked against the company the shopper works for; the timestamp is not checked against the scan time.
**Consequences:** Fake purchases, the second headline threat; the platform cannot prove the receipt exists in a settlement dispute.
**Prevention (cheap, in v1, no authority API):**
- **Issuer binding:** each company registers its legal tax ID(s) and (if the QR exposes it) its fiscal device/terminal IDs and branches; reject any receipt whose issuer does not match the *shopper's* company. This single rule kills the "other shop's receipt" case. Plan for companies with several legal entities.
- **Freshness window at the point of sale:** accept only if `scan_time - receipt_time` is within a short window (start at 15 to 60 minutes; tune in the pilot), and `receipt_time` is not in the future beyond clock skew. Older receipts go to a manual-review queue, not auto-credit. The "receipt age window" in PROJECT.md should be this tight, not days.
- **Plausibility rules:** per-receipt maximum amount, per-company business-hours check, amount sanity (non-zero, no negative, no refund/storno receipts).
- **Signature check where possible:** the RS law says printed-receipt QRs carry the electronic-signature elements. Investigate in P0 whether the signature is verifiable offline with a published key; if yes, verify it in the parser and upgrade confidence. If not, say so in the requirement.
- **Authority lookup is a plug-in, not a v1 dependency.** Do not scrape the tax authority's web page for v1: it is fragile and may breach terms of use. Build the `ReceiptVerifier` interface now with outcomes `VERIFIED | UNVERIFIED | REJECTED | UNAVAILABLE` so the later authority integration does not change the ledger or API.
- **Limit exposure while unverified:** per-receipt, per-customer-per-day, per-shopper-per-day and per-company-per-day caps; a hold on redemption (Pitfall 6 of this list, "vesting").
**Detection:** Unverified-receipt share of total points; many receipts of near-identical amounts for one issuer; receipts whose timestamps cluster outside real opening hours.
**Phase:** P0 (what the QR actually contains), P3 (issuer binding, window, verifier interface), P5 (caps and flags).

### Pitfall 4: Shopper-customer collusion is not stopped by the customer alert
**What goes wrong:** The design relies on auto-credit plus customer alert plus dispute (flagged "Revisit" in PROJECT.md). That protects an honest customer whose QR was misused; it does nothing when the customer is a willing party. Typical collusion: the cashier credits a friend or relative; the cashier keeps and scans receipts left at the till or in bins; the cashier credits the same customer with other customers' receipts (never disputes, because the customer benefits); staff credit their own personal account (self-dealing); batches of scans at end of shift for receipts of purchases that were never presented at the same time.
**Why it happens:** The only party with a veto (the customer) is exactly the party who benefits.
**Consequences:** Points leakage the company pays for; the company, not the platform, sees the loss first and blames the platform.
**Prevention (detection design, since prevention is not chosen):**
- Treat the **company portal flag-review queue as the primary control**, not the customer alert. Requirements must include shopper-pair and per-shopper analytics from day one of the pilot.
- Signals (all computed from data v1 already has): share of a shopper's credits going to the top 1 to 3 customers; customers who only ever earn at one shopper; scan-vs-receipt time delta; scans in bursts; many small identical amounts; customer and shopper share device, IP, or login identifiers; same customer credited many times per day; new customer accounts created and used only at one shopper.
- **Self-dealing block:** a shopper may never credit a customer account linked to their own identity; capture a staff-to-customer link (same social login or email/phone) and block or flag.
- **Shadow mode first:** in the pilot, flags are shown, not auto-blocking, until thresholds are tuned on real data; then switch the most precise rules to hold-for-review.
- **Vesting/hold on redemption** (see Pitfall 6) gives time for the company to review before value leaves the system.
- Be explicit in the product docs that the dispute is a protection against *misattribution*, not against collusion.
**Detection:** Gini-style concentration of credits per shopper-customer pair; shopper earns far more points per shift than peers; ratio of disputes to credits near zero for a high-volume shopper.
**Phase:** P5 (signals and rules), P6 (review queue and analytics UI), P8 (threshold tuning on pilot data).

### Pitfall 5: QR identity is a static screenshot
**What goes wrong:** The customer's QR is a stable ID. It is screenshotted and shared in a group chat, saved by a cashier for absent customers, or photographed from the customer's screen. This is the enabler for collusion (Pitfall 4) and for crediting an unwitting person.
**Why it happens:** A static QR is the simplest build.
**Consequences:** "Customer present" is unprovable; the alert goes to the wrong person.
**Prevention:**
- Make the QR an **opaque, short-lived, single-use token** (30 to 60 s expiry), refreshed by the app; contains no user ID or PII (an opaque reference or signed token). The server rejects expired tokens and tracks used nonces to block replay within the window.
- Preferred: the token is signed with a **device-bound key** (Android Keystore / iOS Secure Enclave) registered at login, so a copied token cannot be minted elsewhere. This needs a KMP expect/actual design; plan it in P4, do not bolt on.
- On Android set `FLAG_SECURE` on the QR screen; treat it as a deterrent only (iOS offers no equivalent for screenshots).
- Accept the residual: a live QR can still be sent over a video call. Combine with the freshness window (Pitfall 3) and pair flags (Pitfall 4).
- Offline QR generation in the customer app must still work with a time-based, device-key-signed token, because customers in shops often have poor signal; the server validates the signature and the clock window, so the customer needs no connectivity, only the shopper does.
**Detection:** Same token presented twice; tokens redeemed from a different shopper device than the first; scans of one customer at two shops within an impossible time.
**Phase:** P4 (token design and mobile implementation), P5 (replay and impossible-travel flags). Contract-first: token format and error codes in `contract/openapi.json` in P1/P4.

### Pitfall 6: Points are spendable the moment they are credited
**What goes wrong:** Auto-credit makes points instantly redeemable. A forged or colluding credit is converted to value before review or dispute, so reversal hits an already-spent balance (Pitfall 7).
**Why it happens:** "Credit immediately" is conflated with "spendable immediately".
**Consequences:** Real losses, negative balances, angry customers when clawed back.
**Prevention:** Credit and show immediately (the UX goal is kept) but track points as `PENDING` (visible, not redeemable) until a **vesting period** passes (for example 24 to 72 hours, tuned in the pilot) with no dispute or fraud flag. This preserves "smooth checkout" while giving detection and dispute time. It is the single cheapest mitigation for the auto-credit decision.
**Detection:** Share of points redeemed within hours of crediting; reversal amounts exceeding balance.
**Phase:** P2 (ledger states), P5 (release rules), P7 (redemption honours vesting).

### Pitfall 7: Reversal produces negative balances and corrupts the ledger
**What goes wrong:** A reversal arrives after the points were redeemed; balance goes negative, or the code silently clamps to zero (money vanishes from the books). Others: the ledger row is updated or deleted instead of compensated; a reversal races with a redemption; a partial refund (storno/return on part of the purchase) is not modelled; a reversed receipt becomes claimable again and is re-credited to another account (dispute-laundering).
**Why it happens:** Balance stored as a mutable number; no defined state machine for receipt claims.
**Consequences:** Unreconcilable books; settlement disputes; unfair customer outcomes.
**Prevention:**
- **Append-only ledger** (never UPDATE/DELETE entries). Reversal is a new compensating entry referencing the original entry; balance is the sum (or a cached balance reconciled against the sum nightly).
- Decide and document the policy for already-spent points: allow a negative balance (debt that is offset by future earnings, blocks redemption) as the recommended default; never clamp silently. Write the customer terms accordingly (see Pitfall 11).
- Define the **receipt claim state machine**: `CLAIMED -> REVERSED_FRAUD` (stays burned forever), `CLAIMED -> REVERSED_ERROR` (released only by an admin action, with audit), disputes do not auto-release a receipt.
- Serialise reversal and redemption per customer account (row lock or serialisable transaction); test the race (positive and negative).
- Store `reason`, `actor`, `evidence reference` on every reversal (audit trail requirement in PROJECT.md).
**Detection:** Nightly reconciliation (sum of entries equals stored balance; credits minus reversals equals company-issued totals); count of negative balances.
**Phase:** P2 (ledger model, nothing else works without it), P5 (reversal and dispute flow), P7 (redemption checks).

### Pitfall 8: Amount, category and percentage are editable by the shopper through a side door
**What goes wrong:** The amount is read from the QR, but other levers still let the shopper inflate the reward: choosing the bonus category at the till (highest percentage wins); sending an `amount` or `percentage` field the API happens to accept; the shopper app parsing the QR and sending the parsed amount (a tampered or rooted client sends anything); company changing percentages retroactively.
**Why it happens:** The fiscal QR typically carries a total, not line items, so category cannot be derived from the receipt; the category choice gets pushed to the shopper by default.
**Consequences:** The Core Value ("amount cannot be edited") is violated in spirit even if not in the UI.
**Prevention:**
- The scan endpoint accepts **only** the raw receipt QR payload and the customer token (and the idempotency key). No amount, percentage or points field exists in the shopper's request schema; the server parses and computes. Add a contract test that an extra `amount` property is rejected (fail on unknown properties) and that the generated shopper client has no such field.
- **Never trust client-side parsing.** The client may parse for display, the server re-parses the raw payload and ignores client values.
- Category: decide in P0/P2 how it is assigned without shopper discretion. Options: one default category per company (simplest for the pilot), category derived from the shopper's assigned till/department, or items from the authority lookup later. If the shopper may choose, record it, show it to the customer in the alert, include it in the shopper-pair analytics, and cap the percentage spread.
- **Snapshot** the rate, category and rounding rule used into each ledger entry at credit time, so later percentage changes never rewrite history.
**Detection:** Shopper whose average points per receipt is well above peers; category-choice distribution skewed to the top category.
**Phase:** P1/P4 (contract design: no amount field), P2 (rate snapshot, category policy), P3 (server-side parse).

### Pitfall 9: Rounding, units and locale parsing errors
**What goes wrong:** Amounts stored as `double`; percentages as floats; points computed with inconsistent rounding in backend, web and mobile; the QR amount `1.234,56` parsed as `1.234` or `1234.56` (decimal vs thousands separator confusion produces 100x or 1000x errors); VAT-inclusive vs exclusive total used inconsistently; non-reward portions (paid by voucher, gift card, tobacco, fuel, top-ups) counted; cumulative rounding drift across many small receipts; BAM fractions and settlement totals that differ by a few pfennigs between company and platform.
**Why it happens:** Rounding policy is never written down; each layer re-implements it.
**Consequences:** Settlement disputes over small, systematic differences; occasional huge over-credits.
**Prevention:**
- Money in **integer minor units** (fening) or `BigDecimal` with explicit scale; percentage as **basis points** (integer); points as integers.
- One written formula in one place (backend only): `points = round(total_minor * rate_bps / 10_000 * points_per_currency_unit)` with one named rounding mode (recommend rounding down, in the platform's favour, applied per receipt, documented in the customer terms). Clients display, never compute.
- Locale-safe parser with explicit tests (positive: `1.234,56`, `1234.56`, `0,50`; negative: garbage, negative, zero, overflow). Per-receipt maximum amount as a final guard against a mis-parse.
- Decide which payment portions earn points; with only a total in the QR, say so in requirements (a receipt paid partly by points/voucher may over-reward until line-item data exists).
- Property-based tests on the formula: result never exceeds exact value, never negative, monotonic in amount.
**Detection:** Credits where points exceed X% of the receipt total; reconciliation of ledger totals against a recomputation from raw payloads.
**Phase:** P2 (formula and money type), P3 (parser).

### Pitfall 10: B&H receipt reality is three jurisdictions and one is mid-transition
**What goes wrong:** The parser is designed against a guessed QR format. In practice B&H has separate fiscal regimes: Republika Srpska (Law on Fiscalization, QR mandatory on the receipt; electronic receipts use a hyperlink instead of printed signature elements), the Federation of B&H (old Law on Fiscal Systems 81/09 with a receipt QR, and a new Law on Fiscalization of Transactions published in 2026 whose application is phased, with sources indicating a final application deadline around end of August 2027 and a multi-year transition during which old fiscal devices may be kept), and Brcko District (separate rules, draft QR requirements). The QR content, the receipt-number scheme and the verification options differ between them and may change during the product's life.
**Why it happens:** The PRD and PROJECT.md assume one receipt format; the research flag in PROJECT.md is not closed before design.
**Consequences:** Parser rework; real receipts from the pilot shop fail; an authority-verification plug-in later is a different problem per entity.
**Prevention:**
- **P0 spike before P3 design:** collect 30 to 50 *real* receipts from the pilot shop's POS (and a few other shops), decode the QRs, document fields, and ask the pilot company which fiscal device/software it uses. Determine whether the payload carries amount, timestamp, issuer ID, device ID, a verification number and a verifiable signature or only a URL.
- Make the parser **per-format and versioned** (strategy per jurisdiction/device vendor), with a fixture suite built from the real receipts; unknown format means reject with a clear error, never guess.
- Pilot scope: lock the pilot to the one jurisdiction and fiscal device of the pilot company; list others as out of scope until fixtures exist.
- Re-check the status of the FBiH law and the RS verification options before the authority-verifier work; the secondary sources found here were partly draft documents and news summaries.
**Detection:** Parse failure rate on live scans; receipts accepted with missing mandatory fields.
**Phase:** P0 (blocking), P3.
**Confidence:** MEDIUM for the regime structure; LOW for exact QR content (not found in an official source).

### Pitfall 11: Privacy and legal exposure (B&H data protection and consumer terms)
**What goes wrong:** Purchase history, shop, time and amount are personal data that reveals behaviour and (with timestamps) location; the product also processes **employee** data (shopper activity and pair anomaly flags are employee monitoring) and runs **automated fraud scoring** that can reverse points or lock accounts. Typical failures: no lawful basis or privacy notice; raw receipts kept forever; the ledger retention conflicts with erasure requests; auto-reversal or blocking without human review; unclear controller/processor roles between platform and company; hosting outside the EU/EEA without a transfer basis; PII in QR payloads or logs; excessive social login scopes (Google, Facebook); the platform describing itself as "verifying fiscal receipts" (misrepresentation).
**Why it happens:** The privacy layer is deferred to "later".
**Consequences:** Regulator complaints, forced redesign of the ledger, trust loss during the pilot.
**Prevention:**
- B&H adopted a new Law on Protection of Personal Data (Official Gazette of B&H 12/25 per secondary sources) aligned with the GDPR, applicable from early October 2025 (sources disagree on the exact date by a day or two; the older 2006 law and the old DLA Piper summary are outdated). Treat GDPR principles as the design baseline: lawful basis (contract for earning and redeeming, consent for marketing), purpose limitation, minimisation, retention schedule, data-subject rights, breach notification process. Get counsel to confirm B&H specifics (registration duties, DPO rules, adverse automated-decision rules).
- Data design: opaque customer tokens in QR; store the raw receipt payload only as long as needed for dispute/settlement (define retention), pseudonymise the ledger by customer ID so an erasure request can anonymise the profile without breaking company totals; no precise geolocation; request minimal social-login scopes.
- Human-in-the-loop: automated rules may *hold* or *flag*; reversal or account suspension that harms a customer needs a recorded human decision or a clear, appealable rule in the terms.
- Roles: define in a company-platform agreement who is controller for customer and shopper data; give shoppers a notice that scan activity is analysed for fraud.
- Choose an EU region for the database and backend host (platform-neutral config still needs a region decision).
- Customer terms: points have no cash value, the reversal and negative-balance policy, dispute procedure and time limits, expiry. Ask counsel about tax treatment of points (discount vs voucher) before the settlement model is fixed.
**Detection:** Privacy checklist per phase; data inventory kept current.
**Phase:** P0 (counsel and data inventory), P1 (data model, retention), P5 (automated-decision rules), P8 (notices, DPA, terms, retention jobs).
**Confidence:** MEDIUM on the law's existence and alignment; LOW on exact dates and article-level duties.

### Pitfall 12: Settlement disputes arise because the ledger was not built for settlement
**What goes wrong:** The platform later cannot answer "why do we owe you this?" Causes: no receipt reference, rate snapshot or rounding mode on entries; reversal after a settlement period closed edits closed numbers; period cut-offs in UTC vs Europe/Sarajevo; platform-wide points redeemed at company B but issued by company A with no rule for who funds the redemption; points value not fixed in money; test and pilot data mixed with real.
**Why it happens:** "Settlement is out of scope in v1" becomes "ledger design is out of scope in v1".
**Consequences:** Pilot company disputes invoices; manual reconciliation; cross-company flows undefinable when a second company joins.
**Prevention:**
- Ledger fields from day one: entry type, company ID (issuer), customer, receipt claim ID, gross receipt amount (minor units), rate (bps) and category snapshot, rounding mode, points, status (pending, vested, reversed), actor, reason, idempotency key, created-at UTC plus local business date.
- **Fix the points-to-money value** (for example 1 point = 0.01 BAM) so any ledger slice can be priced; decide funding of redemption (issuer pays vs redeemer is reimbursed) even if payout is later.
- Closed periods are immutable: post-close reversals become a **credit adjustment in the next period**, with a reference.
- A per-company statement export (CSV) in the pilot, so the company can verify issuance against its own sales; this doubles as the cheapest fraud-review tool for the company.
- Separate pilot/test tenants from production data.
**Detection:** Statement totals differ from a recomputation; company contests an item without evidence on file.
**Phase:** P2 (ledger schema), P6 (statements), P8 (period close).

---

## Moderate Pitfalls

### Pitfall 13: Offline scanning trusted or half-built
**What goes wrong:** The shopper app queues scans offline and syncs later: token expiry and the freshness window cannot be enforced, two devices queue the same receipt, a tampered local queue carries edited amounts, and the pair-anomaly picture is unreliable.
**Prevention:** **Make v1 online-only for crediting**: offline shows a clear message and queues nothing. If offline is later required: store only the raw payload, capture time and device signature, no amounts; server re-parses and re-validates on sync; credit stays `PENDING_REVIEW` (never auto-vested); first-sync-wins dedupe via the same unique constraint; measure the window from receipt time, flag any offline-originated credit for pair analysis. Customer-side offline QR generation is still required (Pitfall 5), so these are separate decisions.
**Phase:** P4 (decide online-only), later milestone for any offline queue.

### Pitfall 14: Shared or weak shopper accounts destroy attribution
**What goes wrong:** Cashiers share one login on a till tablet; staff turn over but accounts persist; a leaver's session still works. Pair analytics then blame nobody or the wrong person.
**Prevention:** One account per person, PIN or biometric unlock, session timeout, company can deactivate a shopper instantly (token revocation honoured server-side, not just expiry); shopper belongs to exactly one company (already decided) and is enforced in every query (tenant scoping test: a shopper of company A cannot read or credit for company B).
**Phase:** P1 (RBAC and tenancy), P6 (deactivation UI).

### Pitfall 15: The alert and dispute are treated as controls but are not reliable
**What goes wrong:** Push delivery fails, users ignore alerts, dispute windows are too short, dispute adjudication has no owner or SLA, and customers file disputes for legitimate credits to reverse points for spurious reasons.
**Prevention:** In-app history is the source of truth, push is a convenience; dispute window of at least 30 days; dispute creates a hold plus a review item for the company and admin (not an automatic permanent reversal and not an automatic receipt release); define who decides (company first, admin escalation) and SLAs; limit dispute frequency per customer; record outcomes for tuning.
**Phase:** P5 (alerts and dispute), P6 (review queue).

### Pitfall 16: Fraud rules shipped as hard blocks with no tuning data
**What goes wrong:** Thresholds guessed in advance block honest regulars (a family buying daily) or are trivially evaded; the review queue floods; operators ignore it.
**Prevention:** Start in shadow/flag mode with a configurable rule set (thresholds in config, audit of every rule hit); measure precision from reviewed outcomes; promote only high-precision rules to hold. Keep each decision explainable (rule ID and inputs stored) for disputes and for privacy reasons (Pitfall 11).
**Phase:** P5 (rule engine), P8 (tuning).

### Pitfall 17: Receipt timestamps and time zones
**What goes wrong:** POS clocks drift or are set wrongly; DST changes; UTC vs local mismatch in the freshness check; a legitimate receipt rejected as "from the future" or "too old".
**Prevention:** Parse receipt time as local B&H time (Europe/Sarajevo) and store UTC; allow bounded clock skew (for example 5 minutes into the future); log skew per issuer; the freshness window is configurable per company during the pilot.
**Phase:** P3.

### Pitfall 18: Client-contract drift on error and state codes
**What goes wrong:** The scan endpoint returns many outcomes (duplicate, expired token, wrong issuer, too old, unparsable, flagged-pending) and clients show a generic failure, so cashiers retry (creating more duplicates and confusion) or learn how to probe rules.
**Prevention:** Enumerate machine-readable error codes in `contract/openapi.json` (Problem Details), give the shopper only the minimum needed ("receipt already used", not who used it), and a distinct non-retryable vs retryable classification; regenerate all three clients in the same change (project rule).
**Phase:** P1 (contract), P4.

---

## Minor Pitfalls

### Pitfall 19: Duplicate-oracle probing
**What goes wrong:** A cashier can test whether arbitrary receipt numbers were already claimed.
**Prevention:** Same response shape for all rejections to shoppers; rate-limit scan attempts per shopper; log probing patterns.

### Pitfall 20: Test data and PRD leftovers
**What goes wrong:** PRD items such as `NoOpPasswordEncoder`, H2-only tests, long-lived JWTs or LinkedIn leftovers creep back in.
**Prevention:** Ignore PRD tech choices (project decision); Keycloak/OIDC with short-lived tokens; PostgreSQL in tests.

### Pitfall 21: Social login account linking
**What goes wrong:** One person with Google and Facebook gets two customer accounts and two balances; or an email-based merge lets an attacker take over an account.
**Prevention:** Link identities only on verified email plus explicit user action; one customer per verified identity; self-dealing check uses linked identities (Pitfall 4).

### Pitfall 22: Analytics that leak across tenants
**What goes wrong:** Company portal aggregates or exports include another company's customers (platform-wide points make cross-company queries tempting).
**Prevention:** Tenant-scoped queries by construction (company ID from the token, never from the request); a company sees only its own issued entries and flagged items; negative tests for cross-tenant reads.

---

## Phase-Specific Warnings

| Phase topic | Likely pitfall | Mitigation |
|-------------|----------------|------------|
| P0 Receipt discovery and legal scoping | Designing the parser from guesses; "verified" claimed for unverified receipts; privacy deferred | Collect real receipts first; rename status to `PARSED_UNVERIFIED`; engage counsel on B&H data law and points tax treatment |
| P1 Foundation (roles, auth, contract) | Tenant leakage; shared logins; amount field sneaking into shopper schema | Tenant scoping tests; per-person shopper accounts; contract rule "no amount in shopper requests" |
| P2 Ledger and reward engine | Float money; mutable balances; no rate snapshot; spendable at once | Integer minor units and bps; append-only ledger; snapshot fields; `PENDING` and vested states |
| P3 Receipt ingestion | Wrong dedupe key; check-then-insert; locale parse; issuer not bound; window too loose | Canonical identity plus unique constraint; idempotency keys; fixture suite; issuer registry; tight freshness window; verifier interface |
| P4 Customer QR and shopper scan flow | Static screenshot QR; client-parsed amount; offline queue | Rotating device-signed single-use token; server parses raw payload; online-only credit in v1 |
| P5 Fraud signals, dispute, reversal | Alert mistaken for collusion control; negative balances; receipt re-release; hard-block rules | Pair analytics and review queue as primary control; compensating entries and negative-balance policy; burned receipts; shadow mode first |
| P6 Company portal and admin | Alert fatigue; cross-tenant data; no evidence for disputes | Prioritised review queue with rule IDs; scoped queries; statement export |
| P7 Redemption | Redeeming unvested or reversed points; race with reversal | Vesting enforced; per-account serialisation; concurrency tests |
| P8 Pilot hardening | No retention jobs; settlement unreconcilable; thresholds untuned | Retention and erasure procedure; nightly reconciliation; threshold tuning from pilot data; period-close adjustment rule |

---

## Requirement Hardening Checklist (for roadmap and requirements)

Concrete, testable statements to add or tighten:

1. The shopper scan request contains only the raw receipt payload, the customer token and an idempotency key; the API rejects any amount, percentage or points property (contract test on all clients).
2. Receipt canonical identity is defined from real B&H samples; a unique database constraint enforces one claim per canonical receipt; N concurrent scans of one receipt yield exactly one credit.
3. A repeated request with the same idempotency key returns the original result; a different key for a claimed receipt returns "already claimed".
4. Receipt issuer must match a tax ID registered for the shopper's company; otherwise reject.
5. Receipt must be within a configurable freshness window of scan time (default tight); older receipts go to review, never auto-credit.
6. Receipt status vocabulary: `PARSED_UNVERIFIED`, `VERIFIED` (future), `REJECTED`; "verified" is not used for v1.
7. Customer identity QR carries an opaque single-use token with expiry of at most 60 s, replay-rejected, device-key-signed.
8. Money in integer minor units, rates in basis points, one server-side formula with a named rounding mode; clients never compute points.
9. Every ledger entry stores issuer, receipt claim, amount, rate and category snapshot, rounding mode, status, actor, reason, idempotency key, UTC time and local business date; the ledger is append-only.
10. Points are `PENDING` for a configurable vesting period before redeemable; reversal after redemption produces a negative balance that blocks redemption, never a silent clamp.
11. Reversed-for-fraud receipts stay burned; release of a receipt requires an admin action with audit.
12. Caps: per receipt, per customer per day, per shopper per day, per company per day; all configurable.
13. Shopper-pair and per-shopper analytics and a flagged-activity queue are available to the company from the first pilot day; fraud rules run in shadow mode first.
14. Self-dealing (shopper crediting a linked own account) is blocked or flagged.
15. Credit scanning is online-only in v1; the shopper app does not queue credits offline.
16. Automated rules may hold or flag; a human decision is recorded for any adverse customer outcome (reversal, suspension).
17. Retention schedule and erasure/anonymisation procedure exist for receipt payloads and customer profiles; hosting region is chosen with data protection in mind; customer terms cover reversal, negative balance, dispute and points value.
18. Closed settlement periods are immutable; later reversals become next-period adjustments.
19. Tenant isolation negative tests for every company-portal and shopper endpoint.
20. Positive and negative tests for each of the above; checks that could not run (for example iOS on Windows) are reported as not run.

---

## Items to Re-validate (research flags)

- **P0 (blocking):** actual QR content and verifiability of the pilot shop's receipts (amount, timestamp, issuer ID, receipt number, signature or URL). Not found in an official source during this research.
- **P0:** RS tax authority receipt-check options (one source describes digital receipt checking as planned in 2022; current status unconfirmed) and whether any machine-readable verification is permitted for third parties.
- **P0/P8:** FBiH Law on Fiscalization of Transactions (published 2026) application timeline and bylaws; Brcko rules. Verify against the official gazettes.
- **P0/P8:** B&H data protection law specifics (gazette number, effective date, registration and DPO duties, automated decisions) with local counsel.
- **P0:** tax treatment of points (discount vs voucher) and consumer-protection terms for loyalty schemes.

## Sources

- B&H and RS fiscalization (MEDIUM/LOW, secondary or draft texts, verify in official gazettes): Zakon o fiskalizaciji RS, https://www.paragraf.ba/propisi/republika-srpska/zakon-o-fiskalizaciji.html ; RS digital receipt check news, https://www.fiscal-requirements.com/news/1458-in-the-republic-of-srpska-customers-will-soon-be-able-to-digitally-check-fiscal-receipts-as-well-as-report-taxpayers ; FBiH new fiscalization law material, https://unija.com/bs/novi-zakon-o-fiskalizaciji-fbih/ and https://fbihvlada.gov.ba/uploads/documents/prijedlog-zakona-o-fiskalizaciji-b-1-dio_1764849616.pdf ; FBiH older Law on Fiscal Systems 81/09, https://fuzip.gov.ba/wp-content/uploads/2022/09/Zakon_o_fiskalnim_sistemima_sl_novine_fbih_broj_81_2009-9.pdf
- B&H data protection (MEDIUM): English text, https://bhas.gov.ba/data/Dokumenti/pdf/Zakon_o_zastiti_licnih_podataka_12-25_EN.pdf ; summary, https://www.fiscal-requirements.com/news/4520-bosnia-and-herzegovina-aligns-with-gdpr-new-data-protection-law-from-october-5-2025 ; coverage, https://n1info.ba/english/news/bosnias-new-personal-data-protection-law-introduces-stricter-rules/
- Fraud mechanics, idempotency, append-only ledger, token replay, rounding: established engineering and loyalty-fraud practice (HIGH for mechanics; no single source; project-specific application is this document's own analysis).
