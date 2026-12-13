# Roadmap: My Award

## Overview

My Award goes from an empty template to a pilot-ready, receipt-bound rewards flow in six vertical slices. Phase 1 proves sign-in on web and mobile through one generated OpenAPI contract and, alongside it, collects real receipts from the pilot company in the Federation of B&H, whose receipt QR format is unpublished; that receipt corpus and its go/no-go decision gate the receipt parser. Phase 2 sets up the pilot company, its reward rate, its shoppers and server-enforced tenancy. Phase 3 delivers the core value: a shopper scans a customer QR and a fiscal receipt, and points are credited exactly once, from the parsed amount, into an append-only integer ledger. Phase 4 adds the fraud guardrails and review queues that are the main defence against shopper-customer collusion. Phase 5 adds alerts, disputes, reversal and vesting, so points are trustworthy before they can be spent. Phase 6 opens redemption, company analytics and customer data rights, so the pilot can run end to end.

Each phase is a vertical slice across stacks. Inside a phase, plans follow CLAUDE.md: backend first, then contract regeneration, then the web and mobile clients, each verified before the next. No task edits two stacks except the one that regenerates a client from the contract.

**Gating items:**
- Receipt corpus and pilot go/no-go (Phase 1) gate Phase 3. Collecting receipts is offline work: start on day one. If it lags, the rest of Phase 1 can be verified and Phase 2 started (Phase 2 uses no receipts), but Phase 3 must not be planned until the corpus and the go/no-go decision exist.
- Fraud review (Phase 4) comes before disputes (Phase 5) so that vesting and reversal can act on both open disputes and fraud flags, and both come before redemption (Phase 6).
- The redemption value model is a product decision taken when Phase 6 starts.
- iOS builds and tests run only on macOS CI. Checks that need a physical iPhone (scanner, push) are reported as not run until they are done.

## Phases

**Phase Numbering:**
- Integer phases (1, 2, 3): Planned milestone work
- Decimal phases (2.1, 2.2): Urgent insertions (marked with INSERTED)

Decimal phases appear between their surrounding integers in numeric order.

- [ ] **Phase 1: Foundations, Sign-in and Receipt Discovery** - All four roles sign in through generated clients built in CI; real pilot receipts are collected and the receipt format is decided
- [ ] **Phase 2: Company Onboarding and Tenancy** - Admin sets up the pilot company; the company sets its reward rate and manages its shoppers in isolation
- [ ] **Phase 3: Earn Points from a Real Receipt** - Shopper scans customer QR and receipt QR; points are credited once from the parsed amount into the ledger
- [ ] **Phase 4: Fraud Guardrails and Review Queues** - Stale, foreign, over-limit and self-credit earns are blocked; suspicious patterns are flagged and reviewed
- [ ] **Phase 5: Alerts, Disputes and Vesting** - Customers are alerted and can dispute; reversals and vesting make points trustworthy; every decision is audited
- [ ] **Phase 6: Redemption, Analytics and Privacy** - Customers redeem points, the company sees issued/redeemed analytics, customers export or delete their data

## Phase Details

### Phase 1: Foundations, Sign-in and Receipt Discovery
**Goal**: Every role can sign in on the surface it will use, through web and mobile clients generated from one OpenAPI contract and built in CI, and the pilot company's real receipt format is known before any parser is designed.
**Mode:** mvp
**Depends on**: Nothing (first phase)
**Requirements**: FND-01, AUTH-01, RCPT-08
**Success Criteria** (what must be TRUE):
  1. Admin and Company users sign in to the web app, and Shopper and Customer users sign in on the mobile sign-in screen, with email/password or Google; each sees their own name and role, and a user calling an endpoint meant for another role is refused.
  2. `contract/openapi.json` is hand-written (spec-first), the backend generates its Spring interfaces and DTOs from it, the web and Kotlin clients are generated from it, and CI builds and tests the backend, web, Android and shared code and runs the iOS build on a macOS runner; a contract change that breaks a client fails CI. All configuration comes from environment variables and no secret is committed.
  3. 30 to 50 real receipts from the pilot company are collected with their decoded QR payloads and fiscal device vendor and committed as parser test fixtures, and the mobile scanner reads them from paper on a physical Android device.
  4. The pilot receipt format is documented from the samples and a go/no-go decision is recorded: if the Federation receipts carry no parseable QR, the pilot location or company changes (for example to Republika Srpska) before Phase 3 is planned.
**Plans**: 16/16 plans executed

Plans:
**Wave 1**
- [x] 01-01-PLAN.md — Backend core: hand-written contract/openapi.json to generated MeApi to GET /api/me to PostgreSQL, role matrix, Modulith spike, 80% gate (wave 1)
- [x] 01-02-PLAN.md — Project coordinates, Keycloak realm and local Compose identity stack, realm validation, repo hygiene (wave 1)
- [x] 01-03-PLAN.md — Receipt discovery kit and the human prerequisites (pilot receipts, Google OAuth client) (wave 1)
- [x] 01-04-PLAN.md — Web dependency set, lockfile and the blocking human dependency review (wave 1)

