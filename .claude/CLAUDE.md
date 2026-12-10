<!-- GSD:project-start source:PROJECT.md -->

## Project

**My Award**

A rewards platform connecting companies, shoppers (company staff, e.g. cashiers) and customers. Companies offer percentage-based rewards per bonus category. A shopper records a purchase by scanning the customer's QR identity and the purchase's fiscal receipt QR. The customer earns platform-wide points tied to that specific, verified receipt, and redeems them later. The central design goal is to make point fraud (fake purchases, reused receipts, inflated amounts, shopper-customer collusion) hard and visible.

**Core Value:** Every point awarded is tied to one real, unique fiscal receipt whose amount cannot be edited by the shopper. If everything else fails, this anti-fraud binding must hold.

### Constraints

- **Tech stack**: To be decided with the user, within the template's Spring Boot, React/TypeScript and KMP layout (see CLAUDE.md). PRD tech choices not binding
- **Contract**: OpenAPI contract is spec-first: hand-written `contract/openapi.json` is the source of truth; the backend generates Spring interfaces and DTOs from it and all clients generate from it
- **Platform**: Windows dev machine; iOS builds only in CI on macOS
- **Hosting**: Platform-neutral; configuration through environment variables only
- **Security**: No secrets in the repo; the shopper must never be able to set or edit the reward amount

<!-- GSD:project-end -->

<!-- GSD:stack-start source:research/STACK.md -->

## Technology Stack

## Biggest Risks and Template Friction (read first)

## Recommended Stack

### Core Framework (backend/)

| Technology | Version | Purpose | Why | Confidence |
|------------|---------|---------|-----|------------|
| Java (Temurin) | 25 LTS (21 is the template floor and works) | Runtime | LTS since Sept 2025; Java 24+ removed virtual-thread pinning on `synchronized`, which helps if virtual threads are enabled (`spring.threads.virtual.enabled=true`). Template says 21+. Keep the KMP Gradle build on a JDK the Kotlin/AGP versions support; the backend and KMP JDKs are independent. | MEDIUM |
| Spring Boot | **4.2.0** (take 4.2.1 when released; 4.1.3 is the conservative fallback) | Application framework | Current GA line (4.2.0 on 2026-11-19; 4.1.3 latest 4.1). 4.0.x is already at 4.0.9 and nearing end of OSS support, so do not start on it. springdoc 3.2.1 targets 4.2.0 exactly. | HIGH |
| Spring Framework | 7.1.0 (managed by Boot) | Core, `RestClient`, built-in `@Retryable` / `@ConcurrencyLimit` | Do not override the BOM. | HIGH |
| Spring Security | 7.2.0 (managed) | OAuth2 resource server (JWT) | `spring-boot-starter-security-oauth2-resource-server`; no Keycloak adapter (deprecated). | HIGH |
| Hibernate ORM | 7.4.15.Final (managed) | JPA | Do **not** pull Hibernate 8.0.0.CR2 (candidate release). | HIGH |
| Jackson | 3.1.8, `tools.jackson` packages (managed) | JSON | Boot 4 uses Jackson 3. Check any third-party library that assumes `com.fasterxml.jackson` before adopting it. | HIGH |
| OpenAPI Generator Maven plugin (`org.openapitools:openapi-generator-maven-plugin`) | 7.28.0 | Generates Spring interfaces and DTOs from the hand-written `contract/openapi.json` | Generator `spring` with `interfaceOnly=true`, `skipDefaultInterface=true`, `openApiNullable=false`, `useBeanValidation=true`, `useSpringBoot4=true`, `useJackson3=true`, `useTags=true`, `documentationProvider=none`, `annotationLibrary=none`, `generateSupportingFiles=false`; output in `target/generated-sources`, never committed; controllers implement the generated `XxxApi` interfaces. Do not leave `interfaceOnly` off (the spike emitted a broken stub controller). Spike on Boot 4.2.0 compiled and passed 5 MockMvc tests; unverified: Problem Details mapping of validation errors, Spring Security, Spring Modulith with generated packages, a full-size spec. | MEDIUM |
| springdoc-openapi | 3.2.1 (`springdoc-openapi-starter-webmvc-ui`) | Optional: drift-check test and Swagger UI only; not the contract source | Only springdoc 3.x works with Boot 4; 3.2.x targets Boot 4.1/4.2. Can be dropped when neither the drift check nor Swagger UI is wanted. | MEDIUM-HIGH |
| Spring Modulith | 2.2.0 | Module boundaries, transactional event publication registry (outbox) | Gives `ledger`, `receipt`, `fraud`, `notification` module boundaries and a persisted, retried after-commit event mechanism (`@ApplicationModuleListener`) so a push is never lost or sent for a rolled-back reward. Compatibility with Boot 4.2.0 is assumed (released the same day); verify in the first backend phase. If it fails, use a hand-rolled outbox table plus `@Scheduled` with ShedLock. | MEDIUM |
| Maven wrapper | 3.9.x (not Maven 4 RC) | Build | Template mandates Maven. | HIGH |

### Database

