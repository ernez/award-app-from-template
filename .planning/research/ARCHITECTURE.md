# Architecture Research

**Domain:** Receipt-bound, multi-company loyalty/rewards platform (fraud-resistant points ledger)
**Project:** My Award
**Researched:** 2026-12-08
**Confidence:** MEDIUM overall. HIGH on ledger, tenancy, idempotency, token and outbox patterns (well-established, domain-independent). MEDIUM on fraud-engine shape and offline handling (design judgment). LOW on Bosnia & Herzegovina fiscal-receipt QR format and verification (see "Receipt verification" and "Open decisions").

## Standard Architecture

Systems like this are not distributed microservices. At pilot scale (one company, a few shoppers) the proven shape is a **modular monolith**: one Spring Boot deployable, one PostgreSQL database, strict internal module boundaries, a **transactional outbox** for everything asynchronous (alerts, fraud scoring), and a **double-entry ledger** as the only place points live. Every client (web, KMP mobile) talks to the same OpenAPI contract. This matches the repo layout in CLAUDE.md and keeps hosting platform-neutral (one container plus Postgres plus Keycloak).

### System Overview

```
┌───────────────────────────────────────────────────────────────────────────┐
│                               CLIENTS (contract/openapi.json)             │
│  ┌───────────────────────────────┐        ┌────────────────────────────┐  │
│  │ KMP mobile app (one codebase) │        │ React web SPA              │  │
│  │  Customer: QR, balance,       │        │  Company portal: categories│  │
│  │   history, alerts, disputes   │        │   shoppers, flagged, stats │  │
│  │  Shopper: scan QR + receipt   │        │  Admin console: users,     │  │
│  │   (role-gated navigation)     │        │   system-wide fraud review │  │
│  └───────────────┬───────────────┘        └──────────────┬─────────────┘  │
└──────────────────┼───────────────────────────────────────┼────────────────┘
                   │ HTTPS + OIDC access token (Keycloak)  │
┌──────────────────┴───────────────────────────────────────┴────────────────┐
│                    SPRING BOOT MODULAR MONOLITH (backend/)                │
│                                                                           │
│  api (controllers, DTOs, Problem Details)  ── resolves TenantContext      │
│  ┌────────────┐ ┌────────────┐ ┌────────────┐ ┌────────────┐              │
│  │ identity   │ │ tenancy    │ │ catalog    │ │ qrtoken    │              │
│  │ users,roles│ │ company,   │ │ bonus      │ │ issue +    │              │
│  │ OIDC map   │ │ membership,│ │ categories │ │ verify +   │              │
│  │            │ │ fiscal ids │ │ rates      │ │ consume    │              │
│  └────────────┘ └────────────┘ └────────────┘ └────────────┘              │
│  ┌──────────────────────────────────────────────────────────┐             │
│  │ earning  (ORCHESTRATOR: the only writer of earn_event)    │             │
│  │  calls: qrtoken, receipt, catalog, fraud.sync, ledger     │             │
│  └──────────────────────────────────────────────────────────┘             │
│  ┌────────────┐ ┌────────────┐ ┌────────────┐ ┌────────────┐              │
│  │ receipt    │ │ fraud      │ │ ledger     │ │ dispute    │              │
│  │ parser SPI │ │ sync rules │ │ accounts,  │ │ + review   │              │
│  │ verifier   │ │ async score│ │ txns,      │ │ cases      │              │
│  │ SPI, dedupe│ │ cases      │ │ entries    │ │            │              │
│  └────────────┘ └────────────┘ └────────────┘ └────────────┘              │
│  ┌────────────┐ ┌────────────┐ ┌────────────┐ ┌────────────┐              │
│  │ redemption │ │ settlement │ │ notification│ │ audit      │              │
│  │            │ │ (read model│ │ (in-app +  │ │ append-only│              │
│  │            │ │  then stmts)│ │  push)     │ │ events     │              │
│  └────────────┘ └────────────┘ └────────────┘ └────────────┘              │
│  shared: outbox + dispatcher, idempotency store, clock, TenantContext     │
└──────────────────────────────────┬────────────────────────────────────────┘
                                   │
┌──────────────────────────────────┴────────────────────────────────────────┐
│ PostgreSQL (Flyway): relational state + append-only ledger/audit/outbox   │
└───────────────────────────────────────────────────────────────────────────┘
        External: Keycloak (OIDC, Google/Facebook brokering) | FCM/APNs
                  | per-country fiscal authority APIs (later, via verifier SPI)
```

### Component Responsibilities

| Component (backend module) | Responsibility | Typical Implementation |
|----------------------------|----------------|------------------------|
| `identity` | Maps Keycloak `sub` to `app_user`; coarse role (ADMIN, COMPANY, SHOPPER, CUSTOMER); invitation of staff | Spring Security resource server (JWT) + `app_user` table; realm roles for coarse role |
| `tenancy` | Company, company users, shopper membership (exactly one company), company fiscal identities (tax IDs, fiscal devices/locations) | Plain JPA aggregates; `TenantContext` resolved from the principal |
| `catalog` | Bonus categories and their percentage rates, versioned by validity date | `bonus_category` + `bonus_category_rate(valid_from)`; rate in basis points (integer) |
| `qrtoken` | Issue short-lived signed customer QR token; verify signature/expiry; consume `jti` once | Nimbus JOSE+JWT (already in Spring Security), ES256 or EdDSA, key ring with `kid` |
| `receipt` | Parse raw receipt QR into canonical `ParsedReceipt`; verify (v1 structural only); own the global receipt registry and its uniqueness constraint | `ReceiptParser` and `ReceiptVerifier` SPIs, registry by jurisdiction; `receipt` table with UNIQUE dedupe key |
| `fraud` | Sync rules (block or flag inside the earn transaction); async scoring and case creation; rule configuration | `FraudRule` strategy beans (phase SYNC or ASYNC), append-only `fraud_evaluation`, `fraud_signal`, `fraud_case` |
| `earning` | Orchestrates the earn flow, owns `earn_event` and `earn_attempt`, idempotency of the earn call | Single application service with one DB transaction around the commit step |
| `ledger` | The only module that moves points: accounts, transactions, entries, reversal, balance projection | Double-entry tables, append-only, invariants in DB; zero dependencies on other modules |
| `dispute` | Customer disputes, review decisions, triggers reversals through `ledger` | State machine; decisions append to `audit` |
| `redemption` | Redeem platform-wide points (spends from wallet) | Ledger txn of kind REDEEM; catalogue of what is redeemable is an open product decision |
| `settlement` | Per-company issued/reversed/redeemed totals and, later, period statements | v1: SQL views over ledger entries (company attribution on entries); later: statement tables |
| `notification` | In-app notification inbox (source of truth) and push delivery (best effort) | Outbox consumer; FCM/APNs adapter behind an interface |
| `audit` | Immutable record of who decided what (rewards, fraud decisions, role changes, config changes) | `audit_event` append-only, written in the same txn as the change |
| `shared` | Outbox table + poller, idempotency keys, injectable `Clock`, tenant context | `FOR UPDATE SKIP LOCKED` poller; no broker needed for pilot |

