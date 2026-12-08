# Feature Research

**Domain:** Multi-company, receipt-based loyalty/rewards platform (platform-wide points, shopper-scanned fiscal receipts), launch market Bosnia & Herzegovina
**Researched:** 2026-12-08
**Overall confidence:** MEDIUM. Loyalty/fraud feature landscape is well established (MEDIUM-HIGH, partly vendor material). B&H fiscal-receipt facts are mixed: law status HIGH, Republika Srpska QR payload MEDIUM-LOW (inferred from the Serbian twin system), Federation QR payload and Brcko unverified. See "B&H Fiscal Receipt Findings".

Confidence tags in this file are my judgment from source type (official/legal text = HIGH, vendor/news = MEDIUM, inference = LOW). The classify-confidence seam was not run.

---

## B&H Fiscal Receipt Findings (read first: they change requirements)

### What is verified, by jurisdiction

| Jurisdiction | Status (as of 2026-12) | QR / verification | Confidence |
|---|---|---|---|
| **Republika Srpska (RS)** | New e-fiscalization law (Sl. glasnik RS 15/2022) is live. Rollout in groups; ~15,000 devices fiscalized by Nov 2024; deadline for groups 1-2 passed; RS Tax Administration issued record fines in 2025. Receipts can also be electronic (email/link). | QR is a mandatory receipt element (Art. 5(2) pt 17). Printed receipt: QR holds the electronic-signature elements. Electronic receipt: verification hyperlink. Buyer verifies by scanning; verification host is `suf.poreskaupravars.org` (verify page `/verify/`, complaint page `/CustomerReport/Complain`). A 2022 summary says receipts stay checkable for 10 years. | HIGH for law/QR existence; MEDIUM for host/10 years |
| **Federation of BiH (FBiH)** | New Law on Fiscalization of Transactions (Sl. novine FBiH 9/26, in force 12 Feb 2026). **Not yet applied.** Applies only after bylaws and the Central Fiscalization Platform (CPF) exist, latest August 2027; B2C phase-in up to 2 more years. Until then the 2009 Law on Fiscal Systems (SN FBiH 81/09) governs. As of Nov 2026 no implementing bylaws seen published. | New law: QR code or link is a mandatory receipt element; **its data content is delegated to a Minister's bylaw that I could not find** (Art. 18 pt s). Buyers may verify via CPF by QR/link within **60 days** of issue (Art. 23). Receipts are retained 11 years by the taxpayer (Art. 25). | HIGH for law text; the bylaw content is UNVERIFIED |
| **Brcko District** | Government adopted a *draft* fiscalization law in July 2026 (electronic fiscal receipts, QR on every receipt, real-time link to the District Finance Directorate). Whether the Assembly passed it and from when it applies: UNVERIFIED. Existing system since 2019 rollout under the old fiscal-systems law. | Draft: QR printed on each receipt to check registration. No format found. | MEDIUM (one news item) |

### What the RS QR contains (inferred, treat as a hypothesis to confirm with real receipts)

