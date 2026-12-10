# Walking Skeleton — My Award

**Phase:** 1
**Generated:** 2026-12-08

> **Spec-first amendment (2026-12-10):** the API contract is no longer exported by the backend. `contract/openapi.json` is hand-written and is the source of truth; the backend generates its controller interfaces and DTOs from it and every client generates from it. Only the API contract row below and the capability sentence changed; every other decision stands.

## Capability Proven End-to-End

A user signs in through Keycloak on the web (Admin or Company) or in an Android app (Shopper in the Shopper app, Customer in the Customer app) and sees their own name and role, served by the Spring Boot backend through interfaces generated from a hand-written OpenAPI contract, stored in PostgreSQL, and read by clients generated from that same contract; an account whose role does not belong on that surface is refused and holds no session.

## Architectural Decisions

| Decision | Choice | Rationale |
|---|---|---|
| Backend framework | Spring Boot 4.2.0 on Java 21 (JDK 25 locally), Maven wrapper, Spring Modulith 2.2.0 `starter-core` and `starter-test` only | Template stack; Modulith verifies module boundaries from the first commit, including the generated API packages, which sit inside the open `shared` module; the JPA event registry is not needed in Phase 1 (research, spike in plan 01-01 with a hand-rolled outbox fallback per D-16) |
| Data layer | PostgreSQL 18 with Flyway; Testcontainers 2.0.5 against the real image in tests | The ledger and dedupe correctness of later phases depend on real PostgreSQL constraints; H2 is not allowed |
| Identity and roles | Keycloak 26.8.2, realm `myaward`, realm roles `admin`, `company`, `shopper`, `customer`; Google brokered by Keycloak; the backend validates JWTs as a resource server (issuer, key set, audience `myaward-api`) | One OIDC provider for every surface, replaceable by managed OIDC because nothing is Keycloak-specific in the apps (D-04, D-07) |
| Client topology | Web client `myaward-ui` (Admin, Company); two mobile clients `myaward-customer` and `myaward-shopper`; backend service client `myaward-backend`; all public clients use PKCE S256, `fullScopeAllowed=false` and an audience mapper | A token minted for the wrong surface does not carry the role that surface demands, so wrong-role refusal is enforced by the identity provider as well as by the apps (D-01, D-02) |
| User provisioning | Role-agnostic startup bootstrap from environment variables behind an `IdentityAdmin` port (Admin, Company and Shopper users); Customers self-register in Keycloak | Gives every surface a working account without a manual step; the port isolates the admin client artifact that lags the server (D-05) |
| API contract | `contract/openapi.json` is hand-written and committed (spec-first, amended 2026-12-10); the backend generates its `XxxApi` interfaces and DTOs from it with the OpenAPI Generator Maven plugin 7.28.0 (`interfaceOnly`, output never committed) and controllers implement them; the web and Kotlin clients are generated from the same file; OpenAPI 3.1.0 with authoring it as 3.0.3 as the pre-chosen fallback; springdoc stays in test scope for a runtime drift check only | One reviewed artifact for every stack; renaming an operationId or property breaks the build instead of drifting; an invalid spec or a broken client is a CI failure (D-12, D-16 as amended) |
| Web client | React 19.3.1, Vite 8.4.2, TypeScript 6.0.3, `@hey-api/openapi-ts` 0.99.0 for the client, TanStack Query hooks and Zod schemas, `oidc-client-ts` with in-memory token storage | Matches the template; TypeScript 7 is excluded until typescript-eslint supports it |
| Mobile client | Kotlin Multiplatform 2.4.21 with Compose Multiplatform 1.13.0: one `:shared` module (session, API repository, role gate, screens) and thin `composeApp-customer` / `composeApp-shopper` plus `androidApp-customer` / `androidApp-shopper` modules; Ktor 3.6.2; OpenAPI Generator 7.28.0 for the Kotlin client; kmp-oidc 0.18.4 (AppAuth fallback) | Two apps from one shared core (D-01); iOS Xcode hosts are not part of Phase 1 |
| Scanner | KScan 0.10.0 behind an own `QrScanner` interface, implemented in `composeApp-shopper`; CameraX and ML Kit as the pre-chosen fallback; a throwaway scanner test screen visible to the Shopper only | Decoder verified on a physical Android phone against real receipt paper (D-03, D-11) |
| CI | GitHub Actions, path-filtered per stack, contract-drift job, iOS Gradle link and test tasks on `macos-26`, actions pinned to commit SHAs, read-only token | Contract breakage fails the build; the iOS check is Gradle-level because no Xcode host exists yet (D-12) |
| Deployment target | Undecided; local Compose stack only, container images built in CI and never published | Hosting stays a replaceable decision, configuration only from environment variables (D-14) |
| Directory layout | Monorepo from the template: `backend/`, `web/`, `shared/`, `composeApp-*`, `androidApp-*`, `contract/`, `deploy/`, `docs/`, `.github/` | Stack boundaries decide which agent and skill owns which files |
| Coverage thresholds | Backend 80 percent (JaCoCo), shared 70 percent (Kover), web 70 percent (Vitest), enforced from the first plan | D-15 |

## Stack Touched in Phase 1

- [x] Project scaffold (framework, build, lint, test runner) — backend (plan 01-01), web (plans 01-04, 01-07), mobile (plan 01-06), CI (plan 01-12)
- [x] Routing — web profile and not-available routes (plan 01-07); backend `GET /api/me` and actuator health (plan 01-01); app root states on mobile (plans 01-09, 01-15)
- [x] Database — a real read and a real write: `app_user` is created on first sight of a token subject and read back by `GET /api/me` (plan 01-01)
- [x] UI — web sign-in, profile and role refusal; Customer and Shopper sign-in, profile and refusal screens wired to the generated clients (plans 01-07, 01-10, 01-11, 01-15)
- [x] Deployment — documented local full-stack run: Compose base stack plus the `app` profile with packaged backend and web images (plans 01-02, 01-13); no hosted environment

## Out of Scope (Deferred to Later Slices)

- Multi-factor authentication for Admin and Company (D-06; recorded as a pilot-readiness item)
- Facebook and Apple sign-in (D-04; Google only in Phase 1)
- Choosing a hosting platform, a registry, or any deployment job (D-14)
- Company onboarding, tenancy and company-scoped data (Phase 2)
- Customer QR identity tokens, the receipt parser, the receipt verifier and any points ledger (Phase 3; Phase 1 only discovers the format)
- Fraud rules, review queues, alerts, disputes, vesting and redemption (Phases 4 to 6)
- Xcode host projects for iOS and any iOS device testing (not run in Phase 1; the macOS CI job covers Gradle-level link and test tasks only)
- Push notifications and a device-token store

## Subsequent Slice Plan

Each later phase adds one vertical slice on top of this skeleton without altering its architectural decisions:

- Phase 2: an admin sets up the pilot company, which sets its reward rate and manages its own shoppers, with the server isolating every company's data
- Phase 3: a shopper turns a present customer and a real fiscal receipt into points credited exactly once, with the amount read only from the receipt (planned from `docs/receipt-discovery/RECEIPT-FORMAT.md` and the fixture corpus)
- Phase 4: out-of-policy and suspicious earns are rejected, capped or flagged, with review queues for company and admin reviewers
- Phase 5: customers are alerted to every credit, can dispute it, and points vest after a hold with nothing open on them; upheld disputes reverse points
- Phase 6: customers redeem available points, the company sees issued and redeemed totals, and customers control their own data