### Module dependency rules (enforce in CI)

```
earning ──► qrtoken, receipt, catalog, tenancy, fraud(sync API), ledger, notification(outbox only)
dispute ──► earning (read), ledger (reverse), audit
fraud(async) ◄── consumes outbox events from earning/ledger (never calls earning back synchronously)
redemption ──► ledger
settlement ──► ledger (read only)
ledger ──► (nothing)           receipt ──► (nothing but its own SPI)
```

Enforce with Spring Modulith `ApplicationModules.verify()` if it supports the chosen Spring Boot 4.x line (verify in STACK.md), otherwise ArchUnit rules. The rule that matters most: **no module except `ledger` may write ledger tables, and no module except `earning` may create an earn event.**

## Recommended Project Structure

```
backend/src/main/java/<base>/                # base package from CLAUDE.md
├── api/                    # REST controllers + DTO records per audience (customer, shopper, company, admin)
├── identity/               # app_user, Keycloak mapping, invitations
├── tenancy/                # company, membership, fiscal identity, TenantContext
├── catalog/                # bonus categories + rate versions
├── qrtoken/                # TokenIssuer, TokenVerifier, KeyRing, consumption store
├── receipt/
│   ├── spi/                # ReceiptParser, ReceiptVerifier, ParsedReceipt, VerificationResult
│   ├── registry/           # receipt table, dedupe insert, JurisdictionRegistry
│   └── ba/                 # Bosnia & Herzegovina parser(s) (per entity if formats differ) + local verifier
├── earning/                # EarnService, earn_event, earn_attempt, EarnContext
├── fraud/
│   ├── rules/sync/         # one class per rule
│   ├── rules/async/        # scorers
│   ├── config/             # fraud_rule_config (platform default + company override)
│   └── cases/              # fraud_case, review workflow
├── ledger/                 # LedgerService, account, txn, entry, balance cache, reconciliation job
├── dispute/  redemption/  settlement/  notification/  audit/
├── shared/                 # outbox, idempotency, clock
backend/src/main/resources/db/migration/        # Flyway V__ files; ledger immutability triggers live here
contract/openapi.json                             # generated by backend, consumed by all clients
web/src/
├── api/generated/          # generated client (never hand-edited)
├── features/               # company-categories, company-shoppers, flagged-activity, analytics,
│                           # admin-users, admin-fraud-review
└── auth/                   # OIDC login, route guards by role
shared/src/commonMain/      # generated Kotlin client wrapper, domain, repositories, use cases
├── feature-customer/       # token refresh, QR state holder, balance, history, alerts, disputes
├── feature-shopper/        # scan state machine, earn submission with idempotency key
└── platform/               # expect/actual: QR scanner (camera), secure storage, push token
composeApp/ androidApp/ iosApp/   # Compose UI; role-gated nav graph
deploy/                         # Keycloak realm (clients <realm>-ui, <realm>-mobile), local compose
```

### Structure Rationale

- **Module = package with a public API type, everything else package-private.** Keeps the monolith splittable later without paying microservice cost now.
- **`ledger` is dependency-free** so it can be built, property-tested and trusted first, in parallel with everything else.
- **`receipt/spi` is separated from `receipt/ba`** so adding another country is a new package plus a registry entry, not a change to `earning`.
- **One KMP app with role-gated navigation** (decision, MEDIUM confidence): the template has one `composeApp`/`androidApp`/`iosApp`, the pilot has few shoppers, and two store listings double CI/iOS-on-macOS effort. Keep `feature-customer` and `feature-shopper` separate so they can be split into two apps later (for example if staff devices need MDM distribution).

## Architectural Patterns

### Pattern 1: Single atomic "earn commit" transaction with DB-enforced uniqueness

**What:** The earn call does cheap validation first, then one DB transaction that (a) locks the customer wallet row, (b) inserts the receipt into the global registry (UNIQUE dedupe key), (c) inserts the consumed-token row (UNIQUE `jti`), (d) runs sync fraud rules needing counts, (e) writes `earn_event`, (f) writes the ledger transaction, (g) writes outbox rows (alert, async scoring) and audit. Any unique-constraint violation maps to a specific reject code. Rejected attempts are written to `earn_attempt` in a **separate** transaction so they survive the rollback.
**When to use:** Always for earn. This is the Core Value binding ("one real, unique receipt, amount not editable").
**Trade-offs:** One short, slightly heavy transaction per earn; serialised per customer by the wallet row lock (fine: a customer is physically at one till at a time). Gains: no check-then-insert race, no double credit under retries or two shoppers scanning the same receipt at once.

```java
@Transactional
public EarnResult commit(EarnCommand cmd, ValidatedInputs in) {
    wallets.lockForUpdate(in.customerId());                 // serialises caps + balance
    receipts.insertOrThrowDuplicate(in.parsedReceipt());    // UNIQUE(jurisdiction, dedupe_key)
    tokens.consumeOrThrow(in.tokenJti());                   // UNIQUE(jti)
    var verdict = fraud.evaluateSync(ctx);                  // counts/caps/pair frequency
    if (verdict.rejected()) throw new EarnRejected(verdict); // whole txn rolls back
    long points = rewards.compute(in.receiptTotalMinor(), in.rateBp());
    var earn = earnEvents.save(EarnEvent.credited(cmd, in, points, verdict.flags()));
    var txn = ledger.post(Txn.earn(earn.id(), in.companyId(), in.customerId(), points));
    outbox.publish(new PointsCredited(earn.id()), new ScoreEarnForFraud(earn.id()));
    audit.record(earn, verdict);
    return EarnResult.credited(earn, txn);
}
```

