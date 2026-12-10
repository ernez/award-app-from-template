# Phase 1: Foundations, Sign-in and Receipt Discovery - Context

**Gathered:** 2026-12-08
**Status:** Ready for planning

<domain>
## Phase Boundary

Every role signs in on the surface it will use (Admin and Company on web; Shopper and Customer on mobile), through web and Kotlin clients generated from one backend-generated OpenAPI contract and built in CI. In parallel, 30 to 50 real pilot-company receipts are collected as parser fixtures, the mobile scanner reads them on a physical Android device, and the receipt format plus a go/no-go decision are documented. Requirements: FND-01, AUTH-01, RCPT-08. The repo is greenfield: `backend/`, `web/`, `shared/`, `deploy/`, `contract/` do not exist yet.

</domain>

<decisions>
## Implementation Decisions

### Mobile app shape
- **D-01:** Two separate mobile apps, a Customer app and a Shopper app, built from one `shared/` module (API client, auth, `QrScanner` wrapper) plus two thin app modules (e.g. `composeApp-customer`, `composeApp-shopper`, each with its own `androidApp`/`iosApp` entry). This departs from the template's single `composeApp/` layout, so the CLAUDE.md layout section must be updated in this phase. — **Reversibility:** costly — module layout, signing, store listings and CI jobs all key off it.
- **D-02:** Two public OIDC clients for mobile, `myaward-customer` and `myaward-shopper` (PKCE S256), each accepting only its own role; the web SPA uses `myaward-ui`. Each app also checks the role from the token claims and refuses a user of the wrong role; the server enforces roles regardless. — **Reversibility:** costly — client ids appear in realm file, apps and backend audience validation.
- **D-03:** Mobile screens in Phase 1 are minimal: sign-in, a profile screen showing name and role, sign-out, plus a throwaway scanner test screen (Shopper app) used to satisfy success criterion 3. No role home shells yet.

### Sign-in and bootstrap
- **D-04:** Providers in Phase 1: email/password and Google, brokered through Keycloak (system browser, no native Google SDK). Facebook and Apple are deferred. Check at release time whether Apple sign-in is required on iOS when Google is offered.
- **D-05:** The first Admin and Company users are bootstrapped by the backend on first start from environment variables (via the `IdentityAdmin` port over the Keycloak admin client). No credential is committed; the local Compose realm import carries roles, clients and no real user secrets. Phase 2 replaces this with the admin console flow.
- **D-06:** MFA for Admin and Company is deferred; recorded as a pilot-readiness item.
- **D-07:** Realm roles `admin`, `company`, `shopper`, `customer` replace the template's viewer/editor pair; update the realm file and `api-contract-sync` references (per research).

### Receipt collection and go/no-go
- **D-08:** The user arranges access to real receipts through the pilot company; Claude provides a capture checklist (fiscal device vendor, device model, receipt type: sale, copy, proforma, training, refund) and a decoding procedure. Collecting is offline work that starts on day one and gates Phase 3, not the rest of Phase 1.
- **D-09:** Fixtures committed to git are decoded QR payloads plus metadata only (vendor, device, receipt type), redacted of buyer identifiers. No receipt images in git. Raw images, if kept, live outside the repo.
- **D-10:** No-go criterion: fewer than about 80% of sampled receipts carry a QR that decodes to a structured payload with a total and a unique identifier. On no-go the pilot location or company changes (e.g. Republika Srpska) before Phase 3 is planned. The decision and format description are recorded in a Phase 1 document.
- **D-11:** Scanner: KScan 0.10.0 behind an own `QrScanner` interface in `shared/`; if it fails on thermal paper, fall back to CameraX + ML Kit without touching callers. Verified on a physical Android device; iOS reported as not run.

