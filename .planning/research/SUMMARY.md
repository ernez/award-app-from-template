# Project Research Summary

**Project:** My Award (receipt-bound, multi-company rewards platform; shopper scans customer QR identity plus fiscal receipt QR; platform-wide points ledger; fraud controls)
**Domain:** Receipt-bound loyalty/rewards platform, launch market Bosnia and Herzegovina (B&H), pilot with one company
**Researched:** 2026-12-08
**Confidence:** MEDIUM overall. Stack and ledger/idempotency patterns are HIGH. The B&H receipt QR format and its verifiability are LOW and gate the receipt module.

## Executive Summary

My Award is a modular-monolith loyalty platform. A shopper's app scans the customer's rotating QR identity and then the fiscal receipt QR; the server parses the receipt, credits points from the receipt total at the company's bonus rate, and records everything in an append-only, double-entry points ledger. Clients (web SPA, Kotlin Multiplatform mobile) are generated from one OpenAPI contract, and identity runs through Keycloak. Experts build this shape with a single Spring Boot deployable, one PostgreSQL database, strict module boundaries, a transactional outbox for async work, and database-enforced uniqueness rather than check-then-insert logic. Distributed services and a message broker are not justified for a pilot.

The recommended stack is Spring Boot 4.2.0 on Java 21+ (25 LTS preferred), PostgreSQL 18 with Flyway, Keycloak 26.8.x, React 19 with Vite 8 and TypeScript 6 (not 7, because of the typescript-eslint peer range), and Kotlin 2.4.21 with Compose Multiplatform 1.13 for mobile. The mobile stack needs three pre-1.0 libraries (KScan for QR scanning, kmp-oidc for PKCE, KMPNotifier for push), each hidden behind an interface so it can be swapped. Core security rules: the shopper request carries only the raw receipt payload, the customer token and an idempotency key (never an amount, percentage or company id); the server derives everything else; points are integer minor units and basis points; the ledger is never updated or deleted.

The dominant risk is that **the B&H receipt format is unverified**. Republika Srpska (RS) receipts carry a mandatory QR, probably in a TaxCore/SUF layout modelled on the Serbian system. The Federation (FBiH) new fiscalization law is in force but not yet applied, and its QR content is delegated to a bylaw that was not found. Offline parsing and deduplication prove a receipt is unique and well-formed, not that it is genuine. A forged but internally consistent QR passes. The v1 product must therefore say "parsed and unique", not "verified", and treat fraud controls (issuer binding, a tight freshness window, caps, a redemption hold, flag-based review) as risk reduction. The second major risk is shopper-customer collusion, which the customer dispute cannot stop; the company review queue and pair analytics are the primary control. Phase 0 must collect 30 to 50 real receipts from the pilot company before the receipt parser is designed. The pilot should be RS-based unless the pilot company's receipts are confirmed to carry a parseable QR.

## Key Findings

### Recommended Stack

Backend: Spring Boot 4.2.0 (fallback 4.1.3), Spring Security 7 resource server with JWT, Hibernate 7.4, Jackson 3, Flyway 12 (with `flyway-database-postgresql`), PostgreSQL 18 (`uuidv7()` for IDs), a hand-written, spec-first `contract/openapi.json` from which the OpenAPI Generator Maven plugin 7.28.0 (generator `spring`, `interfaceOnly`) generates the Spring `XxxApi` interfaces and DTOs (springdoc 3.2.1 optional: drift check and Swagger UI only), Spring Modulith 2.2.0 for module boundaries and the event publication registry (verify Boot 4.2 compatibility early; fallback is a hand-rolled outbox plus ShedLock, or ArchUnit). Tests use real PostgreSQL via Testcontainers, never H2.

Web: React 19.3, Vite 8.4 with `@vitejs/plugin-react` 6, TypeScript 6.0.3, TanStack Query 5, `@hey-api/openapi-ts` 0.99.0 (pinned, pre-1.0), `oidc-client-ts` with `react-oidc-context` (Authorization Code with PKCE, in-memory token store), react-hook-form, i18next (add `bs`), Vitest and Playwright.

Mobile: Kotlin 2.4.21, Compose Multiplatform 1.13.0, AGP 9.5.3 and Gradle 9.9.3, Ktor 3.6.2, kotlinx.serialization and coroutines 1.11.0, Koin 4.2.2, Kermit. Domain-specific: KScan 0.10.0 behind a `QrScanner` interface, qrose 1.3.1 to render the customer QR, kmp-oidc 0.18.4 behind `AuthClient`/`TokenStore` (fallback AppAuth), KMPNotifier 2.0.0 behind `PushRegistrar`.

