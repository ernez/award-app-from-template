# Requirements: My Award

**Defined:** 2026-12-08
**Core Value:** Every point awarded is tied to one real, unique fiscal receipt whose amount cannot be edited by the shopper.

## v1 Requirements

Pilot scope: one company in the Federation of B&H, a few shoppers, real customers. Each maps to roadmap phases.

### Identity & Access

- [ ] **AUTH-01**: User can sign in (email/password or Google) with one of four roles: Admin, Company, Shopper, Customer
- [ ] **AUTH-02**: Shopper belongs to exactly one company; a deactivated shopper loses access immediately
- [ ] **AUTH-03**: Company users only see their own company's data (server-enforced)
- [ ] **AUTH-04**: Company can invite and deactivate its shoppers

### Customer QR

- [ ] **QR-01**: Customer app shows a personal QR that rotates (about 60 s, single use, no personal data inside)
- [ ] **QR-02**: A used or expired customer QR is rejected

### Receipt Capture

- [ ] **RCPT-01**: Shopper scans the customer QR and the fiscal receipt QR; the request carries no amount, percentage or customer id
- [ ] **RCPT-02**: Reward amount is parsed server-side from the receipt; the shopper cannot enter or edit it
- [ ] **RCPT-03**: A receipt can earn points only once (database uniqueness on a canonical receipt identity, safe under parallel scans)
- [ ] **RCPT-04**: Non-sale documents (copy, proforma, training, refund) earn nothing
- [ ] **RCPT-05**: Receipt must be recent (configurable window) and issued by the shopper's company; otherwise rejected or sent to review
- [ ] **RCPT-06**: Unparseable or inconsistent receipts are rejected with a clear reason code, and every rejected attempt is logged
- [ ] **RCPT-07**: v1 receipts are labelled "parsed, unverified", and a verifier plug-in point exists for a future authority check
- [ ] **RCPT-08**: Real receipt samples from the pilot company are collected and the parser is built from them (gates the parser; Federation QR format is unpublished)

### Rewards & Ledger

- [ ] **LEDG-01**: Company sets one flat reward percentage (versioned, in basis points)
- [ ] **LEDG-02**: Points are credited immediately and appear as pending, then become redeemable after a configurable hold with no open dispute or flag
- [ ] **LEDG-03**: Ledger is append-only; corrections are compensating entries; every entry stores the rate and company
- [ ] **LEDG-04**: Customer can see available and pending balance and history
- [ ] **LEDG-05**: Points maths uses integers only, with one fixed rounding rule

### Disputes & Alerts

- [ ] **DISP-01**: Customer gets an in-app alert (and push) for every credit
- [ ] **DISP-02**: Customer can dispute a credit; staff can uphold or reject it
- [ ] **DISP-03**: Upheld disputes and fraud findings reverse the points; a reversed receipt stays used
- [ ] **DISP-04**: Reversal after spending produces a negative balance that blocks redemption

### Fraud Controls

- [ ] **FRD-01**: Per-customer, per-shopper and per-company daily caps and velocity limits
- [ ] **FRD-02**: A shopper cannot credit an account linked to their own identity
- [ ] **FRD-03**: Shopper-customer pair concentration and repeated-pattern signals are flagged with explanations
- [ ] **FRD-04**: New rules can run in shadow mode before they block anything
- [ ] **FRD-05**: Company and admin each have a review queue for flagged activity, with audited decisions

### Portals

- [ ] **PORT-01**: Company manages its percentage and shoppers, and sees issued/redeemed analytics with CSV export
- [ ] **PORT-02**: Admin manages users and companies and reviews flagged activity system-wide

### Redemption

- [ ] **RDM-01**: Customer can redeem available points at the pilot company (value model defined when this phase starts)

### Privacy & Audit

- [ ] **PRIV-01**: Customer can export and delete their data (anonymised; ledger kept)
- [ ] **PRIV-02**: Every reward, reversal and fraud decision has an audit record

### Foundations