### Pattern 2: Server-derived scope, never client-supplied scope

**What:** Reward amount comes from the parsed receipt, the rate from the catalog, the company from the shopper's membership, the customer from the verified token. The request body carries only: the raw token, the raw receipt QR string, an optional category selection (validated against the company's own categories) and an idempotency key. No amount, no company id, no customer id fields exist in the earn DTO at all.
**When to use:** Every shopper-facing write endpoint.
**Trade-offs:** None worth mentioning; it is the cheapest defence against inflated-amount and cross-company fraud. Contract tests must assert the request schema has no such fields.

### Pattern 3: Double-entry append-only ledger with compensating reversals

**What:** Points exist only as ledger entries. Each transaction has N entries whose signed amounts sum to zero. Nothing is updated or deleted; a reversal is a new transaction that negates the original and references it. Balances are a derived projection.
**When to use:** All point movement (earn, reverse, redeem, adjust).
**Trade-offs:** Slightly more write volume and a mental-model cost; in exchange, settlement, audit, dispute and reconciliation fall out of the data for free. Detail in "Points ledger design" below.

### Pattern 4: Transactional outbox for async work

**What:** Alerts and async fraud scoring are rows in an `outbox` table written in the earn transaction; a poller (`SELECT ... FOR UPDATE SKIP LOCKED`, `@Scheduled`) dispatches them to handlers with retry and an attempt counter.
**When to use:** Anything that must happen if and only if the earn committed, without distributed transactions or a broker.
**Trade-offs:** At-least-once delivery, so handlers must be idempotent (key by outbox id). A broker (Kafka/RabbitMQ) is not justified before the pilot proves load; the outbox rows make a later swap trivial.

### Pattern 5: Strategy registry for per-country receipt handling and for fraud rules

**What:** `ReceiptParser`/`ReceiptVerifier` implementations register by jurisdiction code; `FraudRule` beans register with a phase. Behaviour is added by adding a bean, not by editing the orchestrator.
**When to use:** Anything the PROJECT.md calls "pluggable".
**Trade-offs:** Slight indirection; keep the interfaces tiny and the orchestrator generic.

### Pattern 6: Idempotent commands with stored response

**What:** Mobile networks retry. Every earn, dispute, redemption call carries a client-generated `Idempotency-Key`; the server stores `(principal, key) -> request hash + response`. Same key + same body returns the stored response; same key + different body is a 422/409.
**Trade-offs:** One small table; prevents the most common double-credit bug (shopper taps again on a timed-out call).

## Earn-points flow (central data flow)

```
Customer app                Shopper app (KMP)                    Backend
────────────                ────────────────                     ───────
GET /v1/customer/qr-token ─────────────────────────────────────► qrtoken.issue()
◄─ signed token (TTL ~60s, jti, kid) ; app refreshes every ~30s while QR screen is open
show QR(token)
                  scan customer QR ──► local pre-check: signature + exp (public key, kid)
                  scan receipt QR  ──► raw string only (no parsing trust on device)
                  (optional) pick category from company's list
                  POST /v1/earn {token, receiptQr, categoryId?, Idempotency-Key} ─►
                                        1  authenticate shopper; company := membership (not body)
                                        2  idempotency lookup
                                        3  verify token sig/exp/aud; customer := token.sub
                                        4  receipt: parse -> ParsedReceipt; verifier.verify()
                                        5  cheap sync rules (parseable, age window, issuer==company's
                                           fiscal identity, shopper active, shopper != customer, amount bounds)
                                        6  ── BEGIN TXN ──
                                           lock wallet; insert receipt (UNIQUE); consume jti (UNIQUE)
                                           count-based sync rules (customer caps, shopper velocity, pair freq)
                                           reward = floor(total * rate_bp / 10_000 / unit)
                                           earn_event; ledger txn (+wallet / -company issuance)
                                           outbox: PointsCredited, ScoreEarn; audit
                                        ── COMMIT ──
                  ◄─ 201 {points, newStatus}  /  4xx Problem Details with stable reject code
                                        7  (async) outbox -> notification: in-app row + push
                                        8  (async) outbox -> fraud scorer: signals, maybe case
◄─ push "You earned N points at <company>" ; inbox row ; [Dispute] button
```

Notes that drive the design:
- **Receipt checks happen before the transaction when they do not need counts**, so authority calls (future) never hold a DB lock. When a future authority verifier is slow or down, accept as `UNVERIFIED`, enqueue re-verification asynchronously, and reverse on a definitive negative (verification result is stored on the `receipt` row).
- **The `earn_attempt` log records every outcome**, including rejections with rule IDs and evidence. The pilot success metric is "fraud rules visibly blocking duplicate and altered receipts", so blocked attempts must be first-class, queryable data surfaced in the company and admin UI, not buried in logs.
- **The category question needs a product decision.** A receipt QR normally carries a total, not line items. If the shopper picks the category, the shopper influences the rate (a collusion vector, smaller than amount editing but real). Recommended v1: percentage per company with one default category used automatically; shopper category choice only if the company enables it, always logged and shown in the alert. See Open decisions.

## Points ledger design

### Accounts and sign convention

Entry amounts are **signed deltas on the account's balance**; each transaction nets to zero.

| Account type | Owner | Meaning |
|--------------|-------|---------|
| `CUSTOMER_WALLET` | customer | Points the customer holds (platform liability) |
| `COMPANY_ISSUANCE` | company | Contra account: points issued on this company's behalf. Balance is negative = what the company owes the platform |
| `COMPANY_REDEMPTION` | company | Points redeemed at this company (if redemption is company-specific; otherwise a single platform account) |
| `ADJUSTMENT` | platform | Admin corrections (must carry reason and actor) |