| Technology | Version | Purpose | Why | Confidence |
|------------|---------|---------|-----|------------|
| PostgreSQL | **18.x** (18.7 current; 17.12 acceptable) | System of record, ledger, dedupe | 19.0 only shipped 2026-11-19; managed hosts lag. 18 has built-in `uuidv7()` (time-ordered primary keys, good index locality for append-only tables). Supported to Nov 2030. | HIGH (18), MEDIUM (host availability: check the chosen host) |
| Flyway | 12.11.0 (managed by Boot BOM; latest upstream is 13.13.0, do not override) | Migrations | Boot 4 needs `spring-boot-starter-flyway` plus `flyway-database-postgresql`. Template mandates Flyway. | HIGH |
| PostgreSQL JDBC | 42.7.14 (managed) | Driver | | HIGH |
| HikariCP | 7.1.0 (managed) | Pool | Keep pool small when the host pools too. | HIGH |

### Authentication and Authorization

| Technology | Version | Purpose | Why | Confidence |
|------------|---------|---------|-----|------------|
| Keycloak | **26.8.2** (container `quay.io/keycloak/keycloak:26.8.2`) | OIDC provider, social login broker (Google, Facebook, Apple), roles | Current 26.x patch (26.8.0 on 2026-10-01; 26.8.1 and 26.8.2 carry security fixes, so avoid 26.7.x). Pin an exact tag. | HIGH |
| `keycloak-admin-client` | 26.0.13 (latest published artifact; test against a 26.8 server) | Backend provisions shopper and company users | The admin REST API is stable across 26.x, but the client artifact lags the server. Wrap it behind an `IdentityAdmin` port in `backend/` so it can be replaced by raw `RestClient` calls. | MEDIUM |
| Nimbus JOSE+JWT | transitive via Spring Security | Only if the QR identity token is a signed JWT (see below) | Opaque server-issued tokens are recommended instead. | HIGH |

### Web SPA (web/)

| Technology | Version | Purpose | Why | Confidence |
|------------|---------|---------|-----|------------|
| Node.js | 26 LTS (24 LTS acceptable; `@hey-api/openapi-ts` needs >= 22.18) | Toolchain | | HIGH |
| React | 19.3.1 | UI | | HIGH |
| Vite | 8.4.2 with `@vitejs/plugin-react` 6.3.1 | Build | Template mandates Vite. | HIGH |
| TypeScript | **6.0.3, not 7.x** | Types | TypeScript 7.0.2 is `latest` on npm, but `typescript-eslint` 8.75.0 declares `typescript >=4.8.4 <6.1.0`. Staying on 6.0.x keeps the lint pipeline (required by `web-spa-conventions`) working. Revisit when typescript-eslint supports 7. | HIGH (peer range verified) |
| TanStack Query | 5.108.7 | Server state | Generated hooks target it. | HIGH |
| `@hey-api/openapi-ts` | 0.99.0 (pin exact; pre-1.0, API churn) | Typed client, TanStack Query hooks and Zod schemas generated from `contract/openapi.json` | Matches "client, types and validation come from the contract". Alternative: Orval 8.52.0. | MEDIUM |
| Zod | 4.6.7 | Validation generated from contract | | HIGH |
| React Router | 8.5.3 | Routing | Any mainstream router works; not load-bearing. | MEDIUM |
| `oidc-client-ts` + `react-oidc-context` | 3.5.0 + 3.3.1 | Auth Code + PKCE, in-memory token store, refresh | Vendor-neutral, so "managed OIDC" instead of Keycloak stays possible (CLAUDE.md requires replaceable auth). Use `InMemoryWebStorage` for tokens. Alternative: `keycloak-js` 26.2.5 (Keycloak-specific). | HIGH |
| react-hook-form + i18next | 7.93.0 + 27.2.11 | Forms, i18n (`en`, add `bs` for B&H) | Template requires i18n catalog. | HIGH |
| Vitest / Playwright / ESLint | 5.1.2 / 1.65.2 / ESLint 9 or 10 + typescript-eslint 8.75.0 | Tests and lint | | HIGH |

### Mobile (shared/, composeApp/, androidApp/, iosApp/)