Infrastructure: Keycloak 26.8.2 (pinned tag) with social brokering (Google, Apple, optionally Facebook); `keycloak-admin-client` wrapped behind an `IdentityAdmin` port; Firebase Admin SDK 9.12.0 behind a `PushSender` port; Bucket4j only for login and token endpoint throttling.

Do not use: Hibernate 8 candidate, TypeScript 7, Kotlin 2.5.0 (too new), PostgreSQL 19 (too new for managed hosts), `html5-qrcode`, `qr-scanner`, Drools/Easy Rules, `keycloak-js`.

Realm roles: replace the template's `<realm>-viewer`/`-editor` with four roles: `admin`, `company`, `shopper`, `customer`. Company scope comes from the database (shopper membership), not from token claims.

### Expected Features

**Must have (pilot):**
- Four roles with server-side tenant scoping; shopper bound to exactly one company; deactivation effective immediately.
- Rotating customer QR (short TTL, single use, no PII inside); shopper scan flow, amount read-only.
- Server-side receipt parsing; uniqueness via a unique constraint on a canonical identity; document-type rejection (copy, proforma, refund, training); age window; issuer-to-company binding.
- Bonus category and percentage per company with effective dates; rate snapshotted on each reward.
- Append-only integer-points ledger with reversal as compensating entry; available vs pending balance.
- Immediate credit with customer alert; customer dispute with states; reversal through one shared service.
- Fraud rules (velocity, per-customer caps, pair anomaly) with explanations, shadow/flag mode; company and admin review queues; decision audit trail.
- Redemption at the company with a defined value rule (product decision open).
- Company analytics baseline with CSV export; per-company ledger totals and statement data.
- Privacy baseline: consent/notice, data export, deletion by anonymisation (ledger kept), role-scoped PII, access logging.

**Should have (after validation):** online authority verification adapter for RS; shadow-mode rules and risk scores; campaign boosts; step-up auth; localisation (bs, sr, hr, en); privacy dashboard; device attestation.

**Defer (v2+):** settlement payouts and invoicing; points expiry; item-level rewards and customer self-scan; cash-out (do not build; regulatory risk); ML fraud scoring; case management; self-service company onboarding; multi-country; FBiH and Brcko parsers until bylaws are published.

**Anti-features:** manual receipt/amount entry by shopper; photo/OCR upload; static customer QR; shopper leaderboards tied to points; company access to full customer lists; point transfers between customers; company-defined point value; hard-deleting ledger rows; auto-ban on first flag.

### Architecture Approach

Modular monolith: packages `identity`, `tenancy`, `catalog`, `qrtoken`, `receipt` (SPI + per-jurisdiction parsers, unique dedupe), `earning` (only creator of earn events), `fraud` (sync rules in the earn transaction; async scorers via outbox), `ledger` (dependency-free; only writer of ledger tables), `dispute`, `redemption`, `settlement` (read-only views), `notification` (in-app inbox as source of truth; push best effort), `audit`, `shared`. Clients talk only through the OpenAPI contract. Enforce module rules with Modulith `verify()` or ArchUnit.

Components:
1. **earning**: single atomic earn transaction: lock wallet row, insert receipt (UNIQUE), consume token `jti` (UNIQUE), run count-based sync rules, compute reward, write earn event, ledger entries, outbox rows and audit. Rejections go to an attempt log in a separate transaction.
2. **ledger**: double-entry, zero-sum per transaction, append-only (triggers + grants), one reversal per original (partial unique index), balance as locked projection reconciled nightly, company-attributed entries.
3. **receipt**: `ReceiptParser`/`ReceiptVerifier` SPIs by jurisdiction; v1 verifier structural only (unverified); raw payload always stored.
4. **qrtoken**: short-lived single-use customer token (TTL ~60 s, server clock).
5. **fraud**: `FraudRule` beans, phase SYNC or ASYNC; every evaluation persisted; thresholds in versioned config with company overrides.
6. **dispute/reversal**: dispute opens review item; decision audited; reversal via `ledger.reverse`; receipt stays consumed.
7. **identity/tenancy**: Keycloak `sub` mapped to `app_user`; `shopper_membership(user_id unique, company_id)` supplies tenant context per request.