| Txn kind | Entries |
|----------|---------|
| EARN (N points) | wallet +N, company issuance -N |
| REVERSAL of an EARN | wallet -N, company issuance +N (`reverses_txn_id` set) |
| REDEEM (N points) | wallet -N, redemption account +N |
| ADJUSTMENT | wallet ±N, adjustment account ∓N |

The whole system sums to zero; total outstanding points = sum of wallet balances; a company's net position = sum of its issuance and redemption accounts.

### Tables (sketch)

```sql
ledger_account(id uuid pk, type text, owner_id uuid null, created_at, unique(type, owner_id))

ledger_txn(id uuid pk,
           kind text check (kind in ('EARN','REVERSAL','REDEEM','ADJUSTMENT')),
           idem_key text unique not null,           -- e.g. 'earn:'||earn_event_id ; 'reversal:'||txn_id
           reverses_txn_id uuid null references ledger_txn(id),
           source_type text, source_id uuid,        -- earn_event / dispute / redemption
           reason_code text null, actor_type text, actor_id uuid,
           created_at timestamptz not null)
create unique index on ledger_txn(reverses_txn_id) where reverses_txn_id is not null; -- one reversal per txn

ledger_entry(id bigserial pk, txn_id uuid references ledger_txn, account_id uuid references ledger_account,
             amount bigint not null check (amount <> 0),
             company_id uuid null,                  -- attribution for settlement, copied onto every entry
             created_at timestamptz not null)

wallet_balance(account_id uuid pk, balance bigint not null, version bigint)  -- projection, locked row
```

Invariants, enforced by the database and not only by code:
1. **Zero-sum per transaction:** deferred constraint trigger (`CONSTRAINT TRIGGER ... DEFERRABLE INITIALLY DEFERRED`) asserting `SUM(amount)=0` per `txn_id` at commit.
2. **Append-only:** `BEFORE UPDATE OR DELETE` triggers on `ledger_txn` and `ledger_entry` that raise; the application DB role has no UPDATE/DELETE grant on them. Flyway migrations (run by a different role) create these.
3. **At most one reversal per original transaction** (partial unique index above). Partial reversals are out of scope for v1; if ever needed, model as a separate ADJUSTMENT referencing the earn.
4. **Integer points only.** Percentages are basis points; the rounding rule (recommend floor) is a documented, tested constant; the receipt total is minor units (BAM fening). No floating point anywhere in the money path.
5. **Balance is a projection.** `wallet_balance` is updated in the same transaction under the wallet row lock; a scheduled reconciliation job compares it to `SUM(entries)` and raises an alert on drift. Company issuance accounts get **entries but no locked balance row** (a hot row touched by every earn of that company); compute their position by aggregation or a periodic rollup.

### Reversal semantics (decide once, write down)

- A reversal is triggered by: upheld customer dispute, a fraud-case decision, an admin action, or a definitive negative from a future authority verifier. Each carries reason code and actor; each is audited.
- **The receipt stays consumed after a reversal** (otherwise a reversed fraudulent receipt could be re-claimed). Releasing a receipt for legitimate re-claim is an explicit admin action with audit.
- **Wallet may go negative on reversal** if the customer already redeemed (reversal must always be possible; the ledger records the debt). Redemption itself checks `balance >= amount` under the wallet lock. Mitigation that actually closes the auto-credit exposure: **a redemption cool-off** (recently earned points are not redeemable for N hours, or redemption blocked while the account has an open fraud case). This is the cheap alternative to abandoning auto-credit, which PROJECT.md flags "Revisit". It needs only a per-earn age check at redemption (derive from earn entries), not a pending account. Keep a `PENDING` wallet account in the model as a later option if the cool-off proves insufficient.
- The `earn_event.status` (CREDITED, REVERSED, DISPUTED) is a mutable state-machine projection; the ledger and audit are the immutable truth.

## Short-lived signed customer QR tokens

**Recommendation (MEDIUM-HIGH):** server-issued, stateless-to-issue, signed JWS tokens, TTL about 60 seconds, single-use enforced at earn time.

```
header : { alg: ES256 | EdDSA, kid: "<key id>", typ: "myaward-qr+jws", v: 1 }
claims : { sub: "<opaque customer qr-subject, not the user id>", aud: "myaward-scan",
           iat, exp (= iat + 60s), jti: "<128-bit random>" }
```

- **Why server-issued over device-signed:** device-bound signing (key pair in Android Keystore / iOS Secure Enclave registered at enrolment) also works offline and binds QR to a device, but it needs `expect/actual` secure-key code and iOS cannot be built or tested on this Windows machine. Start server-issued; keep the payload an opaque versioned envelope so a device-signed scheme (`v: 2`) can be introduced without changing scanners or the earn endpoint. Revisit if the pilot shows customers lack connectivity at the till.
- **Why signed (not opaque random reference):** the shopper app can verify signature and expiry locally against a pinned/fetched public key (`kid`) and reject obvious stale screenshots immediately, with no round trip. The server remains the authority.
- **Screenshot reuse is defeated by two independent mechanisms:** expiry (a screenshot dies in about a minute) and single use (`jti` insert into `qr_token_consumption` with UNIQUE, inside the earn transaction). Consume only on **successful** earn so a mis-scanned receipt can be retried within TTL; attempt rate limits stop abuse of that.
- **Server clock only.** Expiry is judged against server time with a small skew allowance (about 10 s). Never trust device clocks for expiry on the online path.
- **Customer app:** refresh every ~30 s while the QR screen is foregrounded; show a visible countdown; Android `FLAG_SECURE` on that screen; iOS cannot block screenshots, which is acceptable because of TTL.
- **Key management:** keys loaded from environment/secret store (never in repo), `kid` rotation with overlap of at least one TTL; publish public keys through a small authenticated endpoint for the shopper app.
- **Never log the token** (it is a bearer credential for a minute); log `jti` only.
- Add a non-consuming `POST /v1/scan/customer-preview` only if the UX needs to show the shopper "who" is being served; return initials/masked display name at most, to avoid leaking customer PII to shoppers.

## Receipt verification (pluggable, per country)