| Technology | Version | Purpose | Why | Confidence |
|------------|---------|---------|-----|------------|
| Kotlin | **2.4.21** (move to 2.5.x after its first patch) | Language | 2.5.0 is 6 days old (2026-12-02). Boot's BOM also pins 2.4.21, and KMPNotifier 2.0.0 requires Kotlin >= 2.4.0. Never bump as a side effect (template rule). | MEDIUM-HIGH |
| Compose Multiplatform | 1.13.0 | UI | Latest; iOS stable since 1.8. Minimums: Android API 21, iOS 14. | HIGH |
| Android Gradle Plugin / Gradle | AGP 9.5.3 / Gradle 9.9.3 | Build | AGP 9 requires the new `com.android.kotlin.multiplatform.library` plugin for KMP library modules and expects the Android application in its own module, which the template's `shared/` + `androidApp/` split already follows. | MEDIUM-HIGH |
| Ktor client | 3.6.2 (OkHttp engine on Android, Darwin on iOS) | HTTP | Template rule. | HIGH |
| kotlinx.serialization / coroutines | 1.11.0 / 1.11.0 | Serialization, async | | HIGH |
| Koin | 4.2.2 (not 4.3.0-Beta1) | DI | Template default. | HIGH |
| Kermit | 2.2.0 | Logging (release no-ops) | Template allows Napier or Kermit. | MEDIUM |
| **KScan** (`io.github.ismai117:KScan`) | 0.10.0 (Apache-2.0; pre-1.0) | QR/barcode scanning on Android and iOS | Compose Multiplatform scanner: zxing-cpp on Android, AVFoundation on iOS, also desktop and web. Most complete open option; update on 2026-09-19. **Wrap it behind an own `QrScanner` interface in `shared/`** so it can be replaced by CameraX + ML Kit (Android) and AVFoundation via `UIKitView` (iOS) if the spike fails. | MEDIUM |
| qrose | 1.3.1 | Render the customer identity QR in Compose | Pure Compose Multiplatform QR renderer, no platform views. | MEDIUM-HIGH |
| kmp-oidc (`io.github.kalinjul.kotlin.multiplatform:oidc-appsupport`, `oidc-ktor`) | 0.18.4 (pre-1.0) | Auth Code + PKCE via Custom Tabs (Android) and `ASWebAuthenticationSession` (iOS), Ktor bearer plugin, secure token store | Satisfies `kmp-conventions` (system browser, PKCE, secure storage). README compatibility table only lists Kotlin 2.3.0 for 0.18.x, so verify against Kotlin 2.4.21. Fallback: AppAuth-Android 0.11.1 plus AppAuth-iOS behind the `TokenStore`/`AuthClient` interfaces. Note: no client-side signature validation (the server validates). | MEDIUM-LOW |
| KMPNotifier (`io.github.mirzemehdi:kmpnotifier`) | 2.0.0 | FCM token, receive/show push, tap handling on Android and iOS | Push only on Android and iOS, needs Kotlin >= 2.4.0, Firebase project, `google-services.json`, `GoogleService-Info.plist`, Firebase Messaging SPM package 12.x, Push and Background Modes capabilities. Hide behind a `PushRegistrar` interface. Alternative: GitLive `firebase-messaging` 3.0.0 (published 2026-12-07, too new; heavier). | MEDIUM |

### Infrastructure and Push (backend side)

| Technology | Version | Purpose | Why | Confidence |
|------------|---------|---------|-----|------------|
| Firebase Admin SDK (Java) | 9.12.0 | Send FCM messages (FCM relays to APNs for iOS) | One server API for Android and iOS. Wrap in a `PushSender` port; credentials from an env var (service-account JSON), never a file in the repo. | HIGH |
| ShedLock | 7.12.0 | Single-run guard for `@Scheduled` jobs (nightly pair-anomaly scan, outbox sweeper) when more than one backend instance runs | Only needed once the backend scales beyond one instance; skip for the single-instance pilot. | MEDIUM-HIGH |
| Bucket4j (PostgreSQL JDBC module) | 8.23.0 (`bucket4j_jdk17-postgresql`) | API-abuse throttling (login, QR-token and scan endpoints) only | Not for business velocity limits (see below). Optional for the pilot; skip if the host/proxy provides rate limiting. | MEDIUM |
| jsoup | 1.24.1 | Only if a receipt verifier must read an HTML verification page | Prefer a structured payload; scraping is fragile. | MEDIUM |

### Testing

| Technology | Version | Why |
|------------|---------|-----|
| JUnit 6.1.3, Mockito 5.24.0 (Boot-managed), Testcontainers 2.0.5 with `testcontainers-postgresql` (use the real PostgreSQL 18 image) | Ledger and dedupe correctness depends on real Postgres constraints and locks; H2 (the PRD's choice) must not be used. |
| `kotlin.test`, Turbine, Ktor `MockEngine` | Per `kmp-testing-patterns`. |

## Domain-Specific Decisions

### 1. QR / barcode scanning

### 2. Customer QR identity (generation)

- **Do not encode a static customer id.** A screenshot would be reusable by anyone, including colluding shoppers.
- **Recommended:** the app calls `POST /me/qr-token` and receives an opaque, 128-bit random token (SecureRandom), TTL about 60 s, bound to the customer, stored hashed server-side, consumed when the reward is committed (single use). The app renders it with qrose and refreshes about every 45 s while the screen is in the foreground. Opaque beats a signed JWT here because single-use and instant revocation are needed anyway, and no signing-key management is required.
- **Offline variant (decision for later):** TOTP-style HMAC token (RFC 6238 idea) from a per-device secret allows generation without network; verification stays server-side. More moving parts; defer unless the requirements demand offline customers.
- Mobile rendering: qrose 1.3.1 (or ZXing core 3.5.4 matrix rendered by hand). Web rendering (only if needed): `qrcode.react` 4.2.0.

### 3. Receipt QR parsing and verification (backend)

- Put it behind two ports in `backend/`: `ReceiptParser` (per jurisdiction/format, pure function, heavy unit tests with real samples) and `ReceiptVerifier` (v1 `ParseOnlyVerifier`; later `AuthorityVerifier` per country). Select by a `jurisdiction` configuration value, not by hard-coded host.
- **Likely formats (unverified):** RS follows the Serbian TaxCore/SUF model, where the QR content is a verification URL of the form `https://<suf-host>/v/?vl=<opaque base64 payload>`. The `vl` structure is documented only in TaxCore's "Create Verification URL" help pages, which I could not read. FBiH: unknown. Treat all of this as LOW confidence until real samples are decoded.
- **Dedupe on canonical identifiers, never on the raw string.** Compute a fingerprint (SHA-256) over the normalised issuer id (RS: taxpayer JIB), receipt number/counter, and signature or timestamp, store it in a `UNIQUE` column, insert with `INSERT ... ON CONFLICT DO NOTHING`, and treat zero rows as "duplicate". Raw-string dedupe is bypassed by query-parameter order, case, `http` vs `https`, base64 padding and trailing characters.
- **Store the raw payload** and every parsed field with the reward, for audit and re-verification later.
- **If the verifier fetches a URL, that is an SSRF vector** (the URL comes from a shopper-controlled QR). Never fetch the host found in the QR: map the payload to a configured, allow-listed authority host, https only. Spring Boot 4.1+ ships `InetAddressFilter` for HTTP client SSRF mitigation; use it. Use `RestClient` (template rule) with timeouts and Spring Framework 7's built-in `@Retryable` / `@ConcurrencyLimit`, or Resilience4j if a circuit breaker is wanted.
- **Business checks beyond parsing (cheap and strong):** the receipt issuer must belong to the shopper's company (prevents using other stores' receipts), receipt age window, refund/storno receipts earn no points and trigger reversal, receipt time in the future, and total in a plausible range. Timezone `Europe/Sarajevo`; keep `timestamptz` in the database and inject `Clock`.