- [x] **FND-01**: One OpenAPI contract generates web and mobile clients, and CI builds all of them (iOS on macOS CI)

## v2 Requirements

Deferred to future release.

### Verification & Settlement

- **VER-01**: Authority online receipt verification adapter
- **SETL-01**: Settlement payouts and invoicing between companies
- **SETL-02**: Per-company statements with versioned point value

### Rewards

- **RWD-01**: Multi-category bonuses
- **RWD-02**: Points expiry
- **RWD-03**: Campaign boosts

### Platform

- **PLAT-01**: Self-service company onboarding
- **PLAT-02**: Offline scanning
- **PLAT-03**: Device-bound customer QR
- **PLAT-04**: Facebook login
- **PLAT-05**: Other entities and countries

## Out of Scope

| Feature | Reason |
|---------|--------|
| Manual amount entry, photo/OCR receipts | Defeats the core value |
| Static customer QR | Screenshot reuse enables collusion |
| Cash-out of points | Regulatory risk |
| ML fraud scoring | Rule-based is enough for the pilot |
| Brcko District parser | Only a draft law exists |

## Traceability

Which phases cover which requirements. Updated during roadmap creation.

| Requirement | Phase | Status |
|-------------|-------|--------|
| FND-01 | Phase 1 | Complete |
| AUTH-01 | Phase 1 | Gaps Found |
| RCPT-08 | Phase 1 | Pending |
| AUTH-02 | Phase 2 | Pending |
| AUTH-03 | Phase 2 | Pending |
| AUTH-04 | Phase 2 | Pending |
| LEDG-01 | Phase 2 | Pending |
| PORT-02 | Phase 2 | Pending |
| QR-01 | Phase 3 | Pending |
| QR-02 | Phase 3 | Pending |
| RCPT-01 | Phase 3 | Pending |
| RCPT-02 | Phase 3 | Pending |
| RCPT-03 | Phase 3 | Pending |
| RCPT-04 | Phase 3 | Pending |
| RCPT-06 | Phase 3 | Pending |
| RCPT-07 | Phase 3 | Pending |
| LEDG-03 | Phase 3 | Pending |
| LEDG-04 | Phase 3 | Pending |
| LEDG-05 | Phase 3 | Pending |
| RCPT-05 | Phase 4 | Pending |
| FRD-01 | Phase 4 | Pending |
| FRD-02 | Phase 4 | Pending |
| FRD-03 | Phase 4 | Pending |
| FRD-04 | Phase 4 | Pending |
| FRD-05 | Phase 4 | Pending |
| DISP-01 | Phase 5 | Pending |
| DISP-02 | Phase 5 | Pending |
| DISP-03 | Phase 5 | Pending |
| LEDG-02 | Phase 5 | Pending |
| PRIV-02 | Phase 5 | Pending |
| RDM-01 | Phase 6 | Pending |
| DISP-04 | Phase 6 | Pending |
| PORT-01 | Phase 6 | Pending |
| PRIV-01 | Phase 6 | Pending |

**Coverage:**
- v1 requirements: 34 total
- Mapped to phases: 34
- Unmapped: 0

**Mapping notes:**
- RCPT-08: samples are collected and the format decided in Phase 1; the parser built from them is checked in Phase 3 (RCPT-02, parser passes against the Phase 1 fixtures).
- PORT-02: admin user and company management in Phase 2; its system-wide flagged-activity review clause is delivered by FRD-05 in Phase 4.
- PORT-01: percentage and shopper management land in Phase 2 (LEDG-01, AUTH-04); issued/redeemed analytics and CSV export complete it in Phase 6.
- LEDG-02 and LEDG-04: credits appear as pending from Phase 3; vesting to available (LEDG-02) arrives in Phase 5.
- DISP-04: needs spending to exist, so it is verified with redemption in Phase 6.

---
*Requirements defined: 2026-12-08*
*Last updated: 2026-12-08 after roadmap creation (traceability filled)*