```java
public interface ReceiptParser {
    String jurisdiction();                         // "BA-RS", "BA-FBIH", later "HR"...
    boolean supports(String rawQrPayload);         // sniff format
    ParsedReceipt parse(String rawQrPayload) throws ReceiptFormatException;
}
public record ParsedReceipt(String jurisdiction, String issuerTaxId, String fiscalDeviceOrPos,
        String receiptNumber, Instant issuedAt, long totalMinor, String currency,
        String dedupeKey,                          // built by the parser: stable per physical receipt
        String rawPayload) {}

public interface ReceiptVerifier {
    String id();  String jurisdiction();
    VerificationResult verify(ParsedReceipt r);    // VERIFIED | REJECTED | UNVERIFIED_UNSUPPORTED | UNAVAILABLE
}
```

- **v1 verifier is structural only** (`LocalStructuralVerifier`: well-formed, checksum/signature fields present, plausible values). It must report `UNVERIFIED_UNSUPPORTED`, not `VERIFIED`; the status is stored on the receipt row with `verifier_id` and version so later authority verification can re-process history.
- **Dedupe key is the parser's job** because the identifying fields differ per jurisdiction; the registry only enforces `UNIQUE(jurisdiction, dedupe_key)`. Normalise (trim, case, timestamp to UTC, amount to minor units) before hashing, and **always store the raw payload**.
- **Residual risk to state honestly:** with structural-only verification, a forged QR that is internally consistent passes. The shopper cannot edit the amount in the app, but local checks cannot detect a fabricated receipt. That is exactly what the authority verifier closes; it is out of scope for v1 per PROJECT.md. Compensating controls: issuer must match the company's registered fiscal identity, age window, velocity, async anomaly scoring (e.g. impossible consecutive receipt-number patterns).
- **If a receipt QR is a verification URL** (the RS fiscalization law allows a hyperlink for electronic receipts), any server-side fetch must use a host allow-list and timeouts (SSRF), and run on the async path.
- **B&H reality check (LOW confidence):** The Republika Srpska Law on Fiscalization defines a QR code as a verification element carrying the electronic-signature data on a printed receipt, or a verification hyperlink on an electronic one. The FBiH Law on Fiscalization of Transactions appeared only as drafts/proposals in the sources found, and its adoption status could not be confirmed. Entity formats may therefore differ and one entity may have no standardised QR yet. **Do not fix the parser design from documents; collect real receipt samples from the pilot company's tills first** and build parsers test-first against them. This is the main research flag of the project.

## Fraud rule engine: sync vs async

| | Sync (inside the earn request) | Async (outbox-driven) |
|---|---|---|
| Purpose | Block or flag before points exist | Detect patterns across time and entities; open cases |
| Allowed cost | Milliseconds, indexed lookups, counters | Aggregates over windows, joins, baselines |
| Outcomes | `REJECT`, `ACCEPT`, `ACCEPT_WITH_FLAG` | `SIGNAL(score, evidence)`; rolls up into `fraud_case` |
| Can reverse points? | N/A (nothing credited on reject) | Only on hard deterministic evidence (e.g. authority says invalid); otherwise opens a case for a human |

```java
public interface FraudRule {
    String id();  int version();  Phase phase();   // SYNC | ASYNC
    RuleResult evaluate(EarnContext ctx);          // PASS | FLAG(evidence) | REJECT(code, evidence)
}
```

**Sync rules (v1):** token valid/unconsumed, receipt parseable, receipt unique (DB constraint is the authority; the rule only gives a precise error and links the original earn), receipt age window (and not in the future), issuer matches the shopper's company's fiscal identity, shopper active, **shopper is not the customer** (self-earn), amount bounds, customer daily cap (count and points), shopper velocity, same shopper-customer pair frequency limit.
**Async rules:** shopper-customer pair concentration versus the company baseline, repeated or round amounts, many customers per shopper device, duplicate-attempt bursts (repeated DUPLICATE rejects by one shopper is a strong signal and is available from `earn_attempt`), earn-then-quick-redeem patterns, consecutive receipt numbers from one device scanned in bursts, offline-submission share (once offline exists).

Design points:
- **Every evaluation is persisted** (`fraud_evaluation(attempt_id, rule_id, rule_version, result, evidence jsonb)`), append-only, so a decision is explainable later. Rejections must be reviewable too.
- **Thresholds live in `fraud_rule_config`** (platform default, per-company override, versioned, audited) and are read through a cached lookup; never constants in rule classes.
- **Caps are race-safe** because they run after the wallet row lock; shopper-velocity counters can be approximate (indexed COUNT over a short window is enough at pilot scale; do not add Redis).
- **Async never blocks the till.** It reads from committed data, writes `fraud_signal`, and a case aggregator opens or updates `fraud_case` (OPEN, UNDER_REVIEW, RESOLVED_CLEAR, RESOLVED_REVERSED) visible to the owning company (own shoppers) and to admin (all). Auto-reversal is a configuration switch, default off in the pilot.
- **Collusion is only detectable, not preventable, under auto-credit.** The architecture's answer is detection signals, per-pair limits, dispute/reversal, and the redemption cool-off, not a pre-approval step.

## Multi-company tenancy and shopper scoping

**Model:** shared schema, **company is the tenant**, but **customers and wallets are platform-global** (points are platform-wide). So there are two kinds of data:

| Scope | Data | Who may read |
|-------|------|--------------|
| Tenant-scoped (has `company_id`) | bonus categories/rates, company users, shopper memberships, earn events, attempts, fraud cases/signals, analytics | Own company (COMPANY, SHOPPER limited to own events), ADMIN all |
| Platform-global | customer profiles, wallets, ledger accounts/transactions, receipt registry, token consumption, audit | Customer own; ADMIN all; companies see only company-attributed aggregates and pseudonymous customer references |