Earn flow: `POST /earn {token, receiptQr, categoryId?, Idempotency-Key}` -> authenticate shopper, company from membership, verify token, parse/verify receipt, cheap pre-checks, earn transaction, 201 or Problem Details with a stable reject code. Notifications and async scoring run from the outbox after commit.

### Critical Pitfalls

1. **Forged or unverifiable receipts pass parse-and-dedupe.** Call v1 status `PARSED_UNVERIFIED`; bind receipt issuer to the company's registered tax/device IDs; tight freshness window at scan time (15-60 min default; older goes to review); reject non-sale types; caps per receipt/customer/shopper/company; shadow period on hard rules; authority adapter planned later, no portal scraping in v1.
2. **Dedupe on the wrong key or check-then-insert.** Canonical identity (issuer tax ID, device ID, receipt number, UTC time, total in minor units) with UNIQUE in the same transaction as the ledger write; parallel-submission tests on real PostgreSQL.
3. **Collusion is not stopped by the customer alert.** Company flag queue and pair/shopper analytics are the primary control from day one; block a shopper crediting an account linked to their own identity; shadow-mode new rules; document that disputes protect against misattribution, not collusion.
4. **Points spendable immediately; reversal can corrupt the ledger.** Credit visible at once but pending (not redeemable) for a vesting window (24-72 h) with no open dispute/flag; never clamp reversals (negative balance blocks redemption); fraud-reversed receipts stay burned; serialise reversal and redemption per wallet.
5. **Customer QR is a reusable screenshot; money/scope fields leak into the client.** Opaque single-use token (<=60 s, 128-bit random, hashed or consumed `jti`); FLAG_SECURE on Android; never log the token; contract tests that the shopper request has no `amount`, `percentage`, `points`, `companyId` or `customerId`.

Also: integer minor units and basis points with one named rounding mode (round down, backend only); Europe/Sarajevo time parsed and stored as UTC; thresholds tuned from pilot data; privacy (B&H Law on Personal Data Protection, GDPR-aligned) reviewed by local counsel; tax treatment of points confirmed before settlement model is fixed.

## Implications for Roadmap

Dependencies drive order. Within each phase: contract spec first, then the backend regenerated from it, then the web and mobile clients, each verified before the next (CLAUDE.md).

### Phase 0: Foundations, discovery and spikes
**Delivers:** backend skeleton; Keycloak realm (four roles, `<realm>-ui` and `<realm>-mobile` public PKCE clients) and local Compose stack; `/whoami` consumed by web and mobile; generated web and Kotlin clients; CI including macOS iOS job; Kotlin generator spike against the hand-written spec (OpenAPI 3.1, fallback 3.0.3); KScan spike on physical devices with real thermal receipts; collection of 30-50 real pilot receipts with decoded QR strings and fiscal device vendor; legal/data-inventory kickoff; explicit pilot-jurisdiction decision.

### Phase 1: Identity, tenancy and catalog
**Delivers:** `app_user` from Keycloak `sub`; `shopper_membership`; `company_fiscal_identity`; bonus categories and versioned rates (basis points); `TenantContext`; cross-tenant negative tests; invitations; minimal company portal.

### Phase 2: Points ledger core (parallel with Phase 1)
**Delivers:** accounts/transactions/entries with company attribution; zero-sum trigger; append-only enforcement; wallet projection under row lock; reversal with one-per-original index; reconciliation; money types; property-based tests; pending/vested states; rate/category/rounding snapshot per entry.

### Phase 3: Receipt module and QR token service
**Delivers:** parser/verifier SPIs; parser per confirmed format built from real fixtures; canonical identity and registry with UNIQUE; issuer binding, document-type and freshness checks; `PARSED_UNVERIFIED`; token issuer/verifier; raw payload stored; allow-listed host if any URL fetched (SSRF).

### Phase 4: Earn vertical slice
**Delivers:** earning orchestration and single transaction; sync fraud rules; `earn_attempt` log; idempotency store; reward calculation; shopper scan flow; customer QR screen; balance and history; online-only crediting.
**Research flag:** real-device scanner test; iOS parts reported not run until macOS/physical iPhone.

### Phase 5: Alerts, disputes, reversals and audit
**Delivers:** outbox dispatcher; in-app inbox; push via FCM/APNs; dispute flow (30+ day window) and states; reversal service; vesting/release rules; decision audit; Problem Details on all error paths.
**Research flag:** Apple Developer account, APNs key, physical iPhone.

