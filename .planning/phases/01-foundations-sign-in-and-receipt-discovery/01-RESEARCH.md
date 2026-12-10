# Phase 1: Foundations, Sign-in and Receipt Discovery - Research

**Researched:** 2026-12-08
**Domain:** Greenfield monorepo bootstrap: Spring Boot 4.2 resource server + Keycloak 26.8 realm, OpenAPI contract with generated TypeScript and Kotlin clients, React and KMP sign-in shells, GitHub Actions CI (incl. macOS iOS job), and an offline receipt-discovery workstream.
**Confidence:** MEDIUM-HIGH (backend, Keycloak, both client generators: executed in local spikes this session; KMP mobile stack and the receipt format itself: not executed or not knowable from here)

## Spec-first amendment (2026-12-10, user decision)

The research below was written when the contract was code-first. It is kept as written; read it with these corrections, which win wherever they conflict with the text:

- `contract/openapi.json` is hand-written and is the source of truth. The backend no longer exports it from springdoc. Everything below that says springdoc generates or exports the contract (the Standard Stack row, the architecture diagram, Pattern 1 `springdoc` keys and the `/v3/api-docs` permit, Pattern 4 "Export", the project structure's `OpenApiConfig` and `ContractExportTest`, the Contract-drift CI step, "Wave 0 Gaps") is superseded.
- Backend: the OpenAPI Generator Maven plugin 7.28.0 (generator `spring`, `interfaceOnly=true`, `skipDefaultInterface=true`, `openApiNullable=false`, `useBeanValidation=true`, `useSpringBoot4=true`, `useJackson3=true`, `useTags=true`, `documentationProvider=none`, `annotationLibrary=none`, plugin parameter `generateSupportingFiles=false`) generates the `XxxApi` interfaces and DTOs into `target/generated-sources`, never committed; controllers implement them. springdoc 3.2.1 remains only as a test-scope dependency for an optional runtime drift test. A local spike by the user compiled this on Boot 4.2.0 and passed five MockMvc tests; plan 01-01 verifies the gaps the spike left open (Problem Details for validation errors, Spring Security with generated interfaces, Spring Modulith with generated packages, a full-size spec with PagedModel and Reference, the `generateSupportingFiles` placement, the package names).
- The D-16 fallback `springdoc.api-docs.version=openapi_3_0` no longer exists; the fallback is authoring the spec as OpenAPI 3.0.3. Pitfall 5 below is addressed by the spec author controlling nullability by hand (optional fields are simply not required, never typed nullable).
- CI drift gate (D-12): spec validation, backend compile against the generated interfaces and conformance tests, then web and Kotlin client regeneration compiles. There is no regenerate-and-diff of the contract.
- Unchanged: the client side (`@hey-api/openapi-ts`, OpenAPI Generator `kotlin` `multiplatform`), the spike results for Keycloak, Modulith and the web and Kotlin generators, and every non-contract finding.

<user_constraints>
## User Constraints (from CONTEXT.md)

### Locked Decisions

**Mobile app shape**
- **D-01:** Two separate mobile apps, a Customer app and a Shopper app, built from one `shared/` module (API client, auth, `QrScanner` wrapper) plus two thin app modules (e.g. `composeApp-customer`, `composeApp-shopper`, each with its own `androidApp`/`iosApp` entry). This departs from the template's single `composeApp/` layout, so the CLAUDE.md layout section must be updated in this phase. — **Reversibility:** costly — module layout, signing, store listings and CI jobs all key off it.
- **D-02:** Two public OIDC clients for mobile, `myaward-customer` and `myaward-shopper` (PKCE S256), each accepting only its own role; the web SPA uses `myaward-ui`. Each app also checks the role from the token claims and refuses a user of the wrong role; the server enforces roles regardless. — **Reversibility:** costly — client ids appear in realm file, apps and backend audience validation.
- **D-03:** Mobile screens in Phase 1 are minimal: sign-in, a profile screen showing name and role, sign-out, plus a throwaway scanner test screen (Shopper app) used to satisfy success criterion 3. No role home shells yet.

**Sign-in and bootstrap**
- **D-04:** Providers in Phase 1: email/password and Google, brokered through Keycloak (system browser, no native Google SDK). Facebook and Apple are deferred. Check at release time whether Apple sign-in is required on iOS when Google is offered.
- **D-05:** The first Admin and Company users are bootstrapped by the backend on first start from environment variables (via the `IdentityAdmin` port over the Keycloak admin client). No credential is committed; the local Compose realm import carries roles, clients and no real user secrets. Phase 2 replaces this with the admin console flow.
- **D-06:** MFA for Admin and Company is deferred; recorded as a pilot-readiness item.
- **D-07:** Realm roles `admin`, `company`, `shopper`, `customer` replace the template's viewer/editor pair; update the realm file and `api-contract-sync` references (per research).

**Receipt collection and go/no-go**
- **D-08:** The user arranges access to real receipts through the pilot company; Claude provides a capture checklist (fiscal device vendor, device model, receipt type: sale, copy, proforma, training, refund) and a decoding procedure. Collecting is offline work that starts on day one and gates Phase 3, not the rest of Phase 1.
- **D-09:** Fixtures committed to git are decoded QR payloads plus metadata only (vendor, device, receipt type), redacted of buyer identifiers. No receipt images in git. Raw images, if kept, live outside the repo.
- **D-10:** No-go criterion: fewer than about 80% of sampled receipts carry a QR that decodes to a structured payload with a total and a unique identifier. On no-go the pilot location or company changes (e.g. Republika Srpska) before Phase 3 is planned. The decision and format description are recorded in a Phase 1 document.
- **D-11:** Scanner: KScan 0.10.0 behind an own `QrScanner` interface in `shared/`; if it fails on thermal paper, fall back to CameraX + ML Kit without touching callers. Verified on a physical Android device; iOS reported as not run.

**CI, hosting and coordinates**
- **D-12:** CI is GitHub Actions: path-filtered jobs per stack, a contract-drift job (regenerate and diff), and an iOS build on a macOS runner. A contract change that breaks any client fails CI.
- **D-13:** Project coordinates for CLAUDE.md: product `myaward` (display name "My Award"), realm `myaward`, base package `pl.piomin.services` (template default, kept), CI GitHub Actions.
- **D-14:** Deployment targets stay TBD; Phase 1 uses the local Compose stack only and CI builds images without deploying. Configuration comes only from environment variables (`deploy-portability`).
- **D-15:** Coverage thresholds: backend 80%, shared 70%, web 70%, enforced in CI from the first plan.

**Spikes**
- **D-16:** The two spikes named in the roadmap (Spring Modulith on Boot 4.2; Kotlin generator against the OpenAPI 3.1 contract) are first tasks of their stack's plan, with fallbacks pre-chosen: hand-rolled outbox with `@Scheduled`; `springdoc.api-docs.version=openapi_3_0`. Also verify kmp-oidc 0.18.4 against Kotlin 2.4.21, with AppAuth as the fallback.

### Claude's Discretion
Exact module and package names inside the template layout, CI job naming and caching, Compose stack composition, profile screen layout, and the format of the receipt-format document.

### Deferred Ideas (OUT OF SCOPE)
- MFA for Admin and Company (pilot-readiness item)
- Facebook and Apple sign-in
- Choosing deployment hosts (before the pilot)
</user_constraints>

<phase_requirements>
## Phase Requirements

| ID | Description | Research Support |
|----|-------------|------------------|
| AUTH-01 | User can sign in (email/password or Google) with one of four roles: Admin, Company, Shopper, Customer | Keycloak realm design verified by running Keycloak 26.8.2 (roles, scope-mapped clients, default role, audience mapper, Google IdP placeholder); Spring resource server role gating verified end to end (401/200/403); web `oidc-client-ts` + `react-oidc-context`; mobile `kmp-oidc` (UNVERIFIED on Kotlin 2.4.21, spike required) |
| FND-01 | One OpenAPI contract generates web and mobile clients, and CI builds all of them (iOS on macOS CI) | springdoc 3.2.1 emits OpenAPI 3.1.0 and the contract-export test works; `@hey-api/openapi-ts` 0.99.0 and OpenAPI Generator 7.28.0 (`kotlin`, `multiplatform`) both generated clients from 3.1 output; generated Kotlin compiled with Kotlin 2.4.21 + Ktor 3.6.2 (JVM target); CI design with contract-drift job and macOS runner |
| RCPT-08 | Real receipt samples from the pilot company are collected and the parser is built from them (gates the parser; Federation QR format is unpublished) | Capture checklist, fixture schema, decoding procedure via the Shopper scanner test screen, go/no-go measurement, validation test for fixtures; the format itself is LOW confidence and unknowable until samples exist |
</phase_requirements>

## Project Constraints (from CLAUDE.md)

Extracted from `./CLAUDE.md` and `./.claude/CLAUDE.md` (treat as locked):

- GSD owns `.planning/`; do not hand-edit it. Plans split along stack boundaries; **a task never edits two stacks**, except the one that regenerates a client from the contract. Contract-changing tasks come before the client tasks that consume them. Each task lists the files it touches.
- Backend skills: `spring-conventions` always. No Lombok, constructor injection, `RestClient`, Flyway (Hibernate `ddl-auto: validate`), Problem Details errors (`spring.mvc.problemdetails.enabled`), Java records for DTOs, `@ConfigurationProperties`, Jackson 3 (`tools.jackson`, inject `JsonMapper`), Boot 4 starter names, virtual threads, graceful shutdown, `/actuator/health/**` permitted, Testcontainers with `@ServiceConnection`, both positive and negative tests, semantic versioning from `1.0.0`, README updated per version.
- KMP: `kmp-conventions` always. Version catalog only (`gradle/libs.versions.toml`), no dynamic versions; Ktor + kotlinx.serialization; Koin; ViewModel state holders; tokens only in platform secure storage via a `TokenStore`; Authorization Code + PKCE through the system browser; `explicitApi()` in library modules; no `!!`; sealed result types instead of exceptions at the UI boundary; release logging no-op; iOS targets only compile on macOS.
- Web: `web-spa-conventions`. TypeScript strict; generated client/types/validation from the contract (never hand-written); tokens in memory, not `localStorage`; only public `VITE_*` values in the bundle; relative `/api` base (no CORS); i18n catalog (`en`, add `bs`); ESLint + Prettier + `tsc --noEmit` in CI; `npm ci`; lockfile committed; Vitest + Testing Library, Playwright e2e against the Compose stack.
- Cross-stack: hosting is a replaceable decision; no platform names in application code; configuration only from env vars; never commit secrets; generated code never hand-edited; a contract change is complete only when backend, web and mobile build against the regenerated contract; Windows dev machine, iOS only in macOS CI; never report a skipped check as passed (iOS must be reported "not run" locally).
- `api-contract-sync` and `kmp-conventions` assume one `composeApp/` and `<realm>-viewer/-editor` roles; **this repo's CONTEXT.md decisions (D-01, D-07) win and the skill text/CLAUDE.md layout must be updated in this phase.**
- `.claude/CLAUDE.md` Technology Stack section is the project's own (MEDIUM) research; versions below were re-verified this session where marked.

## Summary

The phase is a greenfield bootstrap with three nearly independent workstreams: (1) a backend + Keycloak + contract spine, (2) web and two mobile clients generated from it, built in CI, and (3) an offline receipt-discovery workstream that is mostly human work and gates Phase 3, not the rest of Phase 1. This session executed the two roadmap spikes and most of the Keycloak design instead of leaving them as unknowns. Results: Spring Boot 4.2.0 + Spring Modulith 2.2.0 + Flyway + PostgreSQL 18 (Testcontainers) starts, `ApplicationModules.verify()` passes, springdoc 3.2.1 emits OpenAPI **3.1.0** by default and the contract-export test pattern works; `@hey-api/openapi-ts` 0.99.0 and OpenAPI Generator 7.28.0 (`kotlin`/`multiplatform`) both accept the 3.1 output, and the generated Kotlin `commonMain` compiled against Kotlin 2.4.21 + Ktor 3.6.2 + kotlinx-datetime 0.8.0. The fallbacks pre-chosen in D-16 (hand-rolled outbox, `openapi_3_0`) were **not needed** in these spikes.

The biggest non-obvious findings are in Keycloak 26.8.2. (a) The Admin REST API now rejects tokens without the `kc-admin-api` client scope (HTTP 401, log: "Expected audience not available in the token"), so the backend's service-account client needs that scope, or the D-05 bootstrap fails; the official upgrading guide confirms it. (b) Per-client role isolation (D-02) works with `fullScopeAllowed=false` plus role scope mappings, but only if `customer` is a *direct* default role added through the legacy realm field `"defaultRoles"`; a `defaultRole` composite in the realm JSON silently dropped `customer`. (c) A user created with default roles also holds `customer`; the bootstrap must strip the default role from Admin/Company/Shopper users or they could sign in on the Customer app and credit themselves later (FRD-02). All three were verified by running them.

What is not verified: kmp-oidc 0.18.4 and KScan 0.10.0 on Kotlin 2.4.21 / AGP 9.5.3 (the kmp-oidc README table stops at Kotlin 2.3.0 / Ktor 3.3), the iOS Xcode projects (cannot be authored or built on this Windows machine), Google sign-in (needs a Google Cloud OAuth client that only the user can create), and, by nature, the pilot receipt format.

**Primary recommendation:** Build contract-first in this order: backend + realm + Compose (Plan A, contains the Modulith confirmation), then CI + contract-drift (B), then web (C) and the two mobile apps (D), with the receipt-discovery workstream (E) running in parallel from day one; keep `/api/me` token-derived and put role-probe endpoints in test code, not in the contract.

## Architectural Responsibility Map

| Capability | Primary Tier | Secondary Tier | Rationale |
|------------|-------------|----------------|-----------|
| Credential check, Google brokering, token issuance | Keycloak (external IdP) | — | Apps never see passwords; system browser to Keycloak (D-04) |
| Role enforcement (authoritative) | API / Backend | — | `@PreAuthorize`/`requestMatchers` on `ROLE_<realm role>`; clients only hide UI |
| Per-app role isolation (customer vs shopper tokens) | Keycloak (scope mapping) | Mobile app claim check | Token from `myaward-customer` carries only `customer`; app refuses on mismatch |
| Profile (`/api/me`: name, roles) | API / Backend | Browser / Mobile render | Derived from validated JWT claims |
| First Admin/Company/Shopper user creation | API / Backend (`IdentityAdmin` port) | Keycloak admin API | Env-driven, idempotent, no committed secret (D-05) |
| Contract generation (`contract/openapi.json`) | API / Backend (springdoc + export test) | CI drift job | Single source of truth |
| TS client / Kotlin client generation | Web build / `shared/` Gradle build | CI | Generated from contract, never committed-and-edited |
| Token storage | Browser memory (web), platform secure store (mobile) | — | `web-spa-conventions`, `kmp-conventions` |
| QR scanning | Mobile device (KScan behind `QrScanner`) | — | Camera is a device capability; decoded raw string only |
| Receipt corpus + format decision | Human process + repo docs/fixtures | Backend test (fixture validation) | Offline; gates Phase 3 |
| CI (build/test/contract drift/iOS) | GitHub Actions | — | macOS runner only for iOS |

## Standard Stack

### Core (versions verified this session)

| Library | Version | Purpose | Verification |
|---------|---------|---------|--------------|
| Spring Boot (parent) | 4.2.0 | Backend | [VERIFIED: Maven Central metadata `<release>4.2.0</release>`; spike built and ran on it] |
| Spring Modulith (`starter-core`, `starter-test`; `starter-jpa` later) | 2.2.0 | Module verification now, event registry later | [VERIFIED: POM of `spring-modulith-core-2.2.0` depends on `spring-boot-autoconfigure` 4.2.0 and `spring-core` 7.1.0; spike: context loads, `verify()` passes] |
| springdoc-openapi-starter-webmvc-ui | 3.2.1 | Generates contract | [VERIFIED: Maven Central; spike output `"openapi" : "3.1.0"`] |
| Flyway (`spring-boot-starter-flyway` + `flyway-database-postgresql`) | 12.11.0 (BOM) | Migrations | [VERIFIED: spring-boot-dependencies-4.2.0.pom `<flyway.version>12.11.0</flyway.version>`] |
| PostgreSQL / driver | 18 (`postgres:18` image) / 42.7.14 | DB | [VERIFIED: spike ran `postgres:18` with `uuidv7()` default in a migration; BOM `<postgresql.version>42.7.14</postgresql.version>`] |
| Testcontainers (`testcontainers-postgresql`, `testcontainers-junit-jupiter`) | 2.0.5 | Real DB in tests; package `org.testcontainers.postgresql.PostgreSQLContainer` | [VERIFIED: BOM + spike] |
| Keycloak (image) | `quay.io/keycloak/keycloak:26.8.2` | OIDC | [VERIFIED: image pulled and run] |
| `org.keycloak:keycloak-admin-client` | 26.0.13 | Behind `IdentityAdmin` port (D-05) | [VERIFIED: spike created a user, removed default role, assigned `admin` against Keycloak 26.8.2; Boot 4.2 context still loads with it on the classpath] |
| Gradle / AGP / Kotlin / Compose MP | 9.9.3 / 9.5.3 / 2.4.21 / 1.13.0 | KMP build | [VERIFIED: services.gradle.org `current`; Google Maven; Maven Central; Gradle 9.9.3 + Kotlin 2.4.21 compiled the generated client] AGP and Compose not exercised end to end |
| Ktor client / kotlinx-serialization / coroutines / kotlinx-datetime | 3.6.2 / 1.11.0 / 1.11.0 / 0.8.0 | Mobile HTTP and JSON | [VERIFIED: Maven Central; generated client compiled with these] |
| OpenAPI Generator (`org.openapi.generator` Gradle plugin, CLI) | 7.28.0 | Kotlin client | [VERIFIED: Gradle plugin portal `<release>7.28.0</release>`; CLI jar run in spike. Note the Maven Central listing of `openapi-generator-gradle-plugin` stops at 7.14.0: use the plugin portal id `org.openapi.generator`] |
| Koin | 4.2.2 | DI (not 4.3.0-Beta1, which is `latest` on Central) | [VERIFIED: Central metadata shows `4.3.0-Beta1`; 4.2.2 from project STACK, not re-checked] |
| KScan (`io.github.ismai117:KScan`, package `org.ncgroup.kscan`) | 0.10.0 | `QrScanner` implementation | [CITED: Context7 /ismai117/kscan; Central metadata 0.10.0 (2026-09-19)] pre-1.0, spike required |
| kmp-oidc (`oidc-appsupport`, `oidc-ktor`) | 0.18.4 | PKCE sign-in on mobile | [CITED: Context7 /kalinjul/kotlin-multiplatform-oidc; README table lists Kotlin 2.3.0 / Ktor 3.3.+ for 0.18.+] **not verified on Kotlin 2.4.21 / Ktor 3.6.2** |
| qrose | 1.3.1 | Customer QR rendering (not needed in Phase 1) | [VERIFIED: Central] defer |

### Web (npm; versions from `npm view` this session)

| Library | Version | Notes |
|---------|---------|-------|
| react / react-dom | 19.3.1 | |
| vite / @vitejs/plugin-react | 8.4.2 / 6.3.1 | plugin-react peer `vite ^8.0.0` |
| typescript | **6.0.3** (not 7.0.2 = npm `latest`) | [VERIFIED: `typescript-eslint` 8.75.0 peer `"typescript": ">=4.8.4 <6.1.0"`] pin `~6.0.3` |
| typescript-eslint / eslint | 8.75.0 / 9.39.5 or 10.16.0 | eslint peer `^8.57 \|\| ^9 \|\| ^10` |
| @hey-api/openapi-ts | 0.99.0 (exact pin) | engines node >=22.18.0 |
| @tanstack/react-query | 5.108.7 | |
| zod | 4.6.7 | |
| oidc-client-ts / react-oidc-context | 3.5.0 / 3.3.1 | |
| react-router | 8.5.3 | engines node >=22.22.0 |
| vitest (+ `@vitest/coverage-v8`) | 5.1.2 | engines node `^22.12 \|\| ^24 \|\| >=26` |
| @playwright/test | 1.65.2 | |
| i18next / react-hook-form | 27.2.11 / 7.93.0 | react-i18next also needed (not version-checked) |

Local Node is 22.23.2, which satisfies every `engines` above. [VERIFIED: `node --version`, `npm view <pkg> engines`]. CI: use Node 22 (or 24) consistently; `.nvmrc` recommended.

### Alternatives Considered

| Instead of | Could Use | Tradeoff |
|------------|-----------|----------|
| `keycloak-admin-client` (RESTEasy + Jackson 2) | `RestClient` calls to the Keycloak admin REST API behind the same `IdentityAdmin` port | Works today (spike), so keep D-05 as written; the port keeps the swap cheap if the RESTEasy dependency causes trouble later |
| `spring-modulith-starter-jpa` in Phase 1 | `starter-core` + `starter-test` only | No events exist in Phase 1; the JPA registry needs a hand-written Flyway table (see Pitfall 6). Recommended: verify it in a throwaway test only, enable it in the phase that publishes the first event |
| OpenAPI Generator `kotlin` full client | Generated models only + thin Ktor client | Only if a future generated-API problem appears; this session's full client compiled |
| kmp-oidc | AppAuth-Android 0.11.1 + AppAuth-iOS behind `AuthClient`/`TokenStore` | Pre-chosen fallback (D-16); more glue code |
| KScan | CameraX + ML Kit (Android), AVFoundation (iOS) | Pre-chosen fallback (D-11) |

**Installation (illustrative; Boot BOM supplies versions):**
```bash
# backend/ pom.xml deps (all versions from the Boot 4.2.0 BOM except springdoc and modulith BOM import)
# spring-boot-starter-webmvc, -validation, -data-jpa, -flyway, -actuator, -security-oauth2-resource-server
# org.flywaydb:flyway-database-postgresql, org.postgresql:postgresql (runtime)
# org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1
# org.springframework.modulith:spring-modulith-starter-core (BOM 2.2.0), spring-modulith-starter-test (test)
# org.keycloak:keycloak-admin-client:26.0.13
# test: spring-boot-starter-test, -webmvc-test, -security-oauth2-resource-server-test, spring-boot-testcontainers,
#       org.testcontainers:testcontainers-postgresql, testcontainers-junit-jupiter
# web/
npm i -D --save-exact @hey-api/openapi-ts@0.99.0 typescript@6.0.3
# Generated and run in spike with plugins: @hey-api/typescript, @hey-api/sdk, @hey-api/client-fetch, @tanstack/react-query, zod
```

**Wrapper bootstrap (neither wrapper exists yet; no `gradle` on PATH):** `mvn` 3.9.10 is installed, so `mvn wrapper:wrapper` creates the Maven wrapper. For Gradle, download the 9.9.3 distribution once (done in this session under the scratchpad, not in the repo) and run `gradle wrapper --gradle-version 9.9.3`, then commit `gradlew`, `gradlew.bat`, `gradle/wrapper/*`. This is a Wave 0 task.

## Package Legitimacy Audit

`gsd-tools query package-legitimacy check` supports npm/PyPI/crates only. Maven coordinates were verified by Central metadata, a Context7 documentation hit, and by actually resolving and running them in the spikes; there is no seam verdict for them.

| Package | Registry | Age / last publish | Downloads | Source Repo | Verdict | Disposition |
|---------|----------|--------------------|-----------|-------------|---------|-------------|
| @hey-api/openapi-ts | npm | 2026-06-22 | 8.9M/wk | github.com/hey-api/hey-api | OK | Approved |
| react, react-dom | npm | 2026-10-14 | 291M/wk | facebook/react | OK | Approved |
| typescript | npm | 2026-07-08 | 480M/wk | microsoft/TypeScript | OK | Approved (pin 6.0.3) |
| zod | npm | 2026-10-12 | 477M/wk | colinhacks/zod | OK | Approved |
| oidc-client-ts, react-oidc-context | npm | 2026-03-13 | 3.9M / 1.3M per wk | github.com/authts/* | OK | Approved |
| @testing-library/react | npm | 2026-08-27 | 108M/wk | testing-library | OK | Approved |
| typescript-eslint | npm | 2026-12-07 | 128M/wk | typescript-eslint/typescript-eslint | SUS (`too-new`) | Flagged, see note |
| vite, @vitejs/plugin-react | npm | 2026-12-08 / 12-02 | 312M / 155M per wk | vitejs | SUS (`too-new`) | Flagged, see note |
| @tanstack/react-query, react-router | npm | 2026-12-08 / 11-24 | 98M / 87M per wk | TanStack / remix-run | SUS (`too-new`) | Flagged, see note |
| i18next, react-i18next, react-hook-form | npm | 2026-12-04 / 11-19 / 12-05 | 40M / 29M / 71M per wk | | SUS (`too-new`) | Flagged, see note |
| vitest, @playwright/test, eslint | npm | 2026-11-25 / 12-01 / 11-27 | 206M / 148M / 225M per wk | | SUS (`too-new`) | Flagged, see note |
| Maven: KScan, kmp-oidc, qrose, keycloak-admin-client, springdoc, Modulith | Maven Central | see Standard Stack | n/a | github.com/ismai117/KScan, kalinjul/kotlin-multiplatform-oidc, etc. | not covered by seam | KScan and kmp-oidc: pre-1.0, single-maintainer, gate behind spike tasks (D-16) |

**Packages removed due to [SLOP] verdict:** none.
**Packages flagged [SUS]:** the 12 npm packages above, all `too-new`. The reason is only that their *latest release* was published within days of today; each has tens of millions of weekly downloads and a long-standing source repo, so this is the signal for a fast release cadence, not a new or squatted package. `[ASSUMED]` that this reading is correct; to satisfy the audit rule add **one** `checkpoint:human-verify` task for the web dependency set (review of `package.json` + lockfile before the first `npm ci`), rather than twelve. None has a `postinstall` script (all `postinstall: null` in the seam output for those checked). Postinstall was not checked for the packages whose seam output was truncated to the summary; run `npm view <pkg> scripts.postinstall` for any added later.

## Architecture Patterns

### System Architecture Diagram

```
 Admin / Company user                 Shopper / Customer user
   (browser)                            (Android; iOS = CI only)
       |                                       |
  web SPA (Vite, react-oidc-context)    myaward-shopper / myaward-customer apps
  client myaward-ui                     (kmp-oidc, Ktor, generated Kotlin client)
       |  authorization code + PKCE            |  authorization code + PKCE (system browser)
       +------------------+--------------------+
                          v
                 Keycloak 26.8.2  realm myaward
          (email/password, Google IdP; roles admin|company|shopper|customer;
           per-client scope mapping; aud mapper -> myaward-api)
                          | access token (iss = public Keycloak URL)
       +------------------+--------------------+
       | Bearer                                | Bearer
       v                                       v
  backend (Spring Boot 4.2, resource server): validate sig (jwk-set-uri), iss, aud=myaward-api
       -> realm_access.roles -> ROLE_<role> -> requestMatchers / @PreAuthorize
       -> GET /api/me (name, email, roles from token)       -> 401 no/invalid token, 403 wrong role
       -> IdentityAdmin port -> Keycloak admin API (service account myaward-backend, scope kc-admin-api)
            ^ bootstrap runner (env-driven first Admin/Company/Shopper; strips default `customer`)
       -> springdoc 3.2.1 -> contract export test -> contract/openapi.json (OpenAPI 3.1.0)
                          |
          +---------------+----------------+
          v                                v
   hey-api (TS client, TanStack      OpenAPI Generator kotlin/multiplatform
   Query options, Zod) -> web/        -> shared/ build/generated (Ktor 3 client)
          |                                |
          +---------------+----------------+
                          v
        GitHub Actions: backend | web | shared+android | contract-drift | iOS (macos-26)
   Offline in parallel: pilot receipts -> Shopper scanner test screen (KScan) -> decoded payload
        -> fixtures + RECEIPT-FORMAT doc + go/no-go (gates Phase 3 planning)
```

### Recommended Project Structure

```
backend/                       # pl.piomin.services.myaward.{identity,shared,...}; db/migration; pom.xml; mvnw
  src/main/java/pl/piomin/services/myaward/
    identity/                  # MeController, MeResponse, IdentityAdmin (port), KeycloakIdentityAdmin, BootstrapRunner
    shared/                    # SecurityConfig, OpenApiConfig, ApiExceptionHandler (Problem Details)
  src/test/java/.../           # ContractExportTest, RoleMatrixTest, ModulithStructureTest, IdentityAdminIT
  src/test/resources/receipt-fixtures/   # RCPT-08 fixtures (decoded payload + metadata JSON only; no images)
web/                           # Vite + React; src/api/generated (gitignored, `npm run generate`)
shared/                        # KMP library: api (generated Kotlin client wiring), auth (AuthClient, TokenStore), scanner (QrScanner)
composeApp-customer/  composeApp-shopper/     # Compose UI libraries (thin)
androidApp-customer/  androidApp-shopper/     # com.android.application modules (AGP 9 requires app in its own module)
iosApp-customer/      iosApp-shopper/         # Xcode projects (see Open Question 3)
contract/openapi.json          # generated, committed
deploy/                        # docker-compose.yml (local stack), keycloak/myaward-realm.json
docs/receipt-discovery/        # capture checklist, decoding procedure, RECEIPT-FORMAT.md, go/no-go record
.github/workflows/             # backend.yml web.yml mobile.yml (path filters) contract-drift.yml ios.yml
gradle/libs.versions.toml, settings.gradle.kts, gradlew*, .nvmrc
```
Module and path names are discretion (CONTEXT.md). If the realm file is placed anywhere other than `deploy/base/realm.json`, update the references in `api-contract-sync` and `ui-contract.md`.

### Pattern 1: Resource server with role gating, issuer and audience validation (verified)
**What:** `jwk-set-uri` (no discovery call at startup) plus `issuer-uri` and `audiences` for validation; `realm_access.roles` mapped to `ROLE_<role>`.
**Verified in spike (E2eRoleSpike, 1 test, 0 failures):** no token 401; admin token on `/api/admin/**` 200; customer-client and shopper-client tokens on `/api/admin/**` 403; garbage token 401.
```yaml
# application.yml (verified in spike)
spring.security.oauth2.resourceserver.jwt:
  jwk-set-uri: ${JWK_SET_URI:http://localhost:8080/realms/myaward/protocol/openid-connect/certs}
  issuer-uri: ${OIDC_ISSUER:http://localhost:8080/realms/myaward}
  audiences: myaward-api
server.port: ${PORT:8081}   # Keycloak holds 8080 locally; platform-injected PORT still wins (deploy-portability rule 3 / ui-contract 8081)
springdoc: { default-produces-media-type: application/json, writer-with-default-pretty-printer: true, writer-with-order-by-keys: true }
```
```java
// SecurityConfig (verified in spike; same shape as ui-contract.md section 7, roles renamed)
http.authorizeHttpRequests(a -> a
        .requestMatchers("/actuator/health/**", "/actuator/info", "/v3/api-docs/**").permitAll()
        .requestMatchers("/api/admin/**").hasRole("admin")
        .anyRequest().authenticated())
    .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(realmRoles())))
    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS)).csrf(c -> c.disable());
```
`@SecurityScheme(name="bearer", type=HTTP, scheme="bearer", bearerFormat="JWT")` and an `OpenAPI` bean with `.servers(List.of(new Server().url("/")))` and `Info.version(buildProperties.getVersion())` gave a stable contract (spike output has `"servers":[{"url":"/"}]`, `"info":{"version":"1.0.0"}`). The `spring-boot-maven-plugin` `build-info` goal is required for `BuildProperties`.

### Pattern 2: Keycloak realm file (verified by importing into 26.8.2)
Key shapes (full file is a Wave task; this is the verified skeleton, hosts and secrets absent):
```json
{
  "realm": "myaward", "enabled": true, "sslRequired": "external",
  "registrationAllowed": true, "registrationEmailAsUsername": true, "loginWithEmailAllowed": true,
  "resetPasswordAllowed": true, "accessTokenLifespan": 300,
  "internationalizationEnabled": true, "supportedLocales": ["en","bs"], "defaultLocale": "en",
  "roles": { "realm": [ {"name":"admin"}, {"name":"company"}, {"name":"shopper"}, {"name":"customer"} ] },
  "defaultRoles": ["customer"],
  "scopeMappings": [
    {"client":"myaward-customer","roles":["customer"]},
    {"client":"myaward-shopper","roles":["shopper"]},
    {"client":"myaward-ui","roles":["admin","company"]} ],
  "clientScopeMappings": { "realm-management": [ {"client":"myaward-backend",
      "roles":["manage-users","view-users","query-users","view-realm"]} ] },
  "clients": [
    { "clientId":"myaward-ui","publicClient":true,"standardFlowEnabled":true,"directAccessGrantsEnabled":false,
      "fullScopeAllowed":false,"attributes":{"pkce.code.challenge.method":"S256"},
      "redirectUris":["http://localhost:5173/*"],"webOrigins":["+"],
      "protocolMappers":[{"name":"api-audience","protocol":"openid-connect","protocolMapper":"oidc-audience-mapper",
        "config":{"included.custom.audience":"myaward-api","access.token.claim":"true","id.token.claim":"false"}}] },
    { "clientId":"myaward-customer", "...same shape...": "fullScopeAllowed=false, redirectUris=[\"pl.piomin.services.myaward.customer://oauth/callback\"]" },
    { "clientId":"myaward-shopper",  "...same shape...": "redirectUris=[\"pl.piomin.services.myaward.shopper://oauth/callback\"]" },
    { "clientId":"myaward-backend","publicClient":false,"serviceAccountsEnabled":true,"standardFlowEnabled":false,
      "directAccessGrantsEnabled":false,"fullScopeAllowed":false,
      "defaultClientScopes":["basic","roles","kc-admin-api"],
      "secret":"${MYAWARD_BACKEND_CLIENT_SECRET:change-me-local-only}" }
  ],
  "users":[{"username":"service-account-myaward-backend","enabled":true,"serviceAccountClientId":"myaward-backend",
            "clientRoles":{"realm-management":["manage-users","view-users","query-users","view-realm"]}}],
  "identityProviders":[{"alias":"google","providerId":"google","enabled":true,"trustEmail":false,
     "config":{"clientId":"${GOOGLE_CLIENT_ID:unset}","clientSecret":"${GOOGLE_CLIENT_SECRET:unset}",
               "defaultScope":"openid email profile","syncMode":"IMPORT"}}]
}
```
Verified facts from running this: `${VAR:default}` placeholders resolve at import (Google `clientId` became `unset`, backend secret became the default); roles/scope mapping/audience as in the test matrix below; `docker run ... start-dev --import-realm` with the file mounted at `/opt/keycloak/data/import/realm.json` imports in about 20 s (health on management port 9000 with `KC_HEALTH_ENABLED=true`). **The `myaward-ui` redirect URIs also need the Compose-served origin if the web app is served elsewhere; the redirect `://` form for the mobile schemes was imported but the browser redirect itself was not exercised.** The `${...:default}` secret default must be local-only; production sets the env var (rule: no secret in repo; the default is a documented non-secret dev value).

Token matrix observed (direct-grant against the spike realm, `aud` was `myaward-api` in every case):

| User holds | Client used | `realm_access.roles` in token |
|-----------|-------------|-------------------------------|
| `shopper` | `myaward-shopper` | `["shopper"]` |
| `shopper` | `myaward-customer` | absent |
| default `customer` only | `myaward-customer` | `["customer"]` |
| default `customer` only | `myaward-shopper` | absent |
| `admin` | `myaward-ui` | `admin` (backend returned 200 on `/api/admin/ping`) |

### Pattern 3: `IdentityAdmin` port and bootstrap (verified with the real client)
Port: `ensureUser(email, displayName, initialPassword, Set<Role>)`, idempotent on email. Adapter flow that passed in the spike: `KeycloakBuilder.builder().serverUrl(..).realm("myaward").clientId("myaward-backend").clientSecret(..).grantType("client_credentials")`, `users.create(rep)` with a non-temporary credential, remove the `default-roles-myaward` realm mapping, add the target realm role; effective roles were exactly `[admin]`. Env names are discretion; for example `MYAWARD_BOOTSTRAP_ADMIN_EMAIL/_PASSWORD`, same for COMPANY and SHOPPER, plus `KEYCLOAK_ADMIN_URL`, `KEYCLOAK_REALM`, `KEYCLOAK_ADMIN_CLIENT_ID`, `KEYCLOAK_ADMIN_CLIENT_SECRET`. Skip silently when the variables are unset; never log the password. The bootstrap should accept a **Shopper** too: success criterion 1 needs a Shopper user to sign in and D-05 names only Admin and Company (see Open Question 1).

### Pattern 4: Contract export and generation
- **Export:** the `ui-contract.md` pattern works unchanged on Boot 4.2/springdoc 3.2.1: a `@SpringBootTest(RANDOM_PORT)` test fetches `/v3/api-docs`, writes `contract.file` (`../contract/openapi.json` via Surefire `systemPropertyVariables`), then asserts. The spike used the JDK `HttpClient`; the repo skills use `RestTestClient`, whose import/annotation names were not re-verified in Boot 4.2 (look them up before writing the test).
- **TypeScript:** `openapi-ts.config.ts` with `input: '../contract/openapi.json'`, `output: 'src/api/generated'`, `plugins: ['@hey-api/typescript','@hey-api/sdk','@hey-api/client-fetch','@tanstack/react-query','zod']`. Spike output (no extra runtime package needed; the client is generated into `client/` and `core/`): `sdk.gen.ts`, `types.gen.ts`, `zod.gen.ts`, `@tanstack/react-query.gen.ts` exposing `queryOptions` factories (`getMeOptions()` used with `useQuery`, not `useGetMe` hooks). Generated into a gitignored directory, produced by `npm run generate` in `prebuild`/`pretest`.
- **Kotlin:** Gradle plugin `org.openapi.generator` 7.28.0 task `openApiGenerate` with `generatorName=kotlin`, `library=multiplatform`, `dateLibrary=kotlinx-datetime`, `packageName=...`, `omitGradleWrapper=true`, output to `shared/.../build/generated/openapi`, `commonMain` source dir wired to the task output; generate only `apis`, `models`, `supportingFiles` source files (ignore generated `build.gradle.kts`, `settings.gradle.kts` and `src/test` stubs, which target Ktor-iOS-engine and JS and are not usable). Verified: 3.1 input with `type: ["string","null"]` accepted; generated `ApiClient` has a constructor taking a prebuilt `HttpClient`, so inject the `HttpClient` that carries kmp-oidc's `oidcBearer` plugin and a Problem Details validator. Non-required properties become nullable with `= null`. Pitfall: the generator docs page still says "Ktor 1.6.7"; that string is stale, the 7.28.0 template emits Ktor 3.5.1 / Kotlin 2.4.0 pins (overridden by our own build) and compiled with Ktor 3.6.2.

### Pattern 5: Web sign-in
`react-oidc-context` `AuthProvider` with `authority: import.meta.env.VITE_OIDC_AUTHORITY`, `client_id: 'myaward-ui'`, `redirect_uri: window.location.origin`, and **the required `onSigninCallback` that strips `code`/`state` from the URL** [CITED: Context7 /authts/react-oidc-context]. Tokens in memory: pass `userStore: new WebStorageStateStore({ store: new InMemoryWebStorage() })` (the docs show the `localStorage` variant; the in-memory variant follows `web-spa-conventions` and means a page reload re-runs the redirect and relies on the Keycloak SSO cookie, `[ASSUMED]` behaviour, test it). A route guard reads `auth.user?.profile` plus roles from `realm_access.roles` of the decoded access token; if the role is neither `admin` nor `company`, show a "not available for your role" page and offer sign-out. Name and role display come from `GET /api/me` through the generated client (server view), not from the token alone.

### Pattern 6: Mobile (KMP) structure and sign-in
- Catalog `gradle/libs.versions.toml` with every version; **AGP 9 requires** KMP library modules to use `com.android.kotlin.multiplatform.library` and the Android application in its own module [CITED: `.claude/CLAUDE.md` stack table, citing JetBrains "Update your projects for AGP 9"; not re-fetched this session]. D-01 yields: `:shared` (api, auth, scanner), `:composeApp-customer`, `:composeApp-shopper` (Compose UI, `explicitApi()`), `:androidApp-customer`, `:androidApp-shopper`, plus two `iosApp-*` Xcode projects. Give each `applicationId` and OIDC redirect scheme `pl.piomin.services.myaward.customer` / `.shopper` (`[ASSUMED]`, matches the realm file above; the Android manifest placeholder `oidcRedirectScheme` is how kmp-oidc declares it [CITED: Context7 kalinjul docs]; iOS needs no scheme declaration [CITED same]).
- Interfaces in `shared`: `AuthClient`, `TokenStore` (secure storage; kmp-oidc ships `AndroidSettingsTokenStore` backed by encrypted DataStore on API 23+ [CITED: Context7]), `QrScanner` (wraps KScan `ScannerView(codeTypes = listOf(BarcodeFormat.FORMAT_QR_CODE)) { result -> ... }` with `BarcodeResult.OnSuccess/OnFailed` [CITED: Context7 /ismai117/kscan]; Android camera permission must be granted before showing the view, iOS needs `NSCameraUsageDescription`).
- Role check: after sign-in decode `realm_access.roles` from the access token (JWT payload decode only, no trust decision) and refuse the wrong role, then call `GET /api/me`; server remains authoritative (D-02).
- Local sign-in against `http://localhost:8080` from a **physical device** works without changing the issuer if the device uses `adb reverse tcp:8080 tcp:8080` (and `tcp:8081` for the API), so the token `iss` equals the one the web app and backend see (`api-contract-sync`: issuer must be identical). `[ASSUMED]`: needs a debug `network_security_config` that permits cleartext to `localhost`, because Android blocks cleartext by default for targetSdk 28+.

### Pattern 7: CI layout (GitHub Actions)
Separate workflows with native `paths:` filters (no third-party path-filter action): `backend.yml` (`backend/**`, `contract/**`), `web.yml` (`web/**`, `contract/**`), `mobile.yml` (`shared/**`, `composeApp-*/**`, `androidApp-*/**`, `gradle/**`, `contract/**`), `contract-drift.yml` (always on backend/contract changes: `mvn -B verify` then `git diff --exit-code contract/`, then regenerate both clients and compile/test them: this is what makes "a contract change that breaks a client fails CI" true), `ios.yml` on `macos-26`. Action majors current per GitHub API on 2026-12-08: `actions/checkout` v7.0.1, `actions/setup-java` v6.3.0, `actions/setup-node` v7.2.0, `gradle/actions` v6.4.1, `actions/upload-artifact` v7.0.2, `actions/cache` v6.1.0 [VERIFIED: api.github.com releases/latest]. Pin by commit SHA in the workflow (`[ASSUMED]` good practice, not required by the project docs). Runner: `macos-26` is the current Apple Silicon label [CITED: GitHub changelog 2026-02-26 "macOS 26 is now generally available"]; select Xcode explicitly and check which versions the image ships (not verified). Ubuntu runners have Docker, which Testcontainers needs. A required-status-check caveat: a path-filtered workflow that never runs leaves a required check pending; either do not mark them required or add an always-running aggregate job.
JDK in CI: Temurin 21 everywhere (template floor; `java.version` 21), local JDK is 25 and was verified to build with `--release`-style 21 target (spike pom `java.version` 21 on JDK 25). Coverage: JaCoCo 0.8.16 (Maven Central latest; plugin version not managed by this check) with a `check` rule at 0.80 for backend; Vitest `@vitest/coverage-v8` thresholds 70 for web; Kover (`org.jetbrains.kotlinx.kover` 0.9.11, plugin portal) for `shared` at 70, measuring the JVM/Android host test target only (iOS is not measurable). Kover compatibility with Kotlin 2.4.21 and AGP 9 is `[ASSUMED]`; fall back to JaCoCo on the JVM target if it fails. Enforce from the first plan (D-15), which means the first plan must already contain enough real tests to clear 70/80%: size the first code surface accordingly (minimal code, fully tested).

### Anti-Patterns to Avoid
- **`defaultRole` composites in the realm JSON** to grant `customer`: silently dropped on import (verified). Use `"defaultRoles": ["customer"]`.
- **Putting a `default-roles-myaward` entry in `roles.realm`:** import renamed it to `default-roles-myaward-1` and users got a different default role (observed). Do not declare it.
- **Relying on `issuer-uri` alone:** triggers an OIDC discovery request at decoder creation; use `jwk-set-uri` + `issuer-uri` (as the skill advises), cluster-internal key URL, public issuer value.
- **Token-only role isolation without audience:** always add the `myaward-api` audience mapper and `spring.security...jwt.audiences`.
- **A role-probe endpoint in the contract:** each one becomes generated client surface in three clients; keep probes in test code.
- **Committing generated clients** (they drift; CI regenerates).

## Don't Hand-Roll

| Problem | Don't Build | Use Instead | Why |
|---------|-------------|-------------|-----|
| PKCE flow, token refresh (web) | Own OAuth code | `oidc-client-ts` + `react-oidc-context` | Security-critical |
| PKCE, token storage, bearer refresh (mobile) | Custom tabs / ASWebAuthenticationSession glue | kmp-oidc (fallback AppAuth) | Same; behind `AuthClient` |
| JWT validation | Manual signature/claim code | Spring Security resource server (`jwk-set-uri`, `issuer-uri`, `audiences`) | Verified working |
| Keycloak user provisioning | Raw HTTP in controllers | `IdentityAdmin` port + `keycloak-admin-client` | Verified; swappable |
| Client code, types, validation | Hand-written endpoint types | hey-api / OpenAPI Generator | Project rule |
| QR decoding | Own decoder | KScan (zxing-cpp / AVFoundation) behind `QrScanner` | Fallback ML Kit |
| Problem Details mapping | Ad-hoc error JSON | Spring `ProblemDetail` + `ApiExceptionHandler` from `ui-contract.md` section 3 | Fixed code vocabulary |
| Schema/contract drift detection | Manual review | CI regenerate-and-diff | D-12 |
| Realm secrets | Literal values in realm JSON | `${ENV:default}` placeholders | Verified |

**Key insight:** every piece in this phase is plumbing that already exists as a verified library; the work is wiring, naming and test coverage, and the risk is version interplay, not algorithms.

## Common Pitfalls

### Pitfall 1: Keycloak 26.8.2 Admin API returns 401 for the backend service account
**What goes wrong:** `IdentityAdmin` calls fail with 401; Keycloak debug log: "Failed to verify identity token: Expected audience not available in the token".
**Why:** 26.8.2 requires admin tokens to carry the `kc-admin-api` client scope; the official upgrading guide: "If you use your own clients and service accounts to obtain tokens for the Admin REST API, you must assign the `kc-admin-api` client scope to those clients (as a default or optional scope)" [CITED: keycloak.org/docs/26.8.2/upgrading]. Reproduced: 401 without it.
**Avoid:** `defaultClientScopes: ["basic","roles","kc-admin-api"]` on `myaward-backend`. If you also set `fullScopeAllowed=false`, add `clientScopeMappings` for the `realm-management` roles, else the call returns **403** (also reproduced).
**Warning signs:** 401 vs 403 from the admin API tells you which of the two is missing.

### Pitfall 2: Default role composite and the staff-gets-customer leak
**What goes wrong:** (a) `customer` is not granted to self-registered users, because `defaultRole` composites are not imported; (b) the opposite leak: staff users created through the admin API inherit `customer` and could sign in on the Customer app (collusion path for FRD-02 later).
**Avoid:** realm JSON `"defaultRoles": ["customer"]` (verified); in `IdentityAdmin.ensureUser` remove the `default-roles-myaward` mapping for staff and test that effective roles equal exactly the requested set (verified approach). Test both directions.

### Pitfall 3: Role isolation needs `fullScopeAllowed=false` and scope mappings, and still lets the user authenticate
A shopper-only user can still *sign in* through the customer client; the token simply carries no role (403 on role-gated calls). D-02's "each accepting only its own role" is therefore enforced by token content plus the app check, not by a Keycloak login denial. A true login denial needs a per-client browser flow with a "Condition - user role" + "Deny access" step (not tested; Phase 2+ hardening). Record this so the UAT expects "signed in, then refused by the app".

### Pitfall 4: Issuer mismatch across web, device and API
Keycloak builds `iss` from the host the client used. Emulator `10.0.2.2`, LAN IPs and `localhost` all differ. Use `adb reverse` so the device also uses `localhost:8080` (Pattern 6) or set one stable hostname for the Compose stack; keep `issuer-uri` a single env value (`OIDC_ISSUER`). Never relax issuer validation to make a device work.

### Pitfall 5: OpenAPI 3.1 nullable output vs Kotlin generator
Reported cases of non-null Kotlin types with null defaults from 3.x specs that lack nullable markers [WebSearch, MEDIUM-LOW, springdoc PR discussion]. Not reproduced: the spike's `type: ["string","null"]` and optional fields generated `String? = null` and compiled. The risk grows when real DTOs arrive; keep the Kotlin compile in CI and switch to `springdoc.api-docs.version=openapi_3_0` if a case appears (D-16 fallback), noting that `ModelConverters.getInstance(true)` guidance in `ui-contract.md` assumes 3.1.

### Pitfall 6: Modulith JPA registry with `ddl-auto: validate`
With `spring-modulith-starter-jpa` and Hibernate `validate`, startup fails: `Schema validation: missing table [event_publication]` (reproduced). The JDBC `schema-initialization` property belongs to the JDBC starter, not JPA. Hibernate-generated DDL (via schema-generation script, captured) used `varchar(255)` for `serialized_event`, which is too small; a real Flyway migration must define it as `text`. Hence: Phase 1 depends on `starter-core`/`starter-test` only; add `starter-jpa` plus its Flyway table in the phase that publishes the first event (outbox/event registry is a Phase 5 research flag).

### Pitfall 7: Generated Kotlin build files and the iOS/JS targets
The generator's own `build.gradle.kts` declares `iosX64`, `js`, `ktor-client-ios` (deprecated engine) and a `cio` JVM engine. Do not use it; take only the `src/commonMain` sources into `:shared`, with Darwin/OkHttp engines per `kmp-conventions`.

### Pitfall 8: iOS cannot be authored or validated on this machine
An Xcode project, signing config and framework embedding cannot be built or tested on Windows. Expect several CI round-trips for the first green macOS job; report iOS sign-in, scanner and Xcode build as "not run locally". Start with Gradle-level iOS verification (`linkDebugFrameworkIosSimulatorArm64`, `iosSimulatorArm64Test` for `:shared`) and add `xcodebuild` once the project exists (Open Question 3).

### Pitfall 9: Self-registration and Google linking
`registrationAllowed: true` shows "Register" on every client's login page, including the Admin web. Result: a stranger can create a `customer` account (harmless, refused by the web app) but the page is public. Google with `trustEmail: false` and "first broker login" will try to link an existing same-email account through an email verification step that needs SMTP, which the local stack does not have; document the behaviour and keep staff accounts on a different email than any Google test account. Google OAuth requires a Google Cloud OAuth client (redirect URI `http://localhost:8080/realms/myaward/broker/google/endpoint`), a human action.

### Pitfall 10: D-15 coverage gates on a tiny first code base
80/70/70% thresholds from the first plan fail easily on glue code. Keep production code minimal in Phase 1 and test every branch (role mapping, `/api/me`, bootstrap idempotency, role guard, wrong-role refusal, scanner wrapper interface with a fake). Exclude generated code and `Application`/config classes explicitly and visibly (never lower the threshold quietly).

### Pitfall 11: Receipt discovery risks
Thermal paper QRs can be faint/small and fail to decode: record the failure itself as data. A decoded string can contain buyer identifiers (tax IDs, loyalty numbers) in some fiscal formats; redact before commit (D-09) and never commit images. Real receipts held by the pilot company may include other customers' data. `[ASSUMED]`: legal/privacy sign-off to take receipts out of the shop is a user task.

## Code Examples

### Contract-drift CI step (shape)
```yaml
- run: ./mvnw -B verify          # in backend/, writes ../contract/openapi.json via -Dcontract.file
- run: git diff --exit-code -- contract/    # committed contract is current
- run: npm ci && npm run generate && npx tsc --noEmit && npm test   # in web/
- run: ./gradlew :shared:jvmTest            # regenerates + compiles the Kotlin client
```

### Fixture file shape for RCPT-08 (recommended; discretion)
```json
{
  "id": "rcpt-017",
  "payloadRaw": "<decoded QR text, verbatim, redacted only of buyer identifiers>",
  "redactions": ["buyer tax id"],
  "capturedAt": "2026-12-10",
  "vendor": "<fiscal device vendor>", "deviceModel": "<model>", "softwareVersion": "<if printed>",
  "receiptType": "sale|copy|proforma|training|refund",
  "paper": "thermal", "scanner": {"decoder": "KScan 0.10.0 android", "decodedOnFirstTry": true},
  "expect": {"structured": true, "hasTotal": true, "hasUniqueId": true, "total": null, "issuerId": null}
}
```
Keep one manifest `index.json` listing every sampled receipt **including those whose QR did not decode** (needed to compute the go/no-go rate honestly).

### Go/no-go computation (documented in the decision record)
`rate = receipts where payload decoded AND is structured (parseable fields) AND yields total AND a unique identifier / sale-type receipts sampled`. Compare with the D-10 threshold ("about 80%"). Record the denominator, per-vendor breakdown, and which receipts failed and why (QR absent, undecodable, URL-only with no data, opaque token).

## State of the Art

| Old Approach | Current Approach | Impact |
|--------------|------------------|--------|
| Keycloak admin API open to any realm token with the role | 26.8.2 requires `kc-admin-api` scope | Realm file must grant it to the backend client |
| springdoc 2 default OpenAPI 3.0 | springdoc 3 default 3.1.0 (`springdoc.api-docs.version` `OPENAPI_3_1`) [CITED: Context7 springdoc] | Clients must accept 3.1 (verified for both generators) |
| Ktor 1.6.7 in generator docs | 7.28.0 template targets Ktor 3.5.1, Kotlin 2.4.0, kotlinx-datetime 0.8.0 (observed in the generated build file) | Docs are stale; generated code compiles on Ktor 3.6.2 |
| `@hey-api/client-fetch` as a separate runtime package | Client generated into the output dir (0.99.0) | One dev dependency |
| TypeScript `latest` 7.0.2 | stay on 6.0.x | typescript-eslint peer range |
| Hibernate creates Modulith tables | Flyway-owned `event_publication` | Pitfall 6 |
| Keycloak adapters | none (deprecated) | Plain OIDC clients |

**Deprecated/outdated:** `ktor-client-ios` engine (generated build file), Keycloak `full scope allowed` switch (Keycloak logs a deprecation warning; the realm above sets it to false for all clients, which is the replacement).

## Assumptions Log

| # | Claim | Section | Risk if Wrong |
|---|-------|---------|---------------|
| A1 | kmp-oidc 0.18.4 works with Kotlin 2.4.21, Ktor 3.6.2, AGP 9.5.3 (README lists Kotlin 2.3.0 / Ktor 3.3 only) | Standard Stack, Pattern 6 | Falls back to AppAuth (D-16): extra glue, a day or two |
| A2 | KScan 0.10.0 compiles with this KMP toolchain and decodes thermal-paper receipt QRs on a real device | Pattern 6, Pitfall 11 | Falls back to CameraX + ML Kit (D-11) |
| A3 | Android debug `network_security_config` for cleartext `localhost` + `adb reverse` gives an identical issuer on a physical device | Pattern 6, Pitfall 4 | Device sign-in needs a hostname/LAN-IP/HTTPS tunnel approach |
| A4 | Mobile `applicationId`/redirect scheme `pl.piomin.services.myaward.customer`/`.shopper` | Pattern 2, 6 | Rename in realm, manifests, plist |
| A5 | In-memory `userStore` (web) re-authenticates silently via the Keycloak SSO cookie on reload | Pattern 5 | UX: forced login on every reload; adjust |
| A6 | `too-new` SUS flags on high-download npm packages are release-cadence artifacts, not risk | Package Legitimacy Audit | Human verify checkpoint catches it |
| A7 | Kover 0.9.11 supports Kotlin 2.4.21 and AGP 9 KMP library modules | Pattern 7 | Use JaCoCo on JVM target |
| A8 | Pinning action versions by SHA and `macos-26` + a named Xcode are acceptable; runner Xcode versions not checked | Pattern 7 | iOS job needs adjusting on first CI run |
| A9 | Keycloak mobile redirect URI form `scheme://oauth/callback` completes a real browser round trip (only imported, not exercised) | Pattern 2 | Switch to `scheme:/oauth/callback` or app links |
| A10 | The user can obtain a Google Cloud OAuth client and real pilot receipts; legal OK to extract payloads | Environment, Pitfall 9/11 | Google sign-in and criterion 3/4 stay open; phase cannot be fully verified |
| A11 | AGP 9 constraints (`com.android.kotlin.multiplatform.library`, separate app module) as stated in `.claude/CLAUDE.md`; not re-fetched this session | Pattern 6 | Module layout rework |
| A12 | RS/FBiH receipt QR content is unknown here; any expectation about layout (e.g. a `vl` URL style) is only a hypothesis | RCPT-08 | None for planning; the samples decide |

## Open Questions

1. **Shopper user for success criterion 1.** D-05 bootstraps the first Admin and Company only, but criterion 1 requires a Shopper to sign in on mobile and Phase 2 (invites) comes later.
   - Known: the bootstrap code path is identical for any role (verified for `admin`).
   - Unclear: whether the user accepts an env-bootstrapped dev Shopper (and a self-registered Customer).
   - Recommendation: make the bootstrap role-agnostic and create one dev Shopper through it; document it as dev/UAT-only.
2. **Role-probe endpoints.** Recommend test-only controllers for the 401/403 matrix; if the user wants the "refused" behaviour demonstrable by hand, add one contract-visible probe per surface and remove it in Phase 2/3.
3. **iOS Xcode projects.** Cannot be generated or validated on Windows. Options: hand-author from the JetBrains KMP template structure and iterate on macOS CI, or Gradle-level iOS verification only in Phase 1 with Xcode projects added when a Mac is available. Roadmap criterion 2 says "runs the iOS build on a macOS runner"; confirm whether Gradle link/test tasks satisfy it.
4. **Where `docs/` lives for the receipt documents** and whether fixtures live in `backend/src/test/resources/receipt-fixtures/` (recommended, since Phase 3's parser tests consume them) versus a top-level `fixtures/`.
5. **Google sign-in prerequisites.** The user must create a Google Cloud OAuth client (web application type) with the local Keycloak broker redirect URI; supply `GOOGLE_CLIENT_ID/SECRET` via a git-ignored `.env`. Until then Google is untestable (report as not run).
6. **Keycloak verified-email handling.** Local stack has no SMTP; confirm `verifyEmail` stays off in Phase 1 (assumed) and that password reset is out of scope.

## Environment Availability

| Dependency | Required By | Available | Version | Fallback |
|------------|------------|-----------|---------|----------|
| Node / npm | web, hey-api | yes | 22.23.2 / 10.9.8 | meets all `engines` |
| JDK | backend, Gradle | yes | OpenJDK 25.0.3 (also Android Studio JBR 25.0.3) | build with `java.version` 21 / CI Temurin 21 (verified compile on 25 with target 21) |
| Maven | backend | yes | 3.9.10 (no `mvnw` yet) | `mvn wrapper:wrapper` |
| Gradle | KMP | no (not on PATH) | 9.9.3 distribution downloaded in scratch, used successfully | generate wrapper |
| Docker | Testcontainers, Compose, Keycloak | yes | Engine 29.2.1 (server running) | none needed |
| Android SDK | Android build | partial | `ANDROID_HOME` set; platforms android-36.1, 37.0; build-tools 36.0.0/36.1.0/37.0.0; **no `cmdline-tools`, emulator images not confirmed** | install via Android Studio SDK Manager |
| `adb` | physical-device test, `adb reverse` | yes | 1.0.41 (37.0.1) | **no device currently attached** (`adb devices` empty) |
| Physical Android device | success criterion 3 | not attached | | none; criterion 3 cannot close without it |
| Xcode / macOS | iOS | no (Windows) | | macOS CI only; report "not run" locally |
| `gh` CLI | PR/CI inspection | no | | use API / web |
| Python | not required | no | | |
| Git remote / GitHub repo with Actions | CI | not checked | | |

**Missing with no fallback:** physical Android device and the user's access to real receipts (human items). **Missing with fallback:** Gradle wrapper (generate), Android cmdline-tools (SDK Manager), `gh`.

## Validation Architecture

> `workflow.nyquist_validation` is `true` in `.planning/config.json` (line `"nyquist_validation": true`).

### Test Framework
| Property | Value |
|----------|-------|
| Backend | JUnit 6.1.3 (Boot-managed) + AssertJ + Spring Boot Test + Testcontainers 2.0.5 (real `postgres:18`, real Keycloak 26.8.2 container for the identity IT) |
| Web | Vitest 5.1.2 + Testing Library (jsdom) + `@vitest/coverage-v8`; Playwright 1.65.2 for e2e against the Compose stack |
| Shared KMP | `kotlin.test`, Turbine, Ktor `MockEngine` (`kmp-testing-patterns`); `:shared` needs a `jvm()` target for local runs on Windows |
| Config files | none yet (all Wave 0): `backend/pom.xml`, `web/vitest.config.ts`, `shared/build.gradle.kts` |
| Quick run | backend `./mvnw -B -q test`; web `npm test`; shared `./gradlew :shared:jvmTest` |
| Full suite | backend `./mvnw -B verify` (spec validation + generated-interface compile + integration tests + spec conformance and drift tests + JaCoCo check 80%); web `npm ci && npm run lint && npx tsc --noEmit && npm test -- --coverage && npm run build`; mobile `./gradlew :shared:jvmTest :androidApp-customer:assembleDebug :androidApp-shopper:assembleDebug` plus lint and Kover check 70%; iOS on macOS CI only |

### Phase Requirements -> Test Map
| Req ID | Behavior | Test Type | Automated Command | File Exists? |
|--------|----------|-----------|-------------------|-------------|
| AUTH-01 | No token 401; each role reaches only its endpoints; other roles 403 (matrix incl. the customer/shopper clients) | integration (Testcontainers Postgres + Keycloak, or JWT mock for the matrix and one real-Keycloak IT) | `./mvnw -B verify -Dit.test=RoleMatrixIT` | no, Wave 0 |
| AUTH-01 | Audience and issuer rejection (wrong `aud`, wrong `iss`) | integration (negative) | `./mvnw -B verify -Dit.test=JwtValidationIT` | no, Wave 0 |
| AUTH-01 | Bootstrap creates Admin/Company/Shopper once, idempotent, roles exactly requested (no `customer`), no password logged | integration vs Keycloak container | `./mvnw -B verify -Dit.test=IdentityAdminIT` | no, Wave 0 |
| AUTH-01 | `GET /api/me` returns name, email, roles from token; absent claims handled | unit/integration | `./mvnw -B test -Dtest=MeControllerTest` | no, Wave 0 |
| AUTH-01 | Web: role guard admits admin/company, refuses customer/shopper; profile shows name and role | Vitest component | `npm test -- role-guard` | no, Wave 0 |
| AUTH-01 | Mobile: wrong-role token refused; claim parsing positive/negative | `kotlin.test` | `./gradlew :shared:jvmTest --tests "*RoleGate*"` | no, Wave 0 |
| AUTH-01 | Real browser sign-in (email/password; Google) on web; real sign-in on a physical Android device | manual UAT | n/a (Google needs credentials; iOS not run) | manual |
| FND-01 | Hand-written spec is valid, `info.version` equals Maven version, no `amount`/`percentage` placeholders yet; the backend compiles against the interfaces generated from it and the runtime does not drift from it (spec-first amendment) | spec validation + generated-interface compile + conformance and drift tests | `./mvnw -B verify && git status --porcelain -- contract/` (must print nothing) | no, Wave 0 |
| FND-01 | TS client generates and typechecks from the committed contract | CLI | `npm run generate && npx tsc --noEmit` | no, Wave 0 |
| FND-01 | Kotlin client generates and compiles (JVM/Android); iOS link on macOS | Gradle | `./gradlew :shared:compileKotlinJvm` ; macOS: `:shared:linkDebugFrameworkIosSimulatorArm64` | no, Wave 0 |
| FND-01 | Config only from env: `git grep` finds no secret/host in the change; app starts with only env vars | CI grep + startup IT | `git grep -nE "(secret\|password)\s*[:=]" -- ':!*.md'` reviewed, plus readiness test | no, Wave 0 |
| FND-01 | Modulith structure verifies | unit | `./mvnw -B test -Dtest=ModulithStructureTest` | no, Wave 0 (spike code exists in scratch only) |
| RCPT-08 | Fixture manifest validates: required fields present, `receiptType` in allowed set, no image files in repo, count and decode-rate computed | unit (parameterised over `receipt-fixtures/`) | `./mvnw -B test -Dtest=ReceiptFixtureManifestTest` | no, Wave 0 |
| RCPT-08 | Scanner reads receipts from paper on a physical Android device (30-50 samples, decode success logged) | manual UAT, evidence = filled manifest | n/a | manual |
| RCPT-08 | `RECEIPT-FORMAT` document and go/no-go record exist and cite the sample count and rate | review (verifier) | n/a | manual |

Both positive and negative cases are required per behavior (project rule).

### Sampling Rate
- **Per task commit:** the quick run of the touched stack only.
- **Per wave merge:** all three stacks' full suites that exist at that point, plus contract regeneration and client compiles.
- **Phase gate:** full suite green in CI (iOS job reporting its own result), manual items recorded as run / not run.

### Wave 0 Gaps
- [ ] Wrappers: `mvnw` (`mvn wrapper:wrapper`), `gradlew` (9.9.3), `.nvmrc`
- [ ] `backend/` skeleton + `ContractSpecTest`, `ContractDriftTest` (spec-first amendment, replacing the former `ContractExportTest`), `GeneratedContractIT`, `RoleMatrixIT`, `JwtValidationIT`, `IdentityAdminIT` (Keycloak Testcontainer using `deploy/keycloak/myaward-realm.json`), `ModulithStructureTest`
- [ ] `web/` skeleton: Vitest config, coverage thresholds, ESLint/Prettier, Playwright config
- [ ] `shared/` with `jvm()` target, Kover config, test fixtures/fakes (`FakeTokenStore`, `FakeQrScanner`, Ktor `MockEngine`)
- [ ] `deploy/docker-compose.yml` (Postgres 18, Keycloak 26.8.2 with realm mounted and `KC_HEALTH_ENABLED=true`, optional backend/web)
- [ ] Receipt fixture directory + schema + manifest test
- [ ] Framework installs: none beyond the dependency declarations above

## Security Domain

`security_enforcement` is true, `security_asvs_level` 1, `security_block_on` high (config.json). The whole phase is identity, so ASVS applies broadly.

### Applicable ASVS Categories
| ASVS Category | Applies | Standard Control |
|---------------|---------|-----------------|
| V2 Authentication | yes | Keycloak (no custom credential handling); PKCE S256 on all public clients; password policy and brute-force protection from Keycloak realm settings (enable `bruteForceProtected`; `[ASSUMED]` not yet in the skeleton); MFA deferred by D-06, recorded |
| V3 Session Management | yes | Short access tokens (`accessTokenLifespan` 300 s); web tokens in memory; mobile tokens in secure storage; logout through the IdP |
| V4 Access Control | yes | Server-side `hasRole`/`@PreAuthorize`; deny by default (`anyRequest().authenticated()`); per-client scope mapping; negative tests per role |
| V5 Input Validation | yes | Bean Validation on every DTO; Problem Details; `@Valid` |
| V6 Cryptography | yes | JWT verification by Spring/Nimbus against JWKS; no custom crypto; HTTPS in any non-local deployment (`sslRequired: external`) |
| V8/V10 Data protection, logging | yes | Never log tokens, passwords or raw receipt payloads in release; bootstrap passwords from env only |
| V14 Configuration | yes | No secret in repo; `${ENV:default}` defaults must be non-secret dev values; `/actuator` limited to `health,info`; CORS off |

### Known Threat Patterns for this stack
| Pattern | STRIDE | Standard Mitigation |
|---------|--------|---------------------|
| Token for the wrong audience accepted | Spoofing | `aud=myaward-api` mapper + `audiences` property + test (negative) |
| Wrong-role user on the wrong app | Elevation | Scope-mapped clients + app claim check + server `hasRole` |
| Staff user also holding `customer` | Elevation (future collusion) | Strip default role in `IdentityAdmin`; test effective roles |
| Redirect URI hijack on mobile custom scheme | Spoofing | Exact redirect URIs, no wildcard; PKCE S256; app links later |
| Open redirect / wildcard redirect for web | Spoofing | Only the app origin(s), per realm file |
| Secret in realm file or bootstrap env committed | Information disclosure | Placeholders only; `.env` git-ignored; CI `git grep` check |
| Keycloak admin credentials in the backend | Elevation | Service account limited to `manage-users`, `view-users`, `query-users`, `view-realm`, `fullScopeAllowed=false`; secret from env |
| Receipt payload PII committed in fixtures | Information disclosure | Redact buyer identifiers (D-09), no images, review before commit |
| Self-registration abuse | Spoofing/DoS | Brute-force protection; no roles beyond `customer`; Phase 2 may disable registration on the admin web |
| Debug cleartext on Android leaking to production | Information disclosure | Cleartext permitted only in a debug `network_security_config`, never in `main` |

## Sources

### Primary (HIGH confidence, executed or read this session)
- Local spikes (scratchpad, reproducible): Boot 4.2.0 + Modulith 2.2.0 + springdoc 3.2.1 + Flyway + Postgres 18 + Keycloak 26.8.2 end to end; OpenAPI Generator 7.28.0 CLI against an OpenAPI 3.1 spec and a Gradle 9.9.3 / Kotlin 2.4.21 / Ktor 3.6.2 compile of the output; hey-api 0.99.0 generation; Keycloak realm import, token matrix, admin-client flow.
- Maven Central metadata for Boot, springdoc, Modulith, keycloak-admin-client, openapi-generator, Kotlin, KScan, kmp-oidc, qrose, Ktor, Koin, kotlinx-datetime, Kover, JaCoCo; Gradle plugin portal for `org.openapi.generator` and Kover; Google Maven for AGP; `services.gradle.org/versions/current`; `spring-boot-dependencies-4.2.0.pom`.
- npm registry (`npm view`) for all web package versions, `engines` and peer ranges; gsd `package-legitimacy` seam.
- Keycloak upgrading guide 26.8.2, section "Admin REST API now enforces an audience check" (keycloak.org/docs/26.8.2/upgrading/).
- Context7: /springdoc/springdoc-openapi (default `OPENAPI_3_1`), /kalinjul/kotlin-multiplatform-oidc, /ismai117/kscan, /keycloak/keycloak (env placeholders in realm import, Google IdP representation), /authts/react-oidc-context, /hey-api/hey-api, /websites/openapi-generator_tech.
- Repo files read: CONTEXT.md, REQUIREMENTS.md, ROADMAP.md, STATE.md, PROJECT.md, `.planning/config.json`, `.planning/research/{SUMMARY,PITFALLS,ARCHITECTURE}.md`, `CLAUDE.md`, `.claude/CLAUDE.md`, skills `api-contract-sync`, `deploy-portability`, `kmp-conventions`, `web-spa-conventions`, `spring-conventions`, `spring-boot/references/ui-contract.md`.

### Secondary (MEDIUM)
- kmp-oidc README compatibility table (github.com/kalinjul/kotlin-multiplatform-oidc): 0.18.+ lists Kotlin 2.3.0 / Ktor 3.3.+.
- Compose Multiplatform compatibility page (kotlinlang.org): 1.13.0 minimums Android API 21, iOS 14; no Kotlin 2.4/2.5 notes.
- GitHub changelog: macOS 26 runner generally available (github.blog/changelog/2026-02-26-...).
- GitHub API `releases/latest` for the action versions.

### Tertiary (LOW)
- WebSearch on OpenAPI Generator 3.1 limitations (scattered issue/PR text; no official matrix); RS/FBiH receipt QR searches (RS law says a QR is mandatory, paper QR carries signature elements and electronic receipts a verification hyperlink, per a 2021 draft summary; FBiH law 9/2026 in force from 2026-02-12 per secondary sources, but no bylaw specifying QR content was found). Do not plan the parser from any of this.

## Metadata

**Confidence breakdown:**
- Standard stack: HIGH for backend/web/generators (executed); MEDIUM for KMP libraries (kmp-oidc, KScan unverified on this toolchain).
- Architecture: HIGH for backend/Keycloak/contract; MEDIUM for mobile module layout (AGP 9 + two apps untested); LOW-MEDIUM for iOS CI.
- Pitfalls: HIGH for the Keycloak and Modulith findings (reproduced); MEDIUM for the rest.
- Receipt format: LOW by nature; the phase exists to close it.

**Research date:** 2026-12-08
**Valid until:** about 2026-12-22 for versions (fast-moving: Boot 4.2.x patch releases, Keycloak 26.8.x, Kotlin 2.5.x, TypeScript 7.x/typescript-eslint); the Keycloak and generator behaviour findings stay valid until those majors change.