Rules:
1. **Company comes from the principal's membership, resolved server-side** into a `TenantContext`. Shopper and company endpoints never accept a company id in path or body; admin endpoints may take a filter. Look the membership up in the DB (not only a JWT claim) so removing a shopper takes effect immediately instead of after token expiry. Keycloak carries the coarse role; `shopper_membership(user_id unique, company_id)` carries the scope (UNIQUE `user_id` encodes "exactly one company").
2. **Repositories for tenant-scoped aggregates take `companyId` explicitly**, and a test (ArchUnit or reflection) fails the build if a tenant-scoped repository method lacks it. Defence in depth, optional and deferred: PostgreSQL Row-Level Security with `SET LOCAL app.company_id` per transaction (compatible with transaction-pooled managed Postgres). Not needed for a one-company pilot; the schema (`company_id` everywhere) must allow it.
3. **Receipt-to-company binding:** `company_fiscal_identity(company_id, jurisdiction, tax_id, [fiscal_device/location ids])`. A receipt whose issuer is not one of the shopper's company's identities is rejected. This is the strongest anti-fraud tenancy control: a shopper cannot award points for another business's receipt or a stranger's receipt.
4. **Privacy boundary:** companies and shoppers never see a customer's global balance or activity at other companies; they get a stable pseudonymous `customer_ref` per company at most. Settlement and analytics read attribution from ledger entries' `company_id`, never from customer data.
5. **Identity separation:** the same human may hold a customer account and a staff account; the earn rule "shopper user != customer user" must compare the underlying identity (`app_user.id`), so staff cannot earn on their own purchases by scanning themselves.
6. **Single-tenant pilot, multi-tenant schema:** build the pilot with real `company_id` plumbing now (cheap) but no self-service onboarding (out of scope).

## Settlement data model

v1 requirement is only that the ledger *records* data so settlement can be added. The ledger above already does, provided:
- Every entry carries `company_id` (issuer on EARN/REVERSAL, redeeming company on REDEEM if applicable).
- Rate/value assumptions are not baked into entries: points are an abstract unit; monetary value comes from a separate versioned table at settlement time.

```
point_value(id, valid_from, minor_units_per_point, currency)          -- versioned valuation
settlement_period(id, from_ts, to_ts, status OPEN|CLOSED, watermark_entry_id)
settlement_statement(id, period_id, company_id,
                     issued_points, reversed_points, redeemed_points, net_points,
                     point_value_snapshot, net_amount_minor, status DRAFT|ISSUED|SETTLED)
settlement_payment(id, statement_id, amount_minor, paid_at, reference)  -- payout, later
```

- **v1:** SQL views (`v_company_points_position` by company and period) over `ledger_entry`; no statement tables yet.
- **Later:** closing a period snapshots the `watermark_entry_id`; statements are immutable. A reversal posted after the period closed is a normal ledger txn in the **current** period (it appears as an adjustment line), never an edit to a closed statement.
- Net position per company = issued (negative on issuance accounts) plus redeemed at that company. Direction of payment (company pays platform vs platform pays company) falls out of the sign.
- Revenue model/pricing is undefined (PROJECT.md); the architecture deliberately does not depend on it.

## Offline scanning concerns

**Recommendation: v1 is online-only for crediting.** The Core Value (unique receipt, no screenshot reuse, server-validated) depends on server-side single-use and freshness checks. Offline crediting weakens each of them.

What goes wrong offline:
- The 60 s token expires before the queue syncs; the server cannot judge freshness except from the shopper device's `scanned_at`, which is untrusted and manipulable.
- Two shoppers (or one shopper, two devices) can queue the same screenshot/receipt; first sync wins, the other is rejected, so duplicate credit is still prevented by the UNIQUE constraints, but the *winner* may be the dishonest one and the customer sees the alert late.
- Caps and velocity are evaluated late, against stale state.
- Receipt age window must be evaluated against the scan time, not sync time.

v1 handling:
- Fail fast with a clear message when there is no connectivity; never silently queue a credit.
- **Idempotent retry of an in-flight request** (same `Idempotency-Key`) for flaky networks, so a timed-out call cannot double-credit or be lost.
- Local pre-checks only (token signature/expiry, receipt QR shape) to give instant feedback.

If offline becomes a requirement (later phase): add `scannedAt` (device clock plus monotonic offset), `deviceId`, `clientRequestId`, and `submittedOffline=true` to the earn request (**reserve these in the contract early** since contract changes need all three clients rebuilt); verify token signature and `exp` against `scannedAt` with a maximum offline window (for example 15 min to 24 h, set by risk appetite); apply tighter per-shopper offline caps; tag credits `OFFLINE_SUBMITTED` for the async fraud scorer; consider holding offline-originated points as pending. Device-bound token signing (above) also becomes more attractive then, as it removes the dependency on a server-issued token.

## Data Flow

### Request Flow (typical authenticated call)

```
Client ─► Spring Security (JWT, role) ─► Controller (DTO validation) ─► TenantContext
   ▲                                                                       │
   │                                                                       ▼
Problem Details ◄── exception mapper ◄── Application service ──► Repository ─► PostgreSQL
```

### State Management

```
Server state of record: PostgreSQL (ledger = truth for points)
Web SPA: server cache (generated client + query cache), URL state; no client-side business rules
KMP: state holders per feature (StateFlow) fed by repositories over the generated client;
     secure storage only for refresh/session material; no cached balance treated as authoritative
```

### Key Data Flows

1. **Earn:** shopper scan -> commit transaction -> ledger + outbox -> alert + async scoring (above).
2. **Dispute and reversal:** customer opens dispute on `earn_event` -> `fraud_case`/review item (company sees its own, admin sees all) -> decision (audited) -> `ledger.reverse(earnTxnId, reason, actor)` -> earn status REVERSED -> outbox alert to customer. The receipt stays consumed.
3. **Async fraud:** outbox event -> scorer reads committed data -> `fraud_signal` -> case aggregator -> review queue; optional auto-reversal switch.
4. **Redemption:** customer request (idempotent) -> lock wallet -> check balance and cool-off -> REDEEM ledger txn -> notification.
5. **Contract:** backend generates `contract/openapi.json` -> web client and Kotlin client regenerated -> all three build (per CLAUDE.md, a contract change is complete only then).
6. **Settlement (later):** ledger entries (grouped by company_id, period) -> views -> statements.

## Scaling Considerations