### 4. Points ledger in PostgreSQL

- **Append-only, double-entry ledger.** Tables: `account` (customer wallet, company issuance, platform), `ledger_transaction` (one row per business event: reward, reversal, redemption), `ledger_entry` (lines, signed, sum of entries per transaction = 0). Corrections and dispute reversals are new compensating transactions linked to the original, never updates or deletes. This gives the per-company issued/redeemed ledger that settlement needs later.
- **Types:** points as `bigint`; money as `bigint` minor units (fenings) or `numeric(19,2)`; percentages as basis points or `numeric(5,2)`; compute with `BigDecimal` and an explicit `RoundingMode` (decide and document: round down in the platform's favour). Never floats.
- **Balance:** a cached `account_balance` row updated in the same transaction as the entries, with a `CHECK (balance >= 0)` for customer wallets, and a reconciliation query/test (`SUM(entries) = balance`).
- **Concurrency:** default READ COMMITTED. `SELECT ... FOR UPDATE` on the customer's account row serialises concurrent scans for one customer, which is also where the per-customer caps are evaluated (otherwise two simultaneous scans both pass the cap). The receipt uniqueness is enforced by the unique index, not by application checks. Avoid SERIALIZABLE (retry complexity for little gain).
- **Idempotency:** `Idempotency-Key` header stored with a unique index on the reward request, so a mobile retry after a timeout returns the original result.
- **Immutability enforcement:** a `BEFORE UPDATE OR DELETE` trigger on ledger tables that raises, and ideally a restricted application DB role without UPDATE/DELETE on them (Flyway runs as the owner role). The restricted role is a hardening step that needs two datasources/credentials, which the template does not describe; decide whether the pilot needs it.
- **Audit trail:** explicit `reward_decision` and `fraud_decision` rows (inputs, rule outcomes, rule-config version, actor) rather than Hibernate Envers; Spring Data JPA auditing only for created/updated stamps.
- **IDs:** `uuidv7()` (PostgreSQL 18) for externally visible identifiers.
- Index plan for rules: `(customer_id, created_at)`, `(shopper_id, created_at)`, `(shopper_id, customer_id, created_at)`, `(company_id, created_at)`.

### 5. Fraud rules and velocity limits

- **Hand-rolled rule pipeline, no rule engine.** Drools and similar add a DSL, a runtime and an upgrade burden that a handful of auditable rules do not justify; Easy Rules is unmaintained. Shape: `sealed interface FraudRule { RuleOutcome evaluate(RewardContext ctx); }`, `RuleOutcome(ALLOW | FLAG | REJECT, code, evidence)`. Run **all** rules (no short-circuit) and persist every outcome in the decision record, so the admin console can show why.
- **Hard rules (REJECT):** unparseable payload, duplicate receipt, issuer not the shopper's company, receipt outside age window, refund receipt, customer token invalid/expired. **Soft rules (FLAG, credit anyway per the auto-credit decision):** velocity caps, pair concentration, amount outliers, round-number amounts, time clustering. Whether a soft rule should hold the credit instead is a requirements decision (PROJECT.md already marks auto-credit as "revisit").
- **Velocity limits are business rules, not API rate limiting.** Compute them from the rewards table with SQL window counts inside the same transaction that holds the customer account lock (per customer per day, per shopper per hour, per shopper-customer pair per week, per company per day). Thresholds live in a versioned `fraud_rule_config` table (global defaults, per-company overrides), editable by Admin. Bucket4j is the wrong tool here: its buckets are not tied to a decision record and are not auditable; reserve it for login and QR-token endpoint throttling.
- **Pair anomaly detection and collusion signals:** a nightly job (`@Scheduled`, ShedLock if multi-instance) computing shopper-customer concentration, repeated same-pair rewards, customers rewarded only by one shopper, and shopper activity outside shift hours, writing `fraud_flag` rows to the review queues. Plain SQL or materialized views.
- Dispute and reversal produce compensating ledger transactions and an audit row; a flagged-then-reversed reward must not lock the points the customer already spent (decide the negative-balance policy in requirements).

### 6. Push notifications for alerts

- **Source of truth is a `notification` table (in-app inbox)**; push is best-effort delivery. Write the notification row in the same transaction as the ledger credit, publish an event, and let the after-commit listener (Modulith event publication registry) call `PushSender`. Failed sends retry from the registry. Push cannot be trusted for the dispute window because users disable notifications.
- Device tokens: `device_token` table (customer, platform, token, last_seen); delete tokens on FCM `UNREGISTERED`/invalid responses.
- FCM only (it brokers APNs). Huawei devices without Google services will not receive push; the inbox covers them. Email as a second channel is optional (Spring Boot mail starter), a requirements decision.
- iOS requirements: Apple Developer account, APNs auth key uploaded to Firebase, Push Notifications capability. Android 13+ needs the runtime `POST_NOTIFICATIONS` permission (ask in context, not on first launch).

### 7. OIDC with Keycloak

- Realm roles `admin`, `company`, `shopper`, `customer` (replace the template's `<realm>-viewer/-editor` pair; update the realm file and `api-contract-sync` references). Clients: `<realm>-ui` (public, PKCE S256, exact redirects) and `<realm>-mobile` (public, PKCE S256, custom scheme or app link); both app audiences mapped so the API can validate `aud`.
- Backend: `spring-boot-starter-security-oauth2-resource-server`, `issuer-uri` from an environment variable, a `JwtAuthenticationConverter` mapping `realm_access.roles` to authorities, method security (`@PreAuthorize`) per role.
- **Keep the shopper-to-company relation in the database, not in token claims.** Tokens go stale; a removed or reassigned shopper must lose access immediately. Look up `shopper.company_id` and an `active` flag per request (cached briefly). Use short access tokens (5 to 15 minutes).
- Social login (Google, Facebook, Apple) is configured as Keycloak identity providers; the apps always go through the system browser to Keycloak (`kc_idp_hint` to jump to a provider). No native Google/Facebook SDKs in the apps. Customers self-register through Keycloak; shopper and company users are created by the backend via the admin client (or invited by email with required actions); consider requiring MFA (Keycloak 26 supports passkeys) for Admin and Company.
- The issuer must be identical for web, mobile and API (same public host), as the template notes.

## Alternatives Considered

| Category | Recommended | Alternative | Why Not |
|----------|-------------|-------------|---------|
| KMP scanner | KScan 0.10.0 behind own interface | QRKit (ChainTech, 3.1.3, last update Aug 2025), Kamera/CameraK 1.2, zscanner | Less active or narrower; KScan covers both platforms with open-source decoders. |
| KMP scanner | KScan | Commercial SDKs (Scanbot, Dynamsoft) | Licence cost; pilot does not need them. Reconsider only if real receipts fail to decode reliably. |
| Web scanner | `@yudiel/react-qr-scanner` | `html5-qrcode`, `qr-scanner`, `@zxing/browser` 0.2.1 | Abandoned or stale. |
| Customer QR | Opaque single-use token, 60 s | Static id; JWT; TOTP | Static is screenshot-able; JWT cannot be single-use without server state; TOTP deferred (offline need). |
| Fraud rules | Hand-rolled pipeline | Drools, Easy Rules | Heavy or unmaintained for a small auditable rule set. |
| Velocity limits | SQL counts under account lock | Bucket4j / Resilience4j rate limiter | Resilience4j is per-JVM; Bucket4j is for request throttling, not auditable business caps. |
| Push client | KMPNotifier 2.0.0 | GitLive firebase-kotlin-sdk 3.0.0; native code per platform | 3.0.0 published yesterday and heavier; native duplicates work. |
| Mobile OIDC | kmp-oidc 0.18.4 | AppAuth-Android + AppAuth-iOS directly | More glue code, but more mature. Fallback if the spike fails. |
| Web OIDC | `oidc-client-ts` + `react-oidc-context` | `keycloak-js` | Locks the SPA to Keycloak. |
| Web client generator | `@hey-api/openapi-ts` | Orval 8.52.0, `openapi-typescript` 7.13.0 | Both viable; hey-api gives SDK, TanStack Query and Zod in one tool. |
| Kotlin client generator | OpenAPI Generator 7.28.0 `kotlin` (`multiplatform`) after spike | ogen, kotlin-sdkgen, hand-written Ktor over generated models | Alternatives claim 3.1 support but are unverified; use only if the spike fails. |
| Database | PostgreSQL 18 | PostgreSQL 19.0; H2 (PRD) | 19 days old; H2 cannot reproduce ledger constraints and locks. |
| Migrations | Flyway | Liquibase (PRD) | Template mandates Flyway. |
| Backend framework | Boot 4.2.0 | Boot 4.1.3 / 4.0.9 | 4.1.3 is a safe fallback; 4.0.x is near end of OSS support. |
| Kotlin | 2.4.21 | 2.5.0 | Six days old; ecosystem (KSP, libraries) not yet caught up. |
| TypeScript | 6.0.3 | 7.0.2 | typescript-eslint peer range excludes it. |
| Receipt dedupe | Canonical-fingerprint unique index | Raw-string unique index; application-level check | Bypassable / racy. |
| Contract source | Hand-written spec; Spring interfaces and DTOs generated from it | Code-first springdoc export from controllers | The spec is the single reviewed artifact; renaming an operationId or schema field breaks the build instead of drifting (spike evidence). |

## Installation

# backend/ (Maven): add to pom.xml, versions come from the Boot 4.2.0 BOM unless noted

#   org.springframework.boot: spring-boot-starter-webmvc, spring-boot-starter-validation,

#     spring-boot-starter-data-jpa, spring-boot-starter-flyway, spring-boot-starter-actuator,

#     spring-boot-starter-security-oauth2-resource-server, spring-boot-starter-restclient

#   org.flywaydb: flyway-database-postgresql

#   org.postgresql: postgresql

#   build plugin org.openapitools: openapi-generator-maven-plugin 7.28.0 (generator spring, see ui-contract.md section 2)

#   (optional) org.springdoc: springdoc-openapi-starter-webmvc-ui 3.2.1 (drift check and Swagger UI only)

#   org.springframework.modulith: spring-modulith-starter-jpa 2.2.0 (verify Boot 4.2 compatibility)

#   com.google.firebase: firebase-admin 9.12.0

#   test: spring-boot-starter-test, spring-boot-starter-security-test, spring-boot-testcontainers,

#         org.testcontainers:testcontainers-postgresql 2.0.5

# web/

# only if a web scanner is required:

# shared/ composeApp/ (gradle/libs.versions.toml, all versions in the catalog)

# kotlin = "2.4.21", compose-multiplatform = "1.13.0", agp = "9.5.3", ktor = "3.6.2",

# kotlinx-serialization = "1.11.0", kotlinx-coroutines = "1.11.0", koin = "4.2.2", kermit = "2.2.0",

# kscan = "0.10.0", qrose = "1.3.1", kmp-oidc = "0.18.4", kmpnotifier = "2.0.0"

# Gradle wrapper 9.9.3

## Sources

- Spring Boot 4.2.0 BOM (`spring-boot-dependencies-4.2.0.pom` on Maven Central): managed versions for Framework 7.1.0, Security 7.2.0, Hibernate 7.4.15, Flyway 12.11.0, Jackson 3.1.8, Testcontainers 2.0.5, Kotlin 2.4.21 (HIGH, read directly)
- Maven Central `maven-metadata.xml` for springdoc, Bucket4j, Firebase Admin, Keycloak, Flyway, ShedLock, Modulith, Ktor, Koin, Compose, KScan, qrose, kmp-oidc, KMPNotifier, GitLive (HIGH for existence and dates)
- npm registry for React, Vite, TypeScript, typescript-eslint peer range, hey-api, oidc-client-ts, QR scanner packages (HIGH)
- Google Maven for CameraX 1.7.0, ML Kit barcode-scanning 17.3.0, Code Scanner 16.1.0, AGP 9.5.3 (HIGH)
- [Spring Boot 4.0.0 available now](https://spring.io/blog/2025/11/20/spring-boot-4-0-0-available-now/), [Spring Boot 4.1.0 available now](https://spring.io/blog/2026/06/10/spring-boot-4/) (HTTP client SSRF `InetAddressFilter`), [Spring Boot 4.1.1](https://spring.io/blog/2026/08/20/spring-boot-4-1-1-available-now/), [Spring Boot 4.2.0-RC1](https://spring.io/blog/2026/10/23/spring-boot-4-2-0-RC1-available-now/) (MEDIUM; no official 4.2.0 GA post found, GA date confirmed via Maven Central)
- [springdoc-openapi releases](https://github.com/springdoc/springdoc-openapi/releases): 3.2.1 targets Boot 4.2.x, 3.2.0 targets 4.1.x (HIGH)
- [PostgreSQL versioning policy](https://www.postgresql.org/support/versioning/) (HIGH)
- [Keycloak 26.8.0 released](https://www.keycloak.org/2026/10/keycloak-2680-released), [26.8.2 released](https://www.keycloak.org/2026/11/keycloak-2682-released) (MEDIUM-HIGH)
- [Compose Multiplatform compatibility and versioning](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html), [What's new in Kotlin 2.5](https://kotlinlang.org/docs/whatsnew25.html), [Update your projects for AGP 9](https://blog.jetbrains.com/kotlin/2026/01/update-your-projects-for-agp9/) (HIGH)
- [KScan](https://github.com/ismai117/KScan), [KMPNotifier](https://github.com/mirzemehdi/KMPNotifier), [kotlin-multiplatform-oidc](https://github.com/kalinjul/kotlin-multiplatform-oidc) READMEs (MEDIUM: maintenance recency inferred from Maven Central dates)
- [OpenAPI Generator kotlin generator docs](https://openapi-generator.tech/docs/generators/kotlin/) (MEDIUM: docs appear dated)
- Local spike, OpenAPI Generator 7.28.0 `spring` generator on Spring Boot 4.2.0: output compiled, 5 MockMvc tests passed (positive and negative bean validation), renaming an operationId broke the build as intended. Unverified by the spike: Problem Details mapping of validation errors, Spring Security, Spring Modulith with generated packages, a full-size spec (MEDIUM)
- RS Law on Fiscalization (QR code and verification articles): [paragraf.ba](https://www.paragraf.ba/propisi/republika-srpska/zakon-o-fiskalizaciji.html); RS Tax Administration verification guide (PDF, April 2024, QR image only, no URL readable): [poreskaupravars.org](https://poreskaupravars.org/wp-content/uploads/2024/04/Uputstvo-za-provjeru-fiskalnih-racuna_2024-04-16.docx-V.1.pdf); RS verification portal reference: [fiscal-requirements.com](https://www.fiscal-requirements.com/news/3053-a-guide-to-verifying-fiscal-receipts-in-republika-srpskas-new-fiscal-system-is-published) (MEDIUM-LOW: third party)
- FBiH Law on Fiscalization 9/2026 summary and dates: [Unija](https://unija.com/bs/novi-zakon-o-fiskalizaciji-fbih/), [Comarch](https://www.comarch.com/trade-and-services/data-management/legal-regulation-changes/bosnia-and-herzegovina-moves-toward-mandatory-e-invoicing-and-real-time-reporting/) (MEDIUM; neither confirms a QR on B2C receipts)
- Serbian TaxCore verification model for analogy: [fiscal-requirements.com](https://www.fiscal-requirements.com/news/1893-checking-the-fiscal-receipts-in-serbia-if-no-qr-code-is-not-available) (LOW as evidence for RS specifics)
- [Bucket4j vs Resilience4j](https://redisson.pro/blog/bucket4j-vs-resilience4j-java-rate-limiter.html) and Bucket4j JDBC discussion (MEDIUM; no PostgreSQL load benchmarks found)

<!-- GSD:stack-end -->

<!-- GSD:conventions-start source:CONVENTIONS.md -->

## Conventions

Conventions not yet established. Will populate as patterns emerge during development.
<!-- GSD:conventions-end -->

<!-- GSD:architecture-start source:ARCHITECTURE.md -->

## Architecture

Architecture not yet mapped. Follow existing patterns found in the codebase.
<!-- GSD:architecture-end -->

<!-- GSD:skills-start source:skills/ -->

## Project Skills

| Skill | Description | Path |
|-------|-------------|------|
| api-contract-sync | CROSS-STACK - the OpenAPI contract (contract/openapi.json) shared by the Spring Boot backend, the Kotlin Multiplatform mobile clients and the web SPA. Use when a change touches the contract, a DTO or error code, authentication/Keycloak clients, or when a client is generated, regenerated or consumes an endpoint. Covers contract-change flow across all stacks and the rules specific to non-browser (mobile) clients. | `.claude/skills/api-contract-sync/SKILL.md` |
| deploy-portability | CROSS-STACK / PLATFORM-NEUTRAL - how to deploy and operate the backend, web SPA and database without binding the code to one hosting platform (Railway, Vercel, Neon or other managed Postgres, Kubernetes/OpenShift, a VM). Use for any deployment, hosting, CI/CD, Dockerfile, environment variable, health check, managed database, same-origin proxy or "where do we host this" work. Defines the portability contract every target must meet and points to one adapter reference per platform. | `.claude/skills/deploy-portability/SKILL.md` |
| java-design-patterns | BACKEND ONLY - design patterns with Java examples - classic (Factory, Builder, Strategy, Observer, Decorator, Adapter) and enterprise/microservices (Saga, Outbox, CQRS). Use when user asks about patterns, designing extensible components, or distributed transaction strategies. | `.claude/skills/java-design-patterns/SKILL.md` |
| java-modern | BACKEND ONLY - Java 21+ features for Spring Boot - records, sealed classes, pattern matching, virtual threads, text blocks. Use when user asks about modern Java, Java 21 features, or when modernizing existing code. | `.claude/skills/java-modern/SKILL.md` |
| jpa-patterns | BACKEND ONLY - JPA/Hibernate patterns and common pitfalls (N+1, lazy loading, transactions, queries). Use when user has JPA performance issues, LazyInitializationException, or asks about entity relationships and fetching strategies. | `.claude/skills/jpa-patterns/SKILL.md` |
| kmp-code-quality | KOTLIN MULTIPLATFORM CLIENTS ONLY - review checklist for Kotlin / Compose Multiplatform code - correctness, coroutines, Compose recomposition, state handling, security, KMP source-set hygiene, and code smells. Use when reviewing a change in shared/, composeApp/, androidApp/ or iosApp/, or when the user says "review the mobile code". Project rules live in kmp-conventions and are referenced, not repeated. | `.claude/skills/kmp-code-quality/SKILL.md` |
| kmp-conventions | KOTLIN MULTIPLATFORM CLIENTS ONLY - conventions and mandatory rules for the Kotlin Multiplatform mobile apps (Android, iOS) with Compose Multiplatform - Gradle version catalog, module layout, Ktor client, kotlinx.serialization, coroutines/Flow, Koin, state holders, navigation, secure auth storage, expect/actual. Use for any *.kt, *.kts, libs.versions.toml, shared/, composeApp/, androidApp/ or iosApp/ work. Not for the Spring Boot backend or the web SPA. | `.claude/skills/kmp-conventions/SKILL.md` |
| kmp-testing-patterns | KOTLIN MULTIPLATFORM CLIENTS ONLY - testing patterns for shared Kotlin and Compose Multiplatform code - kotlin.test, coroutine tests, Turbine for Flow, Ktor MockEngine, fakes over mocks, Compose UI tests, positive and negative cases, which tests can run on Windows versus macOS. Use when writing or fixing tests in shared/, composeApp/ or androidApp/, or asked about KMP test coverage. | `.claude/skills/kmp-testing-patterns/SKILL.md` |
| review-triage | STACK-NEUTRAL - how to respond to code review feedback (pull request comments, reviews, inline remarks, bot or code-reviewer findings) without implementing everything blindly - verify each remark against the code, accept, partly accept or reject it with a short reason, then report point by point. Use when asked to address review comments, before changing code in response to a review. | `.claude/skills/review-triage/SKILL.md` |
| spring-boot | BACKEND ONLY - Spring Boot 4.x development (Java; not Kotlin Multiplatform clients or web SPA) - REST APIs, JPA, Security, Testing, and Cloud-native patterns. Use for building enterprise Java applications with Spring Boot. | `.claude/skills/spring-boot/SKILL.md` |
| spring-code-quality | BACKEND ONLY - review checklist for Java / Spring Boot code (not Kotlin or TypeScript; see kmp-code-quality and web-code-quality) - correctness, security, performance, Spring signals, REST semantics, and code smells; project rules are referenced from conventions, not repeated. Use when user says "review code", "check this PR", "refactor", "check API", or before merging changes. | `.claude/skills/spring-code-quality/SKILL.md` |
| spring-conventions | BACKEND ONLY - Spring Boot 4.x / Java 21+ project conventions and mandatory rules for Java or Maven code (backend module, pom.xml, *.java); not for Kotlin Multiplatform or web SPA code. Enforces No-Lombok, constructor injection, RestClient, Flyway for relational databases, Problem Details errors, and other standards; adds OpenAPI contract rules when the API is built for a UI. | `.claude/skills/spring-conventions/SKILL.md` |
| spring-logging-patterns | BACKEND ONLY - Java / Spring Boot logging best practices with SLF4J, structured logging (JSON), and MDC for request tracing. Includes AI-friendly log formats for AI coding assistant debugging. Use when user asks about logging, debugging application flow, or analyzing logs. | `.claude/skills/spring-logging-patterns/SKILL.md` |
| spring-testing-patterns | BACKEND ONLY - testing patterns for Spring Boot / Java (not Kotlin Multiplatform or web tests) - JUnit 5, Mockito, MockMvc, Testcontainers, positive and negative test cases. Use when user asks about testing, writing tests, test coverage, or test failures. | `.claude/skills/spring-testing-patterns/SKILL.md` |
| web-code-quality | WEB SPA ONLY - review checklist for TypeScript / React single-page-app code - correctness, hooks, state and data fetching, accessibility, security (XSS, token storage), performance, test quality, and smells. Use when reviewing a change in web/ or any *.ts / *.tsx, or when the user says "review the web UI". Project rules live in web-spa-conventions and are referenced, not repeated. | `.claude/skills/web-code-quality/SKILL.md` |
| web-spa-conventions | WEB SPA ONLY - conventions for the TypeScript single-page web UI (React + Vite, client and forms generated from the OpenAPI contract, OIDC login, nginx image). Use for any *.ts, *.tsx, package.json, vite config or web/ work, and when the UI consumes the backend contract. Not for the Spring Boot backend or Kotlin Multiplatform code. | `.claude/skills/web-spa-conventions/SKILL.md` |
<!-- GSD:skills-end -->

<!-- GSD:workflow-start source:GSD defaults -->

## GSD Workflow Enforcement

Before using Edit, Write, or other file-changing tools, start work through a GSD command so planning artifacts and execution context stay in sync.

Use these entry points:
- `/gsd-fast` for a trivial task inline, with no subagents and no PLAN.md
- `/gsd-quick` for small fixes, doc updates, and ad-hoc tasks
- `/gsd-debug` for investigation and bug fixing
- `/gsd-execute-phase` for planned phase work

Do not make direct repo edits outside a GSD workflow unless the user explicitly asks to bypass it.
<!-- GSD:workflow-end -->

<!-- GSD:profile-start -->

## Developer Profile

> Profile not yet configured. Run `/gsd-profile-user` to generate your developer profile.
> This section is managed by `generate-claude-profile` -- do not edit manually.
<!-- GSD:profile-end -->