### CI, hosting and coordinates
- **D-12:** CI is GitHub Actions: path-filtered jobs per stack, a contract-drift job (regenerate and diff), and an iOS build on a macOS runner. A contract change that breaks any client fails CI.
- **D-13:** Project coordinates for CLAUDE.md: product `myaward` (display name "My Award"), realm `myaward`, base package `pl.piomin.services` (template default, kept), CI GitHub Actions.
- **D-14:** Deployment targets stay TBD; Phase 1 uses the local Compose stack only and CI builds images without deploying. Configuration comes only from environment variables (`deploy-portability`).
- **D-15:** Coverage thresholds: backend 80%, shared 70%, web 70%, enforced in CI from the first plan.

### Spikes
- **D-16:** The two spikes named in the roadmap (Spring Modulith on Boot 4.2; Kotlin generator against the OpenAPI 3.1 contract) are first tasks of their stack's plan, with fallbacks pre-chosen: hand-rolled outbox with `@Scheduled`; `springdoc.api-docs.version=openapi_3_0`. Also verify kmp-oidc 0.18.4 against Kotlin 2.4.21, with AppAuth as the fallback.
  - *Amended 2026-12-10 by user: contract is spec-first; the openapi_3_0 fallback becomes authoring the spec as 3.0.3.* `contract/openapi.json` is hand-written and is the source of truth; the backend generates its Spring interfaces and DTOs from it with the OpenAPI Generator Maven plugin 7.28.0 and no longer exports it from springdoc. The same amendment supersedes the wording "backend-generated" (Phase Boundary) and "Backend generates `contract/openapi.json`" (Integration Points), and D-12's drift job ("regenerate and diff") becomes: spec validation, backend compile against the generated interfaces, and client regeneration compiles. The decision itself (two spikes, pre-chosen fallbacks) stands.

### Claude's Discretion
- Exact module and package names inside the template layout, CI job naming and caching, Compose stack composition, profile screen layout, and the format of the receipt-format document.

</decisions>

<canonical_refs>
## Canonical References

**Downstream agents MUST read these before planning or implementing.**

### Project and planning
- `.planning/PROJECT.md` - core value, constraints, key decisions
- `.planning/REQUIREMENTS.md` - FND-01, AUTH-01, RCPT-08 and the mapping notes
- `.planning/ROADMAP.md` - Phase 1 goal, success criteria and notes
- `.planning/research/` - research summary behind the stack choices
- `PRODUCT.PRD` - original product description (tech sections intentionally ignored)

### Project rules and stack
- `CLAUDE.md` - monorepo layout, skill/agent routing, cross-cutting rules
- `.claude/CLAUDE.md` - recommended stack with versions, QR, OIDC and fraud design notes
- `.claude/skills/api-contract-sync/SKILL.md` - contract flow across backend, web and mobile
- `.claude/skills/deploy-portability/SKILL.md` - environment-variable-only configuration, health checks
- `.claude/skills/spring-conventions/SKILL.md`, `.claude/skills/kmp-conventions/SKILL.md`, `.claude/skills/web-spa-conventions/SKILL.md` - per-stack rules

</canonical_refs>

<code_context>
## Existing Code Insights

### Reusable Assets
- None: greenfield. Only `CLAUDE.md`, `.claude/` (agents and skills), `PRODUCT.PRD`, `README.md` and `.planning/` exist.

### Established Patterns
- Template rules apply: No-Lombok, constructor injection, Flyway, Problem Details, generated code never hand-edited, version catalog for Gradle.

### Integration Points
- `contract/openapi.json` is hand-written (spec-first, amended 2026-12-10); the backend generates interfaces and DTOs from it; web (`@hey-api/openapi-ts`) and Kotlin clients are generated from it; Keycloak realm file lives in `deploy/`.

</code_context>

<specifics>
## Specific Ideas

No specific requirements beyond the decisions above; open to standard approaches.

</specifics>

<deferred>
## Deferred Ideas

- MFA for Admin and Company (pilot-readiness item)
- Facebook and Apple sign-in
- Choosing deployment hosts (before the pilot)

</deferred>

---

*Phase: 1-Foundations, Sign-in and Receipt Discovery*
*Context gathered: 2026-12-08*
