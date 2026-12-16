---
gsd_state_version: "1.0"
current_phase: 01
current_phase_name: Foundations, Sign-in and Receipt Discovery
status: verifying
stopped_at: 01-16 paused at Task 3 decision checkpoint (go / no-go-change-pilot / collect-more), awaiting user
last_updated: "2026-12-15T22:47:15.959Z"
last_activity: 2026-12-10
last_activity_desc: Phase 01 execution started
state_head: 9312c252bda5d197e29434e9fc66591e160dad35
progress:
  total_phases: 6
  completed_phases: 0
  total_plans: 16
  completed_plans: 16
  percent: 0
---

# Project State

## Project Reference

See: .planning/PROJECT.md (updated 2026-12-08)

**Core value:** Every point awarded is tied to one real, unique fiscal receipt whose amount cannot be edited by the shopper.
**Current focus:** Phase 01 — Foundations, Sign-in and Receipt Discovery

## Current Position

Phase: 01 (Foundations, Sign-in and Receipt Discovery) — EXECUTING
Plan: 16 of 16
Status: Phase complete — ready for verification
Last activity: 2026-12-15 - Completed quick task 261215-w6d: PR #3 code-review fixes

Progress: [░░░░░░░░░░] 0%

## Performance Metrics

**Velocity:**
- Total plans completed: 0
- Average duration: -
- Total execution time: 0.0 hours

**By Phase:**

| Phase | Plans | Total | Avg/Plan |
|-------|-------|-------|----------|
| - | - | - | - |

**Recent Trend:**
- Last 5 plans: -
- Trend: -

*Updated after each plan completion*
**Per-Plan Metrics:**

| Plan | Duration | Tasks | Files |
|------|----------|-------|-------|
| Phase 01 P01 | 26 min | 3 tasks | 35 files |
| Phase 01 P02 | 25 min | 3 tasks | 17 files |
| Phase 01 P04 | interactive (checkpoint) | 2 tasks | 7 files |
| Phase 01 P05 | 35 min | 3 tasks | 14 files |
| Phase 01 P06 | 3h | 2 tasks | 33 files |
| Phase 01 P07 | about 1h | 3 tasks | 38 files |
| Phase 01 P08 | not measured | 3 tasks | 9 files |
| Phase 01 P13 | 1.5h | 3 tasks | 12 files |
| Phase 01 P09 | 70 min | 2 tasks | 28 files |
| Phase 01 P15 | 13 min | 2 tasks | 15 files |
| Phase 01 P10 | 22 min | 2 tasks | 29 files |
| Phase 01 P11 | 14 min | 2 tasks | 17 files |
| Phase 01 P12 | 80min | 3 tasks | 14 files |
| Phase 01 P03 | n/a | 1 tasks | 4 files |
| Phase 01 P14 | 6 min (tool run) | 1 tasks | 9 files |
| Phase 01 P16 | n/a (paused at decision checkpoint) | 2 tasks | 4 files |

## Accumulated Context

### Decisions

Decisions are logged in PROJECT.md Key Decisions table.
Recent decisions affecting current work:

- [Roadmap]: Six vertical MVP phases; fraud review (Phase 4) precedes disputes and vesting (Phase 5) so reversal and vesting can act on both disputes and flags; redemption last (Phase 6).
- [Roadmap]: Credits appear as pending from Phase 3; vesting to available arrives in Phase 5.
- [Roadmap]: RCPT-08 (receipt corpus, go/no-go) sits in Phase 1 and gates Phase 3; PORT-02's system-wide review clause is delivered by FRD-05 in Phase 4.
- [Phase 01]: Shared Modulith module is OPEN: generated shared.api packages are used by identity and verify() fails otherwise
- [Phase 01]: Spec-first backend: interfaceOnly interfaces generated into target/generated-sources, springdoc test scope only for the drift test
- [Phase 01]: Validation errors map to the contract's generated FieldError.CodeEnum; ConstraintViolationException (query params), MethodArgumentNotValidException (body) and type mismatch all give Problem Details 400
- [Phase 01]: Token issuer test properties via DynamicPropertyRegistrar bean so ITs share cached contexts
- [Phase 01]: Realm file carries no secret for myaward-backend; secret set after import via set-backend-secret.mjs — An unset ${MYAWARD_BACKEND_CLIENT_SECRET} placeholder stayed literal in Keycloak 26.8.2 and authenticated (HTTP 200) in smoke-unset-secret.mjs
- [Phase 01]: Run deploy script tests with node --test "deploy/scripts/*.test.mjs" — Node 22 treats a directory argument as a module path
- [Phase 01]: 01-04: web dependency set approved with overrides cross-spawn 7.1.2 and js-yaml 4.3.3; npm audit 0 vulnerabilities; engines.node >=22.22.2 (jsdom)
- [Phase 01]: 01-05: realm backend secret set via master admin API after import in Keycloak tests (realm file has no secret)
- [Phase 01]: 01-05: commons-io managed to 2.20.0 so Testcontainers file copy works beside keycloak-admin-client; own cookie jar in KeycloakTokenClient (JDK CookieManager drops Version=1 cookies on localhost)
- [Phase 01]: 01-06: OpenAPI 3.1 contract accepted as is by OpenAPI Generator 7.28.0 (D-16 fallback not needed); explicitApi off in :shared
- [Phase 01]: Web: response validation runs inside the generated SDK (sdk plugin validator.response) and an error interceptor maps failures to ApiError kinds; server detail text is never rendered
- [Phase 01]: Web: API base URL is window.location.origin (same origin, no host literal); OIDC user store in memory, state store left at library default
- [Phase 01]: 01-08: a corpus shortfall (under 30 receipts or 20 sales) yields verdict INVALID, never GO/NO-GO; GO is decided in integer arithmetic (qualifying*100 >= 80*sampled)
- [Phase 01]: 01-13: keycloak-init one-shot service applies the backend client secret so the Compose app profile starts in one command; web CSP connect-src uses KEYCLOAK_PUBLIC_URL; images pinned as tag@digest
- [Phase 01]: [01-09] kmp-oidc 0.18.4 kept after the D-16 spike (compiles and loads on Kotlin 2.4.21 and Ktor 3.6.2 for jvm, android and ios klib); AppAuth fallback not needed
- [Phase 01]: [01-09] Bearer client reads tokens from the TokenStore on every request (cacheTokens=false); a refresh that failed only on the network keeps the session, a rejected or missing refresh token signs out
- [Phase 01]: [01-09] Android compileSdk is 37.1 (Compose Multiplatform 1.13.0 AARs require it); apps 01-10 and 01-11 need the same
- [Phase 01]: Plan 01-15: failure-screen retry calls SessionViewModel.restore() so a stored session reloads without the browser; with none stored the user lands on sign-in
- [Phase 01]: Plan 01-15: preview annotation is androidx.compose.ui.tooling.preview.Preview from org.jetbrains.compose.ui:ui-tooling-preview (components-ui-tooling-preview marks its annotation deprecated)
- [Phase 01]: KScan 0.10.0 kept behind QrScanner on a compile check only; decoder behaviour on thermal paper is UNVERIFIED pending a device test and the CameraX plus ML Kit fallback is not implemented without device evidence
- [Phase 01]: Shopper app build config (issuer, API origin) is set per variant through androidComponents.onVariants; the release provider throws when the variable is unset
- [Phase 01]: 01-11: composeApp-customer has no Compose resources of its own; Android launcher label 'My Award' in en and bs
- [Phase 01]: 01-12: Actions pinned to commit SHAs resolved by git ls-remote with annotated tags dereferenced; gradle/actions kept at v6.4.1 (v6.5.0 one day old); no CI retry wrapper on the backend job
- [Phase 01]: 01-03: pilot-company access BLOCKED (not arranged); RCPT-08 stays open; Google OAuth client reported configured by user but not verified, Google sign-in not run
- [Phase 01]: 01-14: receipt intake tool executed; human collection replaced by offline zxing-cpp decode of 3 user photos (2 FBiH, 1 RS TaxCore test); KScan/device scan NOT RUN; RCPT-08 stays open
- [Phase 01]: 01-16: gate verdict INVALID (3 receipts, 3 sales; shortfall 27 and 17); go/no-go decision PENDING user; FBiH QR unsigned text so parse-only verification cannot guarantee amount; RCPT-08 open

### Pending Todos

- Start collecting 30 to 50 real pilot receipts (decoded QR payload, fiscal device vendor) now; Phase 3 cannot be planned without them.
- Fill in CLAUDE.md project coordinates (product name, realm, CI system, deployment targets) during Phase 1.
- Decide one role-gated mobile app versus separate shopper and customer apps (research recommends one).

### Blockers/Concerns

- [Phase 1/3]: Federation of B&H receipt QR content is set by an unpublished bylaw; pilot receipts may carry no parseable QR. Research recommends an RS-based pilot unless samples prove a parseable QR. Go/no-go recorded in Phase 1.
- [Phase 3]: Offline parse and dedupe prove uniqueness, not authenticity; a forged but consistent QR passes. v1 labels receipts "parsed, unverified".
- [Phase 1]: Verify Spring Modulith on Spring Boot 4.2 and the Kotlin generator against OpenAPI 3.1.
- [Phase 5]: iOS push needs an Apple Developer account, APNs key and a physical iPhone; this Windows machine cannot build iOS.
- [Phase 6]: Redemption value model undefined (product decision). B&H data protection and points tax treatment need local counsel.
- [Project]: Auto-credit without customer pre-approval is marked "Revisit (collusion exposure)"; Phase 4 review queues are the primary control.
- Plan 01-10 device checks NOT RUN (no Android device): Shopper sign-in, role refusal and KScan decoding on thermal paper must be verified on a phone before plan 01-14 relies on KScan; checklist is in 01-10-SUMMARY.md

### Quick Tasks Completed

| # | Description | Date | Commit | Directory |
|---|-------------|------|--------|-----------|
| 261215-w6d | Apply the 7 PR #3 code-review fixes (CI filters and tooling workflow, session sign-out, iOS Keychain, AppUser email/subject, web image OIDC args, realm production check, .gitignore) | 2026-12-15 | 9312c25 | [261215-w6d-apply-pr-3-code-review-fixes-ci-path-fil](./quick/261215-w6d-apply-pr-3-code-review-fixes-ci-path-fil/) |

## Deferred Items

Items acknowledged and deferred at milestone close, most recent first:

| Category | Item | Status | Deferred At | Milestone |
|----------|------|--------|-------------|-----------|
| *(none)* | | | | |

## Session Continuity

Last session: 2026-12-13T15:04:38.115Z
Stopped at: 01-16 paused at Task 3 decision checkpoint (go / no-go-change-pilot / collect-more), awaiting user
Resume file: .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-16-SUMMARY.md