### Phase 6: Async fraud, review queues, company and admin UIs
**Delivers:** async scorers; `fraud_signal`/`fraud_case`; shadow mode; `fraud_rule_config` UI; company and admin queues; pair/shopper analytics; admin user/company management.

### Phase 7: Redemption
**Delivers:** redemption request with one-time code, shopper confirmation, idempotent REDEEM under wallet lock; balance/vesting/open-case checks; per-company redemption accounts.
**Blocked on:** redemption product definition.

### Phase 8: Analytics, settlement read model and pilot hardening
**Delivers:** analytics and CSV export; statement views; point valuation table; reconciliation alerts; retention/erasure jobs; data-processing roles; customer terms; threshold tuning.

**Critical path:** Phase 0 -> Phases 1, 2, 3 in parallel -> Phase 4 -> Phase 5. Phases 6-8 reorderable.

### Research Flags
- Phase 0 (blocking): receipt QR content per device, FBiH bylaw status, RS verification terms, counsel on privacy and points tax.
- Phase 3: parser formats depend on Phase 0 samples; token design choice.
- Phase 4: scanner performance on real receipts.
- Phase 5: push infrastructure; Modulith event registry on Boot 4.2.
- Phase 7: redemption product model.
- Phase 8: B&H data protection specifics.
- Standard patterns: Phases 1, 2, 6.

## Resolved Conflicts Between Research Files

- **Pending vs cool-off:** one mechanism: credited and visible, not redeemable until a configurable vesting window passes with no open dispute/flag; negative balance only through reversal.
- **Receipt age window:** tighter configurable default (15-60 min); older goes to review.
- **Verification vocabulary:** `PARSED_UNVERIFIED` in v1; `VERIFIED` reserved for an authority adapter.
- **Customer QR format:** opaque single-use token first; revisit signing in Phase 3.
- **Bonus category source:** QR normally carries a total only; default one category per company; shopper choice only if company enables it, then logged, shown in alert and capped.
- **Pilot jurisdiction:** RS-based unless Phase 0 samples prove otherwise.

## Confidence Assessment

| Area | Confidence | Notes |
|------|------------|-------|
| Stack | MEDIUM-HIGH | Versions verified 2026-12-08; pre-1.0 libraries and very new releases carry risk |
| Features | MEDIUM | RS law HIGH, RS QR payload MEDIUM-LOW, FBiH bylaw unverified |
| Architecture | MEDIUM | HIGH for ledger/tenancy/idempotency; LOW for receipt verification |
| Pitfalls | MEDIUM | HIGH for mechanics; LOW-MEDIUM for B&H specifics |

**Overall confidence:** MEDIUM.

### Gaps to Address
- B&H receipt QR format and verifiability (blocking; Phase 0).
- RS authority verification terms for a private platform.
- FBiH law/bylaws and whether current receipts carry a QR.
- Brcko: draft law only; out of scope until enacted.
- Points tax treatment and consumer terms.
- B&H data protection specifics (local counsel).
- Redemption product definition.
- One KMP app vs two (recommend one, role-gated).
- Spring Modulith on Boot 4.2.0; Kotlin generator against the hand-written spec (OpenAPI 3.1, fallback 3.0.3).
- Staff must not earn on own purchases (compare `app_user.id`).
- EU hosting region.
- iOS verification on this Windows machine: report as not run until macOS CI and a physical iPhone.

## Sources

### Primary (HIGH)
- Spring Boot 4.2.0 BOM; Maven Central, npm, Google Maven; PostgreSQL versioning policy; Compose Multiplatform compatibility; AGP 9 guide; springdoc releases; FBiH Law on Fiscalization (Sl. novine 9/26); RS Law on Fiscalization (Sl. glasnik RS 15/2022); Keycloak 26.8 notes; project files.

### Secondary (MEDIUM)
- RS Tax Administration verification guide; fiscal-requirements.com; `api.ofs.ba` RS SUF sandbox docs; Lookuptax/Unija/Comarch summaries; paragraf.ba; B&H personal data law summaries; library READMEs; loyalty-fraud vendor material (patterns only).

### Tertiary (LOW)
- Serbian `vl` payload layout from a third-party parser (hypothesis for RS); established engineering practice to confirm during planning.

---
*Research completed: 2026-12-08*
*Ready for roadmap: yes, once Phase 0 gating items (receipt samples, pilot jurisdiction, counsel kickoff) are accepted as roadmap prerequisites.*