RS runs the TaxCore "SUF" system (same product family as Serbia's `suf.purs.gov.rs`). Sandbox API docs from RS (`api.ofs.ba`) show verification URLs of the form `https://<host>.suf.poreskaupravars.org/v/?vl=<opaque payload>`, an invoice number like `RX4F7Y5L-RX4F7Y5L-138`, `totalAmount`, `sdcDateTime` (ISO 8601 with zone), `requestedBy`/`signedBy`, a counter like `100/138PP`, and a `journal` text. A third-party Serbian parser (`turanjanin/serbian-fiscal-receipts-parser`) decodes the Serbian `vl` blob offline as base64 binary:

| Offset | Size | Field |
|---|---|---|
| 0 | 1 | version |
| 1 | 8 | requestedBy (ASCII) |
| 9 | 8 | signedBy (ASCII) |
| 17 | 4 | totalCounter (LE) |
| 21 | 4 | transactionTypeCounter (LE) |
| 25 | 8 | totalAmount (LE) |
| 33 | 8 | date/time (BE) |
| 41 | 1 | invoiceType |
| 42 | 1 | transactionType |
| 43 | 1 + n | buyerId length + buyerId |
| ... | 256/512 | encrypted internal data, then 256-byte signature |
| last 16 | 16 | MD5 of preceding bytes |

Total length 572-848 bytes. The PFR invoice number is `requestedBy-signedBy-totalCounter`, which matches the RS sandbox examples. **This layout is verified only for Serbia, by a third-party parser. Whether real RS production receipts use the identical layout is UNVERIFIED.** The RS PDF guide from the Tax Administration is Cyrillic with a broken font encoding and could not be extracted.

### Consequences for features (these are requirements-level, not implementation detail)

1. **The QR carries total amount and time but not seller identity or line items.** Seller (TIN/company), items and categories live behind the verification page/journal. So:
   - "Amount cannot be edited by shopper" is achievable offline (read `totalAmount` from the blob).
   - "Receipt belongs to the shopper's company" is NOT achievable offline unless the company registers its fiscal-device identifiers (`requestedBy`/`signedBy` values) at onboarding, or the platform fetches the verification page. Hypothesis, validate on real receipts.
   - "Reward per bonus category" needs item data. Either the shopper picks the category (reintroduces a manipulation lever: choosing the highest-percentage category) or the platform fetches item lines from the verification page (fragile, categorisation mapping needed). **This is a decision the requirements must make explicitly.**
2. **Offline parse + dedupe does not prove authenticity.** The MD5 tail is an integrity checksum anyone can recompute; the RSA signature cannot be validated without the authority's key/service. A forged QR with a different amount and a recomputed hash passes offline checks. Real authenticity = asking the authority's verification service. A documented public machine API for third-party receipt lookup in RS was not found (UNVERIFIED); scraping `suf.poreskaupravars.org/v/` is technically possible but legal/terms status is unknown. PROJECT.md's "pluggable verifier, v1 parses and dedupes" is therefore weaker in B&H than it sounds; recommend the pilot ships an online-verify adapter for RS if permitted, or accepts residual forgery risk and says so.
3. **The receipt QR is not a secret.** Anyone who photographs a receipt can submit it. Mitigations are product features: receipt age window, seller-binding, shopper-must-be-present flow, uniqueness, velocity caps.
4. **Non-sale documents must be rejected.** `invoiceType` / `transactionType` distinguish normal, proforma, copy, training and advance documents and sales vs refunds. RS sandbox docs mark copies ("KP") as non-fiscal. A copy or refund receipt must never earn points; a refund receipt should trigger clawback of the original reward.
5. **Pilot location matters.** FBiH receipts today (2009 regime) are not guaranteed to carry a parseable QR (UNVERIFIED either way: I could not find a statement of what current FBiH fiscal receipts print). FBiH under the new law will be checkable via CPF, but the QR content bylaw is not published. Practically, the pilot company should be RS-based (or confirmed to emit a parseable SUF-style QR). Brcko: draft only.
6. **Verification windows differ.** FBiH: 60 days after issue. RS: reported as 10 years. A receipt-age window of hours or days (anti-fraud) sits comfortably inside both.

### Could not verify (do not treat as fact)

- Exact byte layout/semantics of the RS production QR (only the Serbian parser layout and RS sandbox JSON field names were seen).
- Whether the RS verification page or any RS endpoint can be used programmatically by a private platform, and its terms and rate limits.
- Contents of the FBiH QR bylaw (not published as of last check) and the date the new FBiH law actually starts applying (law says latest August 2027).
- What receipts from current FBiH fiscal devices print (QR or not).
- Whether the Brcko draft was enacted, its date, and any QR format.
- Whether receipts from RS devices not yet migrated to the new system carry a QR (the phase-in is staggered; ~7,000 taxpayers had not started fiscalization in June 2025).
- B&H law on loyalty-point tax treatment, point expiry limits, and whether cash-out of points would be e-money / payment-service regulated.

---

## Feature Landscape

Complexity: LOW = days, MEDIUM = 1-2 weeks of one stack, HIGH = multi-stack or design-risk heavy.

### Category A: Identity, Roles, Access

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Four roles with RBAC (Admin, Company, Shopper, Customer) | Core model in PROJECT.md | MEDIUM | Shopper bound to exactly one company; company users scoped to their company's data only. Enforce server-side per tenant. |
| OIDC login (Keycloak per template), Google and Facebook social login | PRD requirement; low-friction customer signup | MEDIUM | Facebook login is rarely needed for a B&H pilot; confirm priority. Mobile uses its own OIDC client (`<realm>-mobile`). |
| Company-managed shopper lifecycle (invite, activate, deactivate, lose device) | Shop staff churn constantly | MEDIUM | Deactivation must immediately block scanning and stay in the audit trail. |
| Session/device management for shopper scanner | Shared tills and lost phones | MEDIUM | Short-lived tokens, per-device binding, remote revoke. |
| Customer QR identity that is not a static PII identifier | Customer shows QR to a cashier | MEDIUM | Short-lived signed token (rotates, e.g. 30-60 s) with no name/phone inside; resists screenshots shared with a colluding shopper. |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Step-up auth (biometric/PIN) for high-value actions (redemption, profile change) | Cuts account-takeover loss | MEDIUM | Needs KMP secure storage per `kmp-conventions`. |
| Per-shopper device attestation | Raises cost of scripted abuse | HIGH | Play Integrity / App Attest; defer past pilot. |

### Category B: Receipt-Based Earning (core)

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Shopper scans customer QR then fiscal receipt QR in one flow | Defining flow | MEDIUM | Camera scanning on KMP (Android and iOS); iOS only verifiable in CI. |
| Receipt QR parsing with amount read-only | Core Value | MEDIUM | Parse on server (never trust client-supplied amount). Client sends raw QR string; server decodes. Parser is per-jurisdiction and pluggable. |
| Receipt uniqueness (one receipt rewards once, platform-wide) | Core Value | MEDIUM | DB unique constraint on normalised invoice identity (RS: requestedBy + signedBy + totalCounter, plus signature hash as a second key). Idempotent API with request id so retries do not double-credit or false-reject. |
| Reject non-sale and non-normal documents (copy, proforma, training, refund) | Real receipts include these types | MEDIUM | Depends on payload `invoiceType`/`transactionType` (UNVERIFIED for RS). |
| Receipt age window | Stops old-receipt farming | LOW | From payload date/time; configurable. Also require scan-time proximity to purchase for in-store flow. |
| Percentage-based reward from company-defined bonus categories | Product model | MEDIUM-HIGH | See finding 1: category cannot come from the QR. Requirements must choose shopper-selected category vs. item-line retrieval. Round once, in integer points, with a documented rule. |
| Reward preview and confirmation screen for shopper | Prevents cashier errors | LOW | Read-only: shows amount from receipt, category, points. |
| Seller-company binding (receipt must belong to shopper's company) | Prevents cross-company and borrowed-receipt abuse | MEDIUM-HIGH | Needs registered fiscal-device identifiers or online lookup (see finding 1). |
| Immediate credit plus customer alert (per PROJECT.md decision) | Smooth checkout | LOW | See Revisit note under Fraud. |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Online authority verification adapter (RS SUF) | Turns "parsed" into "verified"; kills forged QR | HIGH | Biggest fraud lever available; legal/terms and API access UNVERIFIED. Pluggable interface from day one so it can be added without redesign. |
| Customer self-scan of own receipt (claim later) | Lets customers earn when shopper forgot | MEDIUM | Re-opens fraud surface; defer. Needs the same dedupe. |
| Item-level rewards (per product, GTIN) | Category accuracy, campaigns | HIGH | Needs item data from verification page; FBiH law makes GTIN a receipt element in future. v2+. |

#### Anti-Features

| Feature | Why Requested | Why Problematic | Alternative |
|---------|---------------|-----------------|-------------|
| Manual receipt/amount entry by shopper | Handles unreadable QR | Directly violates Core Value | Rescan; fallback to manual-review queue handled by company admin with audit, never to direct credit |
| Photo/OCR receipt upload by customer | Popular in Western apps (Fetch-style) | Image fraud (edited/AI-generated receipts), no authoritative amount, OCR cost | Fiscal QR only; it is the advantage of fiscalised markets |
| Static customer QR with phone number or ID inside | Simple | Screenshot sharing, PII exposure | Rotating signed token |

### Category C: Points Ledger

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Append-only double-entry ledger (issue, redeem, reverse, adjust) | Auditability, settlement base | HIGH | Never update or delete rows; reversal is a new entry linked to the original. Integer points. Balance = sum of entries (with maintained snapshot). Each entry carries company, receipt id, actor, reason code. |
| Per-company and platform-wide balances | Settlement and customer balance | MEDIUM | Customer balance is platform-wide; company liability is derived from entries tagged to the issuing company. |
| Transaction history for customer (with receipt reference, company, status) | Trust | LOW | Show reversal and dispute status inline. |
| Concurrency-safe balance operations | Money-like data | MEDIUM | Serializable or row-lock strategy; test double-submit and parallel redeem. |
| Admin manual adjustment with mandatory reason and audit | Support reality | LOW | Two-person rule is a differentiator, not required in pilot. |
| Available vs pending balance | Fraud-aware UX | MEDIUM | Points show immediately but may be redeemable only after a hold; see Fraud. Cheap defence against collusion-then-cash-out. |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Points expiry with warning notifications | Controls liability | MEDIUM | Consumer-protection and tax rules in B&H UNVERIFIED; defer past pilot. Ledger must be designed so expiry entries can be added later. |
| Ledger reconciliation report (ledger total vs per-company totals) | Catches bugs early | LOW-MEDIUM | Cheap, high trust; ship a nightly check. |
| Tiers/status levels | Engagement | MEDIUM | Not needed for pilot. |

#### Anti-Features

| Feature | Why Requested | Why Problematic | Alternative |
|---------|---------------|-----------------|-------------|
| Mutable balance column as source of truth | Simple | Un-auditable, race bugs | Ledger entries as truth, balance as cache |
| Company-defined point value or conversion rate in v1 | Flexibility | Breaks platform-wide fungibility and settlement | One platform point unit; companies define percentages only |
| Transferring points between customers | Gifting | Laundering path for collusion | Not in v1 |

### Category D: Redemption

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Redeem platform-wide points at a company (customer shows redemption code, shopper confirms) | PROJECT.md requirement | MEDIUM-HIGH | Redemption debits ledger and creates settlement liability to the redeeming company. Short-lived code, one-time use, idempotent. |
| Redemption catalogue or value rule defined per company | Customers need something to redeem for | MEDIUM | **Open decision**: fixed discount vouchers, product rewards, or points-as-money at a fixed rate. Decide in requirements. |
| Insufficient-balance and pending-balance checks, clear errors | Basic correctness | LOW | Negative tests required. |
| Redemption receipt/confirmation for both sides | Dispute evidence | LOW | |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Redeem on the same fiscal receipt (discount applied as receipt line) | Seamless | HIGH | Couples to POS/fiscal device; out of reach for v1. |
| Partner-funded reward catalogue across companies | Network effect | HIGH | Needs settlement before it makes sense. |

#### Anti-Features

| Feature | Why Requested | Why Problematic | Alternative |
|---------|---------------|-----------------|-------------|
| Cash-out of points to bank/wallet | Customers like cash | Likely e-money/payment-service regulation (UNVERIFIED for B&H), refund fraud, AML exposure | Redeem for goods/discounts only |

### Category E: Disputes and Reversals

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Customer alert on every credit with "Not mine / wrong" dispute action | PROJECT.md decision; the collusion defence | MEDIUM | Alert includes company, amount, points, time, receipt reference. |
| Dispute workflow with states (open, in review, upheld, rejected) and reasons | Reviewable, measurable | MEDIUM | Reason codes (not my purchase, wrong amount, never at this shop). Evidence = receipt data, shopper, customer history. |
| Reversal as ledger entry linked to original reward | Auditability | MEDIUM | Includes reversal of a reward whose points were already spent: decision needed (negative balance vs. recover from future earnings vs. company bears). Recommend allow negative balance with earning offset and block redemption. |
| Reversal triggered by fraud flag, dispute, or refund receipt | PROJECT.md | MEDIUM | All go through one reversal service with reason codes and actor. |
| Dispute time limit and SLA shown to customer | Expectation setting | LOW | |
| Notification of outcome to customer and shopper/company | Closure | LOW | |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Auto-resolution rules (e.g. dispute on receipt later confirmed as refunded) | Reduces review load | MEDIUM | Needs refund-document detection. |
| Dispute abuse scoring (customers disputing many legitimate rewards) | Protects companies | MEDIUM | Defer past pilot. |

#### Revisit (PROJECT.md flagged "Revisit, collusion exposure")

Auto-credit with after-the-fact dispute only catches collusion when the customer is an honest victim; a colluding shopper-customer pair will never dispute. The compensating control is detection signals (Category F) plus a **redemption hold on newly earned points** (pending balance) so a fraud flag can reverse before cash-like value leaves. This is cheap and keeps the checkout experience. Recommend requirements adopt it.

### Category F: Fraud Detection and Review Tooling

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Duplicate receipt rejection with clear reason to shopper | Core Value | MEDIUM | See Category B. Also log the attempt (repeat attempts by one shopper are a signal). |
| Rule engine with configurable thresholds (per-customer daily cap, per-shopper velocity, per-company cap, minimum/maximum amount) | PROJECT.md | MEDIUM-HIGH | Thresholds as config in DB, editable by admin, versioned. Rules return a decision (allow, allow-and-flag, block) with a human-readable explanation. |
| Shopper-customer pair anomaly flags (same pair repeatedly, shopper rewards its own relatives, concentration of rewards on few customers) | PROJECT.md collusion threat | HIGH | Windowed aggregates; start with simple ratio and count rules, no ML. |
| Flag queue for company (own shoppers) and admin (system-wide) | PROJECT.md | MEDIUM | Item shows rule hits, receipt data, shopper and customer pseudonym, history. Claim/assign, decide, add note. |
| Decision audit trail (who, when, which rule, outcome, reversal) | PROJECT.md | MEDIUM | Immutable events; ties to ledger reversal. |
| Shopper suspension and customer blocking | Enforcement | LOW-MEDIUM | Reasons recorded; appeals path is differentiator. |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Shadow mode for new rules (log would-have-flagged without acting) | Safe tuning with little data | MEDIUM | Valuable because a pilot has very few events. |
| Per-company risk score and shopper trust score | Prioritises review | MEDIUM-HIGH | Needs data volume; v1.x. |
| Geo/time plausibility (scan location vs. shop location, receipt time vs scan time) | Catches borrowed receipts | MEDIUM | Needs company location registry and location permission. |
| Receipt-authority online verification result as a signal | Strongest authenticity signal | HIGH | See Category B. |
| Case management with linked entities (shopper, customer, device) | Investigations | HIGH | v2+. |

#### Anti-Features

| Feature | Why Requested | Why Problematic | Alternative |
|---------|---------------|-----------------|-------------|
| ML fraud scoring in v1 | Sounds modern | No labelled data in a one-company pilot; opaque decisions | Explicit rules with explanations; collect labelled outcomes for later |
| Auto-ban on first flag | Fast enforcement | False positives destroy trust | Flag, hold, review; auto-block only for hard rules (duplicate, bad document type) |
| Letting shopper see why a scan was blocked in detail | Transparency | Teaches evasion | Generic reason to shopper; detail to reviewer |

### Category G: Company Portal and Analytics

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Bonus category and percentage management with effective dates and history | Product model | MEDIUM | Changes apply only to future rewards; keep the rate used on each reward record. |
| Shopper management (invite, deactivate, list) | PROJECT.md | MEDIUM | |
| Points issued/redeemed, receipts count, total basket value, by period | Baseline analytics | MEDIUM | |
| Breakdown by category and by shopper | Basic analysis | MEDIUM | |
| Flagged-activity review (own shoppers) | PROJECT.md | MEDIUM | See Category F. |
| CSV export of rewards and ledger entries | Finance teams need it | LOW | Precursor to settlement statements. |
| Strict tenant isolation | Multi-company trust | MEDIUM-HIGH | Company never sees another company's data nor customer identities beyond need. |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Repeat-customer and retention metrics (new vs returning, frequency) | Shows value of the programme | MEDIUM | Platform-wide points make cross-company "also shops elsewhere" insight valuable but privacy-sensitive; aggregate only. |
| Campaign boosts (time-boxed higher percentage) | Marketing lever | MEDIUM | v1.x once base works. |
| ROI view: points cost vs attributable revenue | Retention of paying companies | MEDIUM-HIGH | Attribution is soft; label estimates. |
| Admin dashboard of platform health (fraud rate, dispute rate, reversal rate) | Operator confidence | MEDIUM | Proves the pilot success metric (fraud rules visibly blocking). |

#### Anti-Features

| Feature | Why Requested | Why Problematic | Alternative |
|---------|---------------|-----------------|-------------|
| Shopper leaderboards/commission per awarded point | Motivates staff | Gives shopper financial incentive to inflate or collude | If used, rank by neutral metrics (signups), never by points awarded |
| Company access to full customer lists/personal data | CRM appetite | GDPR-style exposure, platform trust | Pseudonymous customer ids, aggregated stats |

### Category H: Notifications

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Push + in-app inbox for: points credited, reversal, dispute outcome, redemption | Credit alert is the collusion control | MEDIUM-HIGH | FCM and APNs; iOS push only verifiable on device/CI. In-app inbox as the reliable fallback if push is denied. |
| Flag/dispute alerts for company and admin (in-app, email) | Review SLA | MEDIUM | |
| Per-type notification preferences (marketing separate from transactional) | Privacy law and trust | LOW-MEDIUM | Credit/reversal alerts are not optional; they are security notices. |
| Delivery tracking and retry, idempotent sends | Avoid duplicates or lost alerts | MEDIUM | Outbox pattern. |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Localised message templates (Bosnian/Serbian/Croatian, English) | Market fit | LOW-MEDIUM | Decide languages in requirements. |
| Balance and expiry reminders | Engagement | LOW | Requires expiry first. |

#### Anti-Features

| Feature | Why Requested | Why Problematic | Alternative |
|---------|---------------|-----------------|-------------|
| SMS as primary channel | Reach | Per-message cost, deliverability, phone number PII | Push + in-app + email |

### Category I: Multi-Company Settlement

#### Table Stakes (v1 scope per PROJECT.md: data only, no payout)

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Per-company ledger totals: points issued, points redeemed at the company, net position | Foundation of any later settlement | MEDIUM | Issuer of points (company that rewarded) is different from redeemer; both must be on every entry. |
| Period statements (month) exportable | Finance and audit | MEDIUM | Includes reversals in the period they occur, with reference to original. |
| Reversal-aware reporting | Avoid overpayment | MEDIUM | Reversals net out against issued points. |

#### Differentiators (later)

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Automated invoices/payout instructions between platform and companies | Closes revenue loop | HIGH | Pricing model undefined; B&H VAT/accounting treatment UNVERIFIED. |
| Breakage and liability reporting (IFRS 15 style) | Company finance | HIGH | Only relevant once expiry exists. |
| Settlement dispute workflow | Trust between companies | HIGH | v2+. |

#### Anti-Features

| Feature | Why Requested | Why Problematic | Alternative |
|---------|---------------|-----------------|-------------|
| Real-time inter-company cash settlement per transaction | Fairness | Complexity, credit risk on platform | Periodic netting statements; deferred settlement exposes the platform to credit risk, so decide who bears it before payout is built |

### Category J: Privacy and Data Protection (GDPR-style)

Legal anchor: B&H has a new Law on Personal Data Protection (Sl. glasnik BiH 12/25), GDPR-aligned; sources agree it applies from about 4-5 October 2025 but differ on exact entry-into-force dates (HIGH that it exists, MEDIUM on dates). Obligations such as breach-notification timing, DPIA triggers and fines were not verified against the text. Legal review is required before launch.

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| Privacy notice and explicit consent at signup, separate consent for marketing | GDPR-style law | LOW-MEDIUM | Store consent version and timestamp. |
| Data minimisation: store only what earning and fraud logic need | Principle of law and attack-surface reduction | MEDIUM | Keep amount, time, seller, invoice identity, counters. Do not store buyer-id from the receipt unless needed. |
| Customer data export (access/portability) | Data-subject right | MEDIUM | Machine-readable (JSON/CSV) of profile, ledger, disputes. |
| Account deletion with anonymisation, retaining ledger for accounting | Data-subject right vs financial records | MEDIUM-HIGH | Replace identity with irreversible pseudonym; keep ledger rows. Needs a defined retention schedule. |
| Role-scoped PII visibility; company sees pseudonymous customers | Purpose limitation | MEDIUM | Admin PII views logged. |
| Access logging for admin/support views of personal data | Accountability | LOW-MEDIUM | |
| Retention policy and purge jobs (fraud logs, notification logs, device data) | Storage limitation | MEDIUM | |
| Controller/processor roles and data-processing agreement with each company | Multi-company platform | LOW (legal) | Platform vs company roles (joint vs separate controllers) is a legal decision; flag. |
| Secure handling: encryption in transit/at rest, no secrets in repo | Security principle | LOW-MEDIUM | Template rules already cover secrets and env-only config. |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| In-app privacy dashboard (consents, who can see what, download, delete) | Trust | MEDIUM | |
| Per-company data-sharing visibility for customers | Transparency in a multi-company network | MEDIUM | |

#### Anti-Features

| Feature | Why Requested | Why Problematic | Alternative |
|---------|---------------|-----------------|-------------|
| Selling or sharing customer purchase data across companies | Data monetisation | Legal and trust risk | Aggregated, anonymised insights only |
| Hard-deleting ledger rows on erasure request | Literal compliance | Breaks accounting and settlement integrity | Anonymise identity, keep ledger |

### Category K: Admin Console and Audit

#### Table Stakes

| Feature | Why Expected | Complexity | Notes |
|---------|--------------|------------|-------|
| User and company management (create, suspend) | PROJECT.md | MEDIUM | Pilot: manual onboarding of one company is fine. |
| System-wide fraud review queue and rule configuration | PROJECT.md | MEDIUM-HIGH | Shares code with company queue, wider scope. |
| Immutable audit log for rewards, reversals, rule changes, admin actions | PROJECT.md | MEDIUM | Same event stream as fraud decision audit. |
| Receipt lookup by invoice identity | Support and disputes | LOW | |

#### Differentiators

| Feature | Value Proposition | Complexity | Notes |
|---------|-------------------|------------|-------|
| Impersonation-free support view (read-only "see what the customer sees") | Faster support | MEDIUM | |
| Self-service company onboarding | Scale | HIGH | Explicitly out of scope for pilot. |

---

## Feature Dependencies

```
Roles + OIDC login
    +--requires--> Company/Shopper management
                       +--requires--> Customer QR (rotating token)
                                          +--requires--> Receipt scan + parse (server-side)
                                                             +--requires--> Receipt uniqueness (DB constraint, idempotency)
                                                             +--requires--> Document-type/age checks
                                                             +--requires--> Seller-company binding  (needs device ids or online lookup)
                                                             +--requires--> Bonus category + percentage config
                                                                                +--requires--> Points ledger (append-only)
                                                                                                   +--requires--> Notifications (credit alert)
                                                                                                   +--requires--> Redemption
                                                                                                   +--requires--> Reversal service
                                                                                                                      +--requires--> Dispute workflow
                                                                                                                      +--requires--> Fraud flags + review queue
                                                                                                   +--requires--> Per-company ledger totals --> Settlement statements

Fraud rule engine ---enhances---> Receipt scan (allow/flag/block at credit time)
Pending balance (redemption hold) ---enhances---> Reversal (gives review time)
Online authority verification ---enhances---> Receipt scan; replaces forgery exposure
Audit trail ---required-by---> Reversal, fraud decisions, admin adjustments, PII access
Privacy: anonymisation ---constrains---> Ledger design (identity must be separable from entries)
Contract (OpenAPI) ---required-by---> every client feature (backend first, then web and KMP)
Expiry ---conflicts-with (for pilot)---> Settlement simplicity; defer
Cash-out ---conflicts---> Regulatory safety; do not build
```

### Dependency Notes

- **Ledger before everything money-like:** earning, redemption, reversal, settlement and analytics all read it. Design with a separable customer identity so anonymisation does not rewrite history.
- **Reversal service is shared:** disputes, fraud flags, admin adjustments and refund detection should all call one service; otherwise reversal logic fragments and settlement drifts.
- **Category source decides parser scope:** if bonus categories need item data, the receipt lookup adapter moves from "later" to "v1"; if shopper selects category, it stays pluggable but a cap/anomaly rule on category choice is needed.
- **Seller binding is a blocker for multi-company correctness:** without it a shopper can credit another shop's receipt to their company's rate.
- **Notifications enable the dispute control:** if push is denied the in-app inbox must still surface credits.

---

## MVP Definition

### Launch With (v1 pilot: one company, B&H, RS-based receipts)

- [ ] Four roles, OIDC login (Google; Facebook optional), company-scoped shoppers
- [ ] Rotating customer QR; shopper scan flow (customer QR then receipt QR), amount read-only, server-side parsing
- [ ] Receipt uniqueness, document-type rejection, age window, seller binding (device-id registration or lookup)
- [ ] Bonus categories with percentages; decide category source explicitly (see Category B)
- [ ] Append-only ledger, integer points, available/pending balance, reversal service
- [ ] Immediate credit with alert, dispute flow, reversal on dispute/flag
- [ ] Fraud rules: velocity, per-customer caps, pair anomaly, with explanations; company and admin review queues; audit trail
- [ ] Redemption at the company with a defined value rule
- [ ] Company analytics baseline (issued, redeemed, by category, by shopper) and CSV export
- [ ] Per-company ledger totals and monthly statement (data only)
- [ ] Privacy baseline: consent, export, deletion-by-anonymisation, role-scoped PII, access logging

### Add After Validation (v1.x)

- [ ] Online authority verification adapter for RS - trigger: legal/terms clarified and pilot shows forgery attempts
- [ ] Shadow-mode rules and risk scores - trigger: enough events to tune
- [ ] Campaign boosts, retention analytics - trigger: company asks after pilot
- [ ] FBiH parser (new law, CPF) - trigger: bylaw with QR content published and application date known
- [ ] Brcko parser - trigger: law enacted and QR format published
- [ ] Step-up auth, localisation, privacy dashboard

### Future Consideration (v2+)

- [ ] Settlement payouts and invoicing, breakage reporting
- [ ] Points expiry
- [ ] Item-level rewards, customer self-scan
- [ ] Device attestation, case management, ML signals
- [ ] Multi-country, self-service company onboarding

---

## Feature Prioritization Matrix

| Feature | User Value | Implementation Cost | Priority |
|---------|------------|---------------------|----------|
| Receipt scan, parse, uniqueness | HIGH | MEDIUM | P1 |
| Append-only ledger + reversal service | HIGH | HIGH | P1 |
| Fraud rules + review queue + audit | HIGH | HIGH | P1 |
| Credit alert + dispute | HIGH | MEDIUM | P1 |
| Seller-company binding | HIGH | MEDIUM-HIGH | P1 |
| Redemption | HIGH | MEDIUM-HIGH | P1 |
| Company analytics baseline | MEDIUM | MEDIUM | P1 |
| Privacy baseline | HIGH (legal) | MEDIUM-HIGH | P1 |
| Per-company ledger totals/statement | MEDIUM | MEDIUM | P1 |
| Pending balance (redemption hold) | HIGH | MEDIUM | P1 (recommended) |
| Online authority verification | HIGH | HIGH | P2 |
| Shadow-mode rules | MEDIUM | MEDIUM | P2 |
| Campaign boosts | MEDIUM | MEDIUM | P2 |
| Expiry, tiers, payout | MEDIUM | HIGH | P3 |

## Competitor / Pattern Analysis

| Capability | Western receipt-scan apps (Fetch/Ibotta style, vendor docs) | Coalition programmes | Our approach |
|---|---|---|---|
| Earning proof | Photo/OCR of paper receipt, duplicate matching on receipt id/time/total/hash, image forensics | Card or account swipe at POS | Fiscal QR: authority-signed, stronger than OCR if verified |
| Fraud | Duplicate, device fingerprint, rate limits, image tampering detection | Multi-accounting and manufactured spend; refunds must be reconciled against issuance | Rules + pair anomaly + refund-aware reversal; no image forensics needed |
| Settlement | Brand-funded offers | Operator clears: partners pay for issuance, redeemers are compensated; breakage-sharing negotiated; deferred settlement creates operator credit risk | Ledger data in v1; decide risk bearer before payout |
| Privacy | Large consumer data programmes | Shared data across partners | Pseudonymous, aggregated company views |

(Sources for this table are vendor and commentary pages: MEDIUM-LOW confidence; the point is the pattern, not the numbers.)

## Sources

- Law on Fiscalization of Transactions in FBiH, Sl. novine FBiH 9/26: Art. 5, 18, 19, 23, 25 (text extracted from `pufbih.ba` PDF): HIGH
- Lookuptax summary of FBiH law timeline (in force 12 Feb 2026, application at latest Aug 2027, 2009 regime continues, RS and Brcko separate): MEDIUM
- paragraf.ba, RS Law on Fiscalization (Sl. glasnik RS 15/2022) Art. 2, 5(2)17, 10, 12, 15: HIGH/MEDIUM
- paragraf.ba, 12 Jun 2025 RS fiscalization status; Jan 2026 RS fines report: MEDIUM
- fiscal-requirements.com, RS verification guide news (verify and complaint URLs on `suf.poreskaupravars.org`), RS customers can check receipts (10 years): MEDIUM
- poreskaupravars.org, "Uputstvo za provjeru fiskalnih racuna" (PDF, Cyrillic, text not extractable): used only to confirm scanning/hyperlink verification
- `api.ofs.ba` RS SUF ESIR API doc (sandbox `suf.poreskaupravars.org/v/?vl=`, invoice number, counters, copy marker): MEDIUM
- `turanjanin/serbian-fiscal-receipts-parser` `UrlDecoder` (Serbian `vl` layout): MEDIUM for Serbia, LOW for RS
- paragraf.ba, 17 Jul 2026, Brcko draft fiscalization law: MEDIUM
- B&H Law on Personal Data Protection (Sl. glasnik BiH 12/25) via DLA Piper, CMS, Vixio, fiscal-requirements summaries; official English text at `bhas.gov.ba`: MEDIUM (dates conflict)
- Receipt-fraud and loyalty vendor material (Snipp, Taggun, Klippa, Trueloyal/Zinrelo, Fetch business site) and coalition/breakage commentary (PwC, Deloitte, Oliver Wyman, American Banker, Growave): MEDIUM-LOW