| Scale | Architecture Adjustments |
|-------|--------------------------|
| Pilot (1 company, few shoppers, thousands of customers) | Single Spring Boot instance, one Postgres, outbox poller in-process, no cache, no broker |
| Tens of companies, 100k customers | Multiple backend instances (outbox `SKIP LOCKED` already safe), read replica for analytics/settlement views, partition `ledger_entry` and `earn_attempt` by month, RLS hardening for tenancy |
| Very large / multi-country | Extract `fraud` scoring and notification as workers consuming the outbox via a broker; per-country verifier workers; consider event store export for analytics |

### Scaling Priorities

1. **First bottleneck:** hot rows. The company issuance account would be updated by every earn; avoid a locked balance there (aggregate or roll up). The per-customer wallet lock is fine.
2. **Second bottleneck:** analytics and async-fraud aggregate queries on `earn_event`/`ledger_entry`; add composite indexes (company_id, created_at), (shopper_id, created_at), (shopper_id, customer_id, created_at), then a read replica or summary tables.
3. **Third:** push delivery latency; it is already off the critical path.

## Anti-Patterns

### Anti-Pattern 1: Check-then-insert deduplication

**What people do:** `if (!receiptRepo.exists(key)) save(...)`.
**Why it's wrong:** two concurrent scans (or a retry) both pass the check; the receipt is rewarded twice.
**Do this instead:** UNIQUE constraint on the receipt dedupe key and on token `jti`, in the same transaction as the ledger write; map the violation to a reject code.

### Anti-Pattern 2: Balance column as the source of truth, or mutating ledger rows

**What people do:** `UPDATE wallet SET points = points + n`; "undo" by deleting or editing a row.
**Why it's wrong:** no audit, unreconcilable, settlement impossible, fraud investigation loses history.
**Do this instead:** append-only entries, compensating reversals, balance as a reconciled projection, immutability enforced by triggers and grants.

### Anti-Pattern 3: Client-supplied amount, company or customer

**What people do:** let the app send `amount` or `companyId`, validate with a UI hint.
**Why it's wrong:** directly contradicts the Core Value; any modified client defeats it.
**Do this instead:** derive everything server-side from the receipt, membership and token; contract tests asserting those fields do not exist.

### Anti-Pattern 4: Long-lived or reusable customer QR (static ID, long-TTL token)

**What people do:** encode the user id in a permanent QR.
**Why it's wrong:** one screenshot permits unlimited fake earns, and the customer cannot revoke it.
**Do this instead:** short TTL, signed, single-use `jti`, server clock, opaque subject.

### Anti-Pattern 5: Fraud logic spread across controllers/services, or heavy scoring on the request path

**What people do:** `if` chains in the earn controller; ML-ish scoring before responding.
**Why it's wrong:** unexplainable decisions, slow tills, impossible to tune per company.
**Do this instead:** rule beans with persisted evidence; cheap rules sync, pattern scoring async via outbox; thresholds in configuration.

### Anti-Pattern 6: Tenant scope from JWT claims or request parameters only

**What people do:** put `company_id` in the token at login and trust it for hours.
**Why it's wrong:** a removed shopper keeps access; a tampered request crosses tenants.
**Do this instead:** membership lookup server-side per request (cacheable for seconds), explicit `companyId` on repositories, tests for cross-tenant access.

### Anti-Pattern 7: Trusting the device clock or device-side parsing

**What people do:** shopper app parses the receipt and sends amount/time.
**Why it's wrong:** a modified client fabricates both.
**Do this instead:** send the raw QR string; parse and judge time server-side.

### Anti-Pattern 8: Treating "reversal" as "receipt is free again"

**What people do:** delete the receipt row on reversal.
**Why it's wrong:** the same fraudulent receipt can be re-submitted.
**Do this instead:** keep the receipt consumed; explicit audited admin release.

## Suggested Build Order with Dependencies

Dependencies, not calendar, drive this. Per CLAUDE.md, within a phase: backend first, then contract regeneration, then web/mobile, each verified before the next; contract-changing work precedes client work.

```
P0 Foundations ──► P1 Identity+Tenancy+Catalog ──┐
        │                                         ├──► P4 Earn slice ──► P5 Alerts+Disputes+Reversal ──► P6 Async fraud + review UIs
        ├──► P2 Ledger core (parallel to P1) ─────┤                                   │
        └──► P3 Receipt module + B&H samples ─────┘                                   └──► P7 Redemption ──► P8 Analytics+Settlement views
             + QR token service (parallel)
```

| # | Phase | Contains | Depends on | Rationale / notes |
|---|-------|----------|------------|-------------------|
| 0 | Foundations and walking skeleton | Stack decisions; backend skeleton; contract generation; Keycloak realm + local compose; generated web and Kotlin clients; CI incl. macOS for iOS; one authenticated "whoami" endpoint consumed by web and mobile | none | Proves the contract pipeline and auth on all three stacks before any domain code; surfaces KMP/iOS-on-CI issues early |
| 1 | Identity, tenancy, catalog | `app_user`, roles, company, shopper membership, company fiscal identity, bonus categories and versioned rates; minimal company portal for categories and shoppers; invitations | 0 | Earn needs company, shopper scope and rates. Tenancy plumbing (`TenantContext`, explicit `companyId` repositories, cross-tenant tests) must exist before tenant-scoped features |
| 2 | Ledger core | Accounts, txn, entries, zero-sum and immutability triggers, wallet projection, reversal, reconciliation job, property-based tests; company attribution on entries | 0 (DB only) | Dependency-free and the trust anchor; build and test in isolation, parallel with 1 and 3. Recording `company_id` now means settlement needs no backfill |
| 3 | Receipt module and QR token service | `ReceiptParser`/`ReceiptVerifier` SPI, B&H parser(s) built from real pilot receipt samples, receipt registry with UNIQUE key, local verifier; token issuer/verifier, key ring, consumption store | 0 (and real receipt samples) | **Highest research risk.** Start sample collection and entity-format research at the very start of the project, not in this phase. Token service is small and independent |
| 4 | Earn vertical slice | `earning` orchestration, sync fraud rules, reward calc, idempotency, `earn_attempt` log; shopper scan flow (camera scanner `expect/actual`); customer QR screen, balance, history | 1, 2, 3 | First end-to-end Core Value proof: unique receipt, server-derived amount, rejected duplicate visible. Bring the first real-device scanner test here |
| 5 | Alerts, disputes, reversals, audit | Outbox dispatcher, in-app inbox, push (FCM/APNs), customer dispute flow, review decision, ledger reversal, audit trail views | 4 | Closes the "auto-credit, then dispute" loop that the pilot's trust model depends on |
| 6 | Async fraud and review UIs | Async scorers, `fraud_signal`/`fraud_case`, rule config UI, company flagged-activity screen, admin system-wide review and user management | 4, 5 | Needs real earn data to tune; the sync rules from P4 already give visible blocking |
| 7 | Redemption | Redemption flow, cool-off rule, negative-balance policy | 2, 4, (5) | Product definition of "what is redeemed" must be decided first (open) |
| 8 | Analytics and settlement read model | Company analytics, `v_company_points_position`, point valuation table; statement tables only when pricing is decided | 4, 7 | Pure read side over the ledger; safe to defer or trim |