**Wave 2** *(blocked on Wave 1 completion)*
- [x] 01-05-PLAN.md — IdentityAdmin port, Keycloak admin client, role-agnostic bootstrap, real-Keycloak token tests (wave 2)
- [x] 01-07-PLAN.md — Web app: generated client, OIDC sign-in, profile, role guard, i18n, 70% gate, Playwright (wave 2)
- [x] 01-08-PLAN.md — Receipt fixture validator, corpus statistics and the opt-in go/no-go gate (wave 2)

**Wave 3** *(blocked on Wave 2 completion)*
- [x] 01-06-PLAN.md — Mobile shared core: Gradle build, generated Kotlin client, role gate, interfaces, 70% gate (wave 3)
- [x] 01-13-PLAN.md — Backend and web container images, Compose app profile, secret scan, local-run docs (wave 3)

**Wave 4** *(blocked on Wave 3 completion)*
- [x] 01-09-PLAN.md — Mobile auth session: kmp-oidc spike, session view model, secure token stores (wave 4)

**Wave 5** *(blocked on Wave 4 completion)*
- [x] 01-15-PLAN.md — Mobile shared UI: app identities, theme, sign-in, profile and refusal screens, Bosnian strings (wave 5)

**Wave 6** *(blocked on Wave 5 completion)*
- [x] 01-10-PLAN.md — Shopper app and the KScan scanner spike with a throwaway scanner test screen (wave 6)

**Wave 7** *(blocked on Wave 6 completion)*
- [x] 01-11-PLAN.md — Customer app on the shared module (wave 7)
- [x] 01-14-PLAN.md — Receipt intake tooling and the human collection of 30 to 50 receipts (wave 7)

**Wave 8** *(blocked on Wave 7 completion)*
- [x] 01-12-PLAN.md — GitHub Actions workflows, contract-drift gate with drill, iOS Gradle job on macOS (wave 8)
- [x] 01-16-PLAN.md — Receipt corpus, format description, go/no-go computation and the recorded decision (wave 8)

**UI hint**: yes
**Notes**: Fill in the CLAUDE.md project coordinates (product name, realm, CI system, deployment targets) during this phase. Verify early that Spring Modulith works on Spring Boot 4.2 and that the Kotlin generator accepts the OpenAPI 3.1 contract. Decide one role-gated mobile app versus two.

### Phase 2: Company Onboarding and Tenancy
**Goal**: An admin sets up the pilot company, which then sets its reward rate and manages its own shoppers, with every company's data isolated by the server.
**Mode:** mvp
**Depends on**: Phase 1
**Requirements**: AUTH-02, AUTH-03, AUTH-04, LEDG-01, PORT-02
**Success Criteria** (what must be TRUE):
  1. Admin can create a company and its company user, and can list, view and deactivate users and companies in the admin web console.
  2. Company user can invite a shopper from the company portal; the invited shopper signs in on mobile as a shopper of exactly that company, and adding the same shopper to a second company is refused.
  3. When the company deactivates a shopper, that shopper's next request is refused at once, without waiting for a token to expire.
  4. Company user sets one flat reward percentage; every change creates a new version stored in basis points with an effective time, and earlier versions stay visible.
  5. A company user who requests another company's shoppers, rates or other data by ID is refused, on every company-scoped endpoint (negative tests).
**Plans**: TBD
**UI hint**: yes
**Notes**: PORT-02's "reviews flagged activity system-wide" clause is delivered by FRD-05 in Phase 4; this phase delivers admin user and company management.

### Phase 3: Earn Points from a Real Receipt
**Goal**: A shopper turns a present customer and a real fiscal receipt into points that are credited exactly once, with the amount read only from the receipt.
**Mode:** mvp
**Depends on**: Phase 1, Phase 2
**Requirements**: QR-01, QR-02, RCPT-01, RCPT-02, RCPT-03, RCPT-04, RCPT-06, RCPT-07, LEDG-03, LEDG-04, LEDG-05
**Success Criteria** (what must be TRUE):
  1. The customer's app screen shows a personal QR that changes about every 60 seconds and holds no personal data; a used or expired QR is rejected when the shopper scans it.
  2. Shopper scans the customer QR and then the receipt QR, never sees an editable amount, and the customer is credited points computed on the server from the receipt total and the company's current rate, in integers with one rounding rule; the earn request carries no amount, percentage or customer id (contract test).
  3. The same receipt submitted again, or from two devices at the same moment, credits at most once; copies, proformas, training and refund receipts earn nothing; unparseable or inconsistent receipts are rejected with a clear reason code, and every rejected attempt is logged.
  4. Customer sees the credit at once in their pending balance and history, marked "parsed, unverified", and a verifier plug-in point exists for a later authority check.
  5. Ledger entries cannot be updated or deleted, each entry records the rate and company used, and the receipt parser passes against the Phase 1 receipt fixtures.
