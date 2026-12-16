# My Award

## What This Is

A rewards platform connecting companies, shoppers (company staff, e.g. cashiers) and customers. Companies offer percentage-based rewards per bonus category. A shopper records a purchase by scanning the customer's QR identity and the purchase's fiscal receipt QR. The customer earns platform-wide points tied to that specific, verified receipt, and redeems them later. The central design goal is to make point fraud (fake purchases, reused receipts, inflated amounts, shopper-customer collusion) hard and visible.

## Core Value

Every point awarded is tied to one real, unique fiscal receipt whose amount cannot be edited by the shopper. If everything else fails, this anti-fraud binding must hold.

## Business Context

- **Customer**: Companies (issue rewards, pay the platform) and their end customers (collect and redeem points)
- **Revenue model**: Not yet defined. Companies pay the platform for points they issue (settlement model); pricing to be decided
- **Success metric**: Pilot completes end-to-end flow with real customers and fraud rules visibly blocking duplicate and altered receipts
- **Strategy notes**: Original product description in `PRODUCT.PRD` (tech sections intentionally ignored)

## Requirements

### Validated

(None yet — ship to validate)

### Active

- [ ] Four roles: Admin, Company, Shopper (staff of exactly one company), Customer
- [ ] Customer mobile app: personal QR identity, platform-wide points balance, history, alerts, disputes
- [ ] Shopper scanner: scans customer QR + fiscal receipt QR; reward amount is read from the receipt QR and cannot be edited by the shopper
- [ ] Reward calculation from company-defined percentage per bonus category
- [ ] Fraud controls: receipt uniqueness (one receipt can reward only once), receipt parsing/validation, receipt age window, velocity and per-customer caps, shopper-customer pair anomaly flags
- [ ] Points credited immediately; customer receives an alert and can dispute afterwards; disputed or flagged rewards can be reversed
- [ ] Pluggable receipt verifier: v1 parses and dedupes; per-country authority verification can be plugged in later
- [ ] Company web portal: bonus categories and percentages, manage shoppers, analytics, review flagged activity
- [ ] Admin web console: user management, system-wide fraud review
- [ ] Ledger of points issued and redeemed per company, so platform settlement can be added
- [ ] Redemption of platform-wide points
- [ ] Authentication with role-based access control; social login (Google, Facebook) as in the original PRD
- [ ] Audit trail on rewards and fraud decisions

### Out of Scope

- Authority-side receipt verification in v1 — pluggable interface only; depends on country APIs, to be researched
- Full settlement/payout between companies in v1 — ledger records data, payout rules come later
- Multi-country support in v1 — pilot is Bosnia & Herzegovina only
- Self-service onboarding of many companies — pilot is one company plus a few shoppers

## Context

- Greenfield product started from a template repo (monorepo: backend, web SPA, Kotlin Multiplatform mobile, OpenAPI contract). See CLAUDE.md for layout and rules.
- Launch market: Bosnia & Herzegovina. Fiscal receipt QR format and verification options differ by entity and need research before the receipt-parsing design is fixed.
- Fraud threats that matter most: fake purchases, reused invoices, inflated amounts, collusion.
- Auto-credit without customer pre-approval was chosen, so collusion defence relies on detection signals and after-the-fact dispute and reversal, not prevention.
- `PRODUCT.PRD` contains stack choices (Java 24, Angular 19, H2, etc.). These were set aside; the stack is decided in this project's early phases.

## Constraints

- **Tech stack**: To be decided with the user, within the template's Spring Boot, React/TypeScript and KMP layout (see CLAUDE.md). PRD tech choices not binding
- **Contract**: OpenAPI contract is spec-first: hand-written `contract/openapi.json` is the source of truth; the backend generates Spring interfaces and DTOs from it and all clients generate from it
- **Platform**: Windows dev machine; iOS builds only in CI on macOS
- **Hosting**: Platform-neutral; configuration through environment variables only
- **Security**: No secrets in the repo; the shopper must never be able to set or edit the reward amount

## Key Decisions

| Decision | Rationale | Outcome |
|----------|-----------|---------|
| Shopper scans fiscal receipt QR; customer shows QR identity in the app | Ties each reward to a real receipt and a present customer | — Pending |
| Amount is read from the receipt QR, shopper cannot edit | Blocks inflated-amount fraud | — Pending |
| Verification: parse + dedupe in v1, pluggable verifier later | Authority APIs vary by country; keeps v1 shippable | — Pending |
| Auto-credit points + customer alert + dispute | Smooth checkout; detection over prevention | ⚠️ Revisit (collusion exposure) |
| Platform-wide points; platform settles with companies | One balance for customers; needs ledger | — Pending |
| Shopper belongs to exactly one company | Simple permission model | — Pending |
| Surfaces: customer mobile, shopper scanner, company web, admin web | Matches the four roles | — Pending |
| Pilot-first v1 (one company, B&H) | Validate the fraud-resistant flow before scaling | — Pending |
| Ignore PRD tech choices; choose stack in project | User request | — Pending |

## Evolution

This document evolves at phase transitions and milestone boundaries.

**After each phase transition** (via `/gsd-transition`):
1. Requirements invalidated? → Move to Out of Scope with reason
2. Requirements validated? → Move to Validated with phase reference
3. New requirements emerged? → Add to Active
4. Decisions to log? → Add to Key Decisions
5. "What This Is" still accurate? → Update if drifted

**After each milestone** (via `/gsd-complete-milestone`):
1. Full review of all sections
2. Core Value check — still the right priority?
3. Audit Out of Scope — reasons still valid?
4. Update Context with current state

---
*Last updated: 2026-12-08 after initialization*