Hardening that can slot in anywhere after P4: Row-Level Security, device-bound QR tokens, offline queue, authority verifier for a country, auto-reversal switch.

**Critical path:** P0 -> (P1, P2, P3 in parallel) -> P4 -> P5. Anything after P5 can be reordered without breaking dependencies.

## Integration Points

### External Services

| Service | Integration Pattern | Notes |
|---------|---------------------|-------|
| Keycloak (or managed OIDC) | Resource server JWT validation in backend; Authorization Code + PKCE for web (`<realm>-ui`) and mobile (`<realm>-mobile`); Google/Facebook brokered in Keycloak | Config via env vars only; no secrets in realm file; coarse roles from realm roles, company scope from DB |
| FCM / APNs | `PushSender` interface behind the notification outbox consumer | Push is best effort; the inbox table is the source of truth; iOS push can only be verified on macOS CI/real device |
| Fiscal authority APIs (per country, later) | `ReceiptVerifier` implementation, async by default with timeouts, circuit breaker, stored raw response | Unknown availability and terms in B&H; research spike per country; SSRF allow-list if URL based |
| PostgreSQL (Neon/Railway/other) | Flyway migrations, connection via env, separate migration role with DDL and app role without UPDATE/DELETE on ledger/audit tables | Triggers and grants must work on the managed target; verify early (deploy-portability) |

### Internal Boundaries

| Boundary | Communication | Notes |
|----------|---------------|-------|
| `api` -> modules | Direct calls to module public API types | DTOs never leak entities; Problem Details with stable reject codes shared with clients through the contract |
| `earning` -> `ledger` | Direct call inside the same transaction | Only way to credit points |
| `earning` -> `fraud` (sync) | Direct call, same transaction | Returns verdict plus evidence |
| `earning`/`ledger` -> `notification`, `fraud` (async) | Outbox events, at-least-once | Handlers idempotent on outbox id |
| `dispute` -> `ledger` | Direct call (`reverse`) in the decision transaction | One reversal per txn guaranteed by index |
| Backend <-> clients | OpenAPI contract only | Generated clients never hand-edited; reject codes are enums in the contract |
| `settlement` -> `ledger` | Read-only views | No writes |

## Open Decisions (need user/product input or a spike)

1. **Receipt QR format per B&H entity and what is verifiable.** Blocks P3 design. Action: collect real receipts from the pilot company, determine entity (RS vs FBiH), parse them, check whether a public verification endpoint exists. LOW confidence today.
2. **Bonus category selection.** Total-only receipts mean category is either per-company default or a shopper choice (which is a rate-manipulation vector). Recommend default-category-per-company for the pilot.
3. **What redemption means** (vouchers, company-specific redemption, platform catalogue) and whether redemption is attributed to a company; drives `COMPANY_REDEMPTION` accounts and settlement direction.
4. **Point-to-currency ratio and rounding rule** (points per BAM minor unit; floor recommended).
5. **Auto-credit exposure** (PROJECT.md "Revisit"): recommended mitigation is the redemption cool-off plus negative-balance-on-reversal; a `PENDING` wallet is the fallback.
6. **Single KMP app with role-gated navigation versus two apps** (recommend one for the pilot).
7. **Customer QR connectivity assumption**: server-issued tokens need the customer online; switch to device-bound signing only if pilot evidence demands.
8. **Spring Modulith availability for the chosen Spring Boot 4.x line**; ArchUnit is the fallback (confirm in STACK.md).

## Sources

- PROJECT.md and CLAUDE.md of this repository (requirements, constraints, layout, Key Decisions) - HIGH for project facts.
- Republika Srpska Law on Fiscalization, as summarised in search results: https://www.paragraf.ba/propisi/republika-srpska/zakon-o-fiskalizaciji.html - MEDIUM for "QR is a mandatory verification element; hyperlink on electronic receipts"; current verification procedure not confirmed.
- fiscal-requirements.com note on RS customers verifying receipts (2022, forward-looking): https://www.fiscal-requirements.com/news/1458-in-the-republic-of-srpska-customers-will-soon-be-able-to-digitally-check-fiscal-receipts-as-well-as-report-taxpayers - LOW (dated, "will soon").
- FBiH Law on Fiscalization of Transactions drafts/proposals: https://fbihvlada.gov.ba/uploads/documents/prijedlog-zakona-o-fiskalizaciji-b-1-dio_1764849616.pdf and https://fbihvlada.gov.ba/uploads/documents/nacrt-zakona-o-fiskalizaciji-b-1_1732887662.pdf - LOW for adoption status; no official FBiH citizen-verification page was found.
- Patterns (double-entry ledgers, transactional outbox, idempotency keys, signed short-lived tokens, PostgreSQL deferred constraint triggers, `FOR UPDATE SKIP LOCKED` queues, Hibernate discriminator multi-tenancy and PostgreSQL RLS) are established industry practice drawn from background knowledge, not verified against fresh documentation in this session. Version-specific API details (Spring Boot 4 / Spring Modulith / Hibernate 7) must be confirmed via Context7 during planning. - MEDIUM.

---
*Architecture research for: receipt-bound multi-company rewards platform (My Award)*
*Researched: 2026-12-08*