**Plans**: TBD
**UI hint**: yes
**Notes**: Research flag: scanner performance on real thermal receipts on physical devices; iOS parts reported as not run until macOS CI and a physical iPhone. Credits stay pending in this phase; vesting to available arrives in Phase 5.

### Phase 4: Fraud Guardrails and Review Queues
**Goal**: Out-of-policy and suspicious earns are rejected, capped or flagged with an explanation, and company and admin reviewers resolve flags through audited decisions, as the primary control against shopper-customer collusion.
**Mode:** mvp
**Depends on**: Phase 3
**Requirements**: RCPT-05, FRD-01, FRD-02, FRD-03, FRD-04, FRD-05
**Success Criteria** (what must be TRUE):
  1. A receipt older than the configured window, or issued by a fiscal identity not registered to the shopper's company, is rejected or sent to review with a reason code, while a fresh receipt from the shopper's own company still earns.
  2. Earns beyond the per-customer, per-shopper or per-company daily caps or velocity limits are blocked with a reason code, and a shopper scanning an account linked to their own identity is refused.
  3. Repeated shopper-customer pairs and other repeated patterns appear as flags with a plain-language explanation, without blocking the earn.
  4. A rule set to shadow mode records what it would have blocked while the earn still succeeds; switching it to enforce makes it block.
  5. Company user reviews and decides flags for its own company only, admin reviews and decides flags across all companies in the admin dashboard, and every decision records who decided, when and why.
**Plans**: TBD
**UI hint**: yes

### Phase 5: Alerts, Disputes and Vesting
**Goal**: Customers learn about every credit and can dispute it, points become spendable only after a hold with nothing open on them, and upheld disputes or confirmed fraud reverse the points, all with an audit trail.
**Mode:** mvp
**Depends on**: Phase 4
**Requirements**: DISP-01, DISP-02, DISP-03, LEDG-02, PRIV-02
**Success Criteria** (what must be TRUE):
  1. Customer gets an in-app alert for every credit and a push notification on Android; iOS push is reported as not run until it is checked on macOS CI and a physical iPhone.
  2. Customer can dispute a credit from their history; company or admin staff uphold or reject the dispute, and the customer sees the outcome.
  3. An upheld dispute or a confirmed fraud finding reverses the points with a compensating ledger entry, and the reversed receipt still cannot earn again.
  4. Pending points become available only after the configurable hold passes with no open dispute or flag on them; an open dispute or flag keeps them pending.
  5. Every reward, reversal and fraud or dispute decision has an audit record that an admin can look up.
**Plans**: TBD
**UI hint**: yes
**Notes**: Research flag: push infrastructure (FCM project, Apple Developer account, APNs key, physical iPhone) and the outbox/event registry on Spring Boot 4.2.

### Phase 6: Redemption, Analytics and Privacy
**Goal**: Customers spend available points at the pilot company, the company sees what it issued and what was redeemed, and customers control their own data, so the pilot can run end to end.
**Mode:** mvp
**Depends on**: Phase 5
**Requirements**: RDM-01, DISP-04, PORT-01, PRIV-01
**Success Criteria** (what must be TRUE):
  1. Customer redeems available points at the pilot company under the value model agreed when this phase starts; pending points cannot be spent, and a redemption submitted twice deducts once.
  2. A reversal after the points were spent leaves a negative balance that the customer can see, and redemption stays blocked until the balance is positive again.
  3. Company user sees issued and redeemed points for its own company on the portal dashboard and exports them as CSV.
  4. Customer can export their data and delete their account; personal data is anonymised while ledger entries and company totals stay intact.
**Plans**: TBD
**UI hint**: yes
**Notes**: Blocked on the redemption product definition (value model). B&H data protection specifics and the tax treatment of points need local counsel before the pilot.

## Progress

**Execution Order:**
Phases execute in numeric order: 1 → 2 → 3 → 4 → 5 → 6

| Phase | Plans Complete | Status | Completed |
|-------|----------------|--------|-----------|
| 1. Foundations, Sign-in and Receipt Discovery | 16/16 | In Progress | - |
| 2. Company Onboarding and Tenancy | 0/TBD | Not started | - |
| 3. Earn Points from a Real Receipt | 0/TBD | Not started | - |
| 4. Fraud Guardrails and Review Queues | 0/TBD | Not started | - |
| 5. Alerts, Disputes and Vesting | 0/TBD | Not started | - |
| 6. Redemption, Analytics and Privacy | 0/TBD | Not started | - |
