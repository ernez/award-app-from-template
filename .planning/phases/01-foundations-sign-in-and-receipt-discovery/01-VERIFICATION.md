---
phase: 01-foundations-sign-in-and-receipt-discovery
verified: 2026-12-13T17:55:00Z
status: gaps_found
score: 1/4 roadmap success criteria fully verified (SC4 as a record; SC1 and SC2 PARTIAL; SC3 FAILED as written)
covered_files:
  - .github/scripts/contract-drift.sh
  - .github/workflows/backend.yml
  - .github/workflows/contract-drift.yml
  - .github/workflows/ios.yml
  - .github/workflows/mobile.yml
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-01-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-01-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-02-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-02-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-03-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-03-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-04-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-04-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-05-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-05-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-06-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-06-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-07-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-07-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-08-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-08-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-09-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-09-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-10-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-10-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-11-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-11-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-12-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-12-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-13-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-13-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-14-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-14-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-15-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-15-SUMMARY.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-16-PLAN.md
  - .planning/phases/01-foundations-sign-in-and-receipt-discovery/01-16-SUMMARY.md
  - backend/pom.xml
  - backend/src/main/java/pl/piomin/services/myaward/identity/MeController.java
  - backend/src/main/java/pl/piomin/services/myaward/shared/SecurityConfig.java
  - backend/src/test/resources/receipt-fixtures/index.json
  - contract/openapi.json
  - deploy/keycloak/myaward-realm.json
  - docs/receipt-discovery/GO-NO-GO.md
  - docs/receipt-discovery/RECEIPT-FORMAT.md
  - shared/src/commonMain/kotlin/pl/piomin/services/myaward/shared/auth/RoleGate.kt
covered_digest: "v4:sha256:74b71b4246f94b944fd4f9d4f2b8f451f65881684b76b4a3bc6ea970f52d7557"
behavior_unverified: 4
overrides_applied: 0
gaps:
  - truth: "SC3: 30 to 50 real receipts from the pilot company are collected with decoded QR payloads and fiscal device vendor and committed as parser test fixtures, and the mobile scanner reads them from paper on a physical Android device"
    status: failed
    reason: "The corpus has 3 receipts (2 real FBiH from one shop, 1 RS TaxCore TEST-environment receipt), not 30 to 50, from no pilot company (plan 01-03 Task 2 blocked, access never arranged). The fiscal device vendor is printed on none of them, so the vendor field holds the printed POS software or the test host. No receipt was read by KScan on a physical device (NOT RUN, no phone). The corpus gate verdict computed today is INVALID (3 receipts, 3 sales; minimum 30 and 20; shortfall 27 and 17)."
    artifacts:
      - path: "backend/src/test/resources/receipt-fixtures/index.json"
        issue: "3 receipts listed, criterion asks for 30 to 50"
      - path: "docs/receipt-discovery/GO-NO-GO.md"
        issue: "Verdict INVALID; decision 'go (FBiH)' was taken by the user against the verdict and against the recommendation (collect-more)"
    missing:
      - "At least 30 receipts (at least 20 sales) from the pilot company, with copies/proformas/training/refund documents if available, ingested through docs/receipt-discovery/tools/receipt-intake.mjs, then ReceiptCorpusGateTest re-run (a NO-GO or INVALID result reopens the decision)"
      - "Scan of those receipts from paper with the Shopper scanner test screen on a physical Android device (KScan 0.10.0 on thermal paper, D-11), results logged in the manifest"
      - "OR a user-accepted override/amendment of SC3 (see 'Override suggestion' below)"
behavior_unverified_items:
  - truth: "SC1: Shopper and Customer sign in on the mobile sign-in screen (email/password or Google) with real Keycloak, see own name and role, and the wrong-role user is refused by the app"
    test: "Install the two debug APKs on a physical Android phone, sign in as shopper in the Shopper app and as customer in the Customer app, then sign in with the other role's account in each app"
    expected: "Right role: profile screen shows own name and role. Wrong role: the refusal screen, no profile, and the id_token_hint sign-out ends the Keycloak session"
    why_human: "Needs a device and a real browser round trip (Custom Tabs, PKCE, redirect scheme). Only fakes, MockEngine and the JVM OIDC spike test exercise this code; the Android Keystore token store and the redirect handling were never run"
  - truth: "SC1: Google sign-in works for web and mobile"
    test: "With GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET set in deploy/.env, start the stack and press Google on the web sign-in page and in each mobile app"
    expected: "A first Google sign-in creates a customer (mobile Customer app) or is refused for staff roles; the same-email linking case needs verified email (see KEYCLOAK-HARDENING.md)"
    why_human: "Needs a user-created Google OAuth client and a real Google account; nothing in the repo or tests calls Google"
  - truth: "SC2: CI builds and tests backend, web, Android, shared and the iOS build on macOS, and a contract change that breaks a client fails CI"
    test: "Push a throwaway branch (not master), open a PR with a trivial change under web/ and one under backend/, then a commit that renames getMe in contract/openapi.json without adapting MeController"
    expected: "Only the matching path-filtered workflows start; backend, web, mobile, images, secret-scan green; ios.yml on macos-26 green or its fix-forward recorded; after the rename, backend and contract-drift go red"
    why_human: "Nothing was ever pushed; no GitHub run exists for any of the seven workflows. Runner-image assumptions (Android SDK path, Xcode names, sdkmanager on macOS) are unverified"
  - truth: "SC2/SC1 (iOS): iOS app builds and the iOS sign-in works"
    test: "On macOS CI run ios.yml (Gradle iosSimulatorArm64Test and the two linkDebugFramework tasks); before the pilot author iosApp-customer and iosApp-shopper Xcode projects and run on a physical iPhone"
    expected: "Gradle-level iOS tests and framework links pass; later Xcode build, sign-in and scan work on a device"
    why_human: "Windows host cannot run any iOS target; no Xcode project exists (iosApp-customer/ and iosApp-shopper/ are absent from the repo), so ios.yml can only check Gradle-level tasks"
---

# Phase 1: Foundations, Sign-in and Receipt Discovery Verification Report

**Phase Goal:** Every role can sign in on the surface it will use, through web and mobile clients generated from one OpenAPI contract and built in CI, and the pilot company's real receipt format is known before any parser is designed.
**Verified:** 2026-12-13
**Status:** gaps_found (one BLOCKER: SC3 cannot be met as written; separate human_needed items listed below)
**Re-verification:** No, initial verification
**Branch/HEAD:** gsd/phase-01-foundations-sign-in-and-receipt-discovery @ 9a9b08f (working tree has only CRLF/planning noise: `.gitignore`, `check-no-secrets*.mjs` show no real diff; `.planning/*` and `docs/PILOT-READINESS.md` carry uncommitted user edits)

## Verdict in one paragraph

The engineering foundation is real and re-proven today: backend, web and shared builds and tests are green, the spec-first contract generates the Spring interfaces and both clients, the contract-breakage drill fails every stage as it should, the secret scan passes, and nothing forbidden is committed. What is NOT achieved: success criterion 3 as written (3 receipts, not 30 to 50, none from the pilot company, never scanned on a device), and everything that needs a phone, Google, GitHub or a Mac (SC1 mobile and Google halves, SC2 CI and iOS halves). SC4 holds as a record: the format is documented and the user recorded `go (FBiH)`, but that decision was taken against an INVALID gate verdict and against the recommendation, and carries six accepted risks.

## Success criteria

| # | Success criterion (ROADMAP) | Verdict | Evidence |
|---|-----------------------------|---------|----------|
| 1 | Admin/Company sign in on web, Shopper/Customer on mobile, email/password or Google; each sees own name and role; wrong-role endpoint refused | **PARTIAL** | Server and web halves verified; mobile device half, Google and iOS NOT RUN (see below) |
| 2 | Spec-first contract, generated clients, CI builds backend/web/Android/shared and iOS on macOS, breaking change fails CI, env-only config, no secret committed | **PARTIAL** | Contract, generation, drift gate and drill, env config, secret hygiene verified locally; the CI itself never ran on GitHub; iOS is Gradle-level only |
| 3 | 30 to 50 real pilot receipts as fixtures; scanner reads them from paper on a physical Android device | **FAILED as written (BLOCKER)** | 3 fixtures, 0 from the pilot company, 0 device scans; gate INVALID |
| 4 | Format documented from the samples and go/no-go recorded | **VERIFIED as a record, weak evidence base** | RECEIPT-FORMAT.md and GO-NO-GO.md exist and are tied to the corpus by a passing test; `Decision: go (FBiH)` recorded by the user on 2026-12-13 |

### SC1 detail: sign-in and roles

| Sub-claim | Status | Evidence (what I ran or read) |
|-----------|--------|-------------------------------|
| Server validates tokens and enforces roles per route prefix | VERIFIED | `SecurityConfig` is deny-by-default (`/api/admin|company|shopper|customer/**` need their role, everything else authenticated). `./mvnw -B clean verify` run by me today: `RoleMatrixIT` 36, `JwtValidationIT` 10, `GeneratedContractIT` 14, all green, 125 integration tests 0 failures |
| Tokens from the real Keycloak for all four roles and all three clients carry only the role the client maps; staff on the customer client get no role | VERIFIED | `RealKeycloakTokenIT` (real Keycloak 26.8.2, Testcontainers) ran in the same verify. Realm file: each client has `fullScopeAllowed=false` and scope mappings (`myaward-ui`: admin, company; `myaward-customer`: customer; `myaward-shopper`: shopper), PKCE S256, no direct grants; `validate-realm.mjs` PASS |
| `GET /api/me` returns own name and roles from the token | VERIFIED | `MeController` reads name/email/roles from the validated JWT, never from the DB row; `MeControllerTest`, `MeEndToEndIT` green |
| Admin and Company sign in on web, see own name and role; other roles see "Not available" | VERIFIED (documented run, not re-run by me) | `web/e2e` has 17 tests (`signin.spec.ts` 5, `auth-states.spec.ts` 12); 01-TESTS-web.md records 17 passed against the real Compose stack. I re-ran lint, typecheck and Vitest today: 9 files, 64 tests pass, coverage 99.18 statements |
| Web e2e proves "customer token refused" | PARTIAL | 01-TESTS-web.md gap 1: the e2e customer token has no role at all on `myaward-ui` (roles are per client), so it proves "a customer sees no profile". "Customer role refused" is covered by Vitest `RoleGuard` tests only |
| A user calling an endpoint meant for another role is refused | VERIFIED on test-only endpoints | No production endpoint exists under `/api/admin|company|shopper|customer/**`; the only production endpoint is `GET /api/me` (any authenticated role). The refusal is proven against generated test-only probe endpoints (`RoleProbeConfig`, `probe-contract.json`) in `RoleMatrixIT`. The rule is real and tested; no real cross-role endpoint exists in Phase 1 |
| Shopper and Customer sign in on mobile with real Keycloak and see own name and role | NOT VERIFIED (NOT RUN) | No Android device (`adb devices` empty, 01-10/01-11 SUMMARY). Verified only by compilation, 232 JVM tests (fakes, Ktor MockEngine, OIDC spike test), lint, both debug APKs exist |
| Mobile wrong-role refusal | VERIFIED at unit level only | `RoleGate` + `RoleGateTest`, `SessionViewModelTest`; server side independently refuses. Never exercised on a device |
| Google sign-in | NOT RUN | Realm declares the `google` IdP with `${GOOGLE_CLIENT_ID:unset}` placeholders; nothing exercises it. The user said the OAuth client is configured, unverifiable by design (`deploy/.env` hook-blocked) |
| iOS sign-in | NOT RUN | No Xcode projects; macOS only |

### SC2 detail: contract, CI, config, secrets

| Sub-claim | Status | Evidence |
|-----------|--------|----------|
| Contract is hand-written and spec-first; the roadmap text "backend generates `contract/openapi.json`" is stale | VERIFIED, WORDING DRIFT | `contract/openapi.json` is OpenAPI 3.1.0, hand-written, `GET /api/me` only. `git diff --exit-code -- contract/` after my full `clean verify` and Gradle/npm builds: exit 0 (build never rewrites it). `pom.xml` runs OpenAPI Generator 7.28.0 (`spring`, `interfaceOnly`, `useSpringBoot4`). `MeController implements MeApi` (generated). The amendment is in CONTEXT D-16 but ROADMAP SC2 and `01-CONTEXT.md` "Phase Boundary" still say backend-generated. Recommend amending ROADMAP SC2 wording |
| Web client generated from the contract | VERIFIED | `@hey-api/openapi-ts` 0.99.0, `web/src/api/generated` is git-ignored; typecheck passes against the generated output; `ProfilePage` imports generated query options |
| Kotlin client generated from the contract | VERIFIED | `shared/build.gradle.kts` `openApiGenerate` (kotlin generator, multiplatform) builds into `shared/build/generated/openapi`, git-ignored; `contract-drift.sh kotlin` passed today |
| No generated code in git | VERIFIED | `git ls-files` grep for generated/build/target/node_modules: only the hand-written `web/src/api/client.ts` |
| A contract change that breaks a client fails the gate | VERIFIED LOCALLY | `bash .github/scripts/contract-drift.sh spec untouched web kotlin`: all stages passed. `bash .github/scripts/contract-drift-drill.sh` run by me: operationId rename fails (a) backend compile (`COMPILATION ERROR`), (b) web typecheck (`TS2724 getMeOptions`), (c) Kotlin compile (`Unresolved reference`); dangling `$ref` fails (d) spec validation; drill exit 0, main working tree and `git worktree list` unchanged |
| CI builds and tests backend, web, Android, shared | NOT VERIFIED on GitHub | Seven workflows exist (`backend`, `web`, `mobile`, `ios`, `contract-drift`, `images`, `secret-scan`), `workflow-policy.mjs` reports 7 comply, 27 policy tests pass (run by me). No workflow ever ran on GitHub (no push). Local equivalents of the jobs pass (my runs below) |
| CI runs the iOS build on a macOS runner | NOT VERIFIED | `ios.yml` exists (`macos-26`) but never ran; it only runs Gradle tasks (`iosSimulatorArm64Test`, two `linkDebugFramework...`). `iosApp-customer/` and `iosApp-shopper/` do not exist, so there is no `xcodebuild`. CLAUDE.md still lists them as layout. Tracked as PILOT-READINESS item 6 |
| All configuration from environment variables | VERIFIED | Mobile build requires `OIDC_ISSUER`/`API_BASE_URL`; backend and web read env; Compose placeholders documented as local-only; `check-no-secrets` rules |
| No secret committed | VERIFIED | `node deploy/scripts/check-no-secrets.mjs`: PASS among 370 tracked files; `git ls-files` for `.env`, keystores, `google-services.json`, `.p12/.pem`: none; `git log --all` shows no `.env`, image or PDF ever added; `deploy/.env`, `docs/recepit-samples/`, `docs/receipt-standards/` are ignored and untracked (existence only checked). Node suites: `deploy/scripts` 77 pass, `.github/scripts` 27 pass |

### SC3 detail: receipt corpus and scanner

| Sub-claim | Status | Evidence |
|-----------|--------|----------|
| 30 to 50 real receipts committed as fixtures | FAILED | `index.json` lists 3 receipts. I re-ran `./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true`: fails by design; report: 3 receipts, denominator 3, qualifying 2, rate 66.7 %, Verdict INVALID, shortfalls 27 and 17 |
| From the pilot company | FAILED | Pilot access never arranged (plan 01-03 Task 2 BLOCKED). Two real FBiH receipts from one shop, one RS TaxCore TEST-environment receipt (not a purchase; the closed fixture schema cannot mark it, so it counts as a sale) |
| Decoded payloads and fiscal device vendor recorded | PARTIAL | Payloads decoded by zxing-cpp 3.2.2 offline from photos; the fiscal device vendor is printed on none, so vendor holds POS software name or test host |
| Fixture validator, gate and intake tooling | VERIFIED | `ReceiptFixtureManifestTest` 59, `CorpusStatsTest` and the gate ran inside `clean verify` (gate skipped by default: 1 skipped, the only skip); intake tool tests pass |
| No receipt image in git | VERIFIED | `git ls-files` and `git log --all` show no png/jpg/jpeg/heic/pdf; ignore rules plus the `forbidden-file` scan rule |
| Mobile scanner reads receipts from paper on a physical Android device | NOT RUN | No device. KScan 0.10.0 sits behind `QrScanner`; the Shopper scanner test screen exists and builds; `ScannerTestViewModel` unit-tested. Whether KScan reads thermal paper is UNVERIFIED and the CameraX plus ML Kit fallback (D-11) was neither needed nor decided |

This criterion cannot be met as written with the current inputs. It is not a code gap: no plan can close it. It needs the pilot company's receipts (human, offline) and a phone.

### SC4 detail: format and decision

| Sub-claim | Status | Evidence |
|-----------|--------|----------|
| Format documented from the samples | VERIFIED (thin base) | `docs/receipt-discovery/RECEIPT-FORMAT.md` (146 lines): summary, regulatory background, per-vendor sections for the two sample groups, receipt types, parser fields, what a parser and verifier must do, open questions. `results-docs.test.mjs` ties it to the corpus and gate report: 12 of 12 pass when the report is fresh (see anti-patterns) |
| Go/no-go recorded | VERIFIED | `GO-NO-GO.md`: computation, borderline judgments with the alternative rates, `Verdict: INVALID`, `Decision: go (FBiH)` "decided by the user on 2026-12-13". The doc is explicit that the user chose go against the INVALID verdict and against the recommendation (`collect-more`) and lists six accepted risks |
| No-go trigger of the criterion ("Federation receipts carry no parseable QR") | NOT MET, so no pilot change | Two of two FBiH samples decode and parse into four fields; the FBiH document rulebook (Clan 31) requires a QR on every receipt. Rests mainly on the regulation, not on a corpus |
| D-10 80 % rule evaluated on real pilot data | NOT ACHIEVED | The computed 66.7 % is on 3 receipts and is explicitly not a result about a pilot company |

Six accepted risks Phase 3 must carry as blockers or acceptance criteria (from GO-NO-GO.md, unchanged): sample size; unsigned forgeable FBiH QR (the "amount cannot be edited" guarantee needs an independent verification step not yet established); dedupe key must include device id, counter, date-time and total; refund cannot be told from a sale by the QR; regulation transition (Law on Fiscalization of Transactions, Sl. novine FBiH 9/2026, receipt-format regulation not supplied); KScan on paper not run and the RS format undecided.

**Roadmap gating note:** ROADMAP says Phase 3 "must not be planned until the corpus and the go/no-go decision exist". The decision exists; the corpus (30 to 50) does not. Only a user-accepted override or amendment makes Phase 3 planning formally unblocked. That is the user's call, not this verifier's.

## Test and build evidence (run by me on 2026-12-13, Windows)

| Stack | Command | Result |
|-------|---------|--------|
| Backend | `cd backend && ./mvnw -B clean verify` (no other Maven running) | BUILD SUCCESS, 2 min 53 s. Surefire 134 run, 0 failures, 0 errors, 1 skipped (`ReceiptCorpusGateTest`, opt-in). Failsafe 125 run, 0 failures, 0 skipped. JaCoCo "All coverage checks have been met" (80 % gate). Real PostgreSQL 18 and Keycloak 26.8.2 Testcontainers; no H2. The intermittent "Not a managed type AppUser" flake did not appear |
| Backend gate | `./mvnw -B test -Dtest=ReceiptCorpusGateTest -Dreceipt.corpus.gate=true` | Fails by design: INVALID, 3 receipts, 66.7 % |
| Web | `npm run lint`, `typecheck`, `test:coverage` | lint clean, tsc clean, 9 files / 64 tests pass, 99.18 / 95.83 / 100 / 99.16 coverage (gate 70). Playwright e2e NOT re-run by me (needs the Compose stack); 17 passed per 01-TESTS-web.md |
| Shared (KMP) | `./gradlew :shared:cleanJvmTest :shared:jvmTest :shared:koverVerify --no-build-cache` | BUILD SUCCESSFUL, 232 JVM tests, 0 failures, 0 skipped; Kover line coverage 431 of 491 (87.8 %, gate 70) |
| Android | `:androidApp-customer:assembleDebug :androidApp-shopper:assembleDebug` | up to date, both debug APKs present (not cold builds) |
| Contract gate | `contract-drift.sh spec untouched web kotlin` and `contract-drift-drill.sh` | all stages passed; drill: 4 of 4 breakages caught, exit 0 |
| Repo hygiene | `check-no-secrets.mjs`, `node --test deploy/scripts/*.test.mjs`, `.github/scripts/*.test.mjs`, `workflow-policy.mjs` | PASS (370 files), 77, 27, 7 workflows comply |
| iOS | any | NOT RUN (Windows). `iosSimulatorArm64` Kotlin/Native klib compile ran during the review fixes; link and tests need macOS |
| Android device, scanner, Google, GitHub Actions | any | NOT RUN |

Test counts per stack, as claimed and as confirmed: backend 134 + 125 (confirmed), web 64 Vitest + 17 Playwright (Vitest confirmed, Playwright documented), shared 232 JVM (confirmed), Node tooling 77 + 27 + intake/results-docs tests.

## Requirements coverage

| Requirement | Plans | Status in REQUIREMENTS.md | Verifier view |
|-------------|-------|---------------------------|---------------|
| AUTH-01 sign in (email/password or Google), four roles | 01-01, 01-02, 01-05, 01-06, 01-07, 01-09, 01-10, 01-11, 01-15 | `[x]` Complete | **PARTIALLY SATISFIED. Recommend re-opening** (or splitting). Satisfied: server validation and role enforcement for all four roles against real Keycloak, web sign-in for Admin and Company with email/password. Unsatisfied and unverified: mobile sign-in for Shopper and Customer on a device (NOT RUN), Google on any surface (NOT RUN), iOS (NOT RUN). The requirement text names Google and four roles, so ticking it overstates. Suggested: untick, or keep ticked only after the human checks below pass |
| FND-01 one contract generates web and mobile clients, CI builds all (iOS on macOS CI) | 01-01, 01-06, 01-07, 01-12, 01-13 | `[x]` Complete | **PARTIALLY SATISFIED.** Generation from one contract and the break-detection gate are verified. "CI builds all of them (iOS on macOS CI)" is unproven: no GitHub run exists and no Xcode project exists. Treat as complete-pending-CI-run; the first green PR run (and the macOS job) is the missing evidence. Less clear-cut than AUTH-01, since the code is all there |
| RCPT-08 real samples collected, parser built from them (gates the parser) | 01-03, 01-08, 01-14, 01-16 | `[ ]` Pending | **NOT SATISFIED, correctly left Pending.** 3 substitute receipts, INVALID gate, device scan not run. The recorded `go (FBiH)` is a decision to proceed at risk, not a satisfied requirement |
| Orphaned requirements | | | None: REQUIREMENTS.md maps only FND-01, AUTH-01, RCPT-08 to Phase 1, and all three appear in plan frontmatter |

## Decisions D-01 .. D-16 spot check

D-01 two apps from one `shared/`: confirmed (`composeApp-customer|shopper`, `androidApp-customer|shopper`; no `iosApp-*` dirs). D-02 two mobile clients plus per-app `RoleGate`: confirmed in realm and `AppIdentity`. D-04 Google via Keycloak: IdP declared, unrun. D-05 bootstrap from env: implemented and hardened (CR-02 fix, ownership group). D-07 roles: confirmed. D-09 no images in git: confirmed. D-10 80 % rule: not evaluable. D-11 KScan behind `QrScanner`: present, device test not run. D-12 GitHub Actions: files exist, never run. D-13 coordinates: filled in CLAUDE.md. D-14 hosting undecided: respected. D-15 coverage gates 80/70/70: enforced and met (backend gate passes; Kover 87.8; web 99.18). D-16 spikes: Modulith structure test and Kotlin generator against the 3.1 contract both pass. MFA, Facebook, Apple deferred as decided.

## Anti-patterns and findings

| Severity | Finding |
|----------|---------|
| BLOCKER | SC3 as written is unmet (see gaps). |
| WARNING | `docs/receipt-discovery/tools/results-docs.test.mjs` depends on `backend/target/receipt-corpus-report.md`, which the intake tool's synthetic end-to-end test overwrites. Running the whole glob `node --test "docs/receipt-discovery/tools/*.test.mjs"` today gave 37 pass, 3 fail ("the gate report is not for the committed corpus"), because the report then pointed at a temp corpus. After re-running the gate, `results-docs.test.mjs` alone passes 12 of 12. The test is order-dependent and its failure is an artifact, not a doc inconsistency; 01-16-SUMMARY documents the coupling but also reports "39 pass, 0 fail" for the glob, which is not reproducible. Not wired into CI, so no workflow breaks |
| WARNING | ROADMAP SC2 and CONTEXT "Phase Boundary" still say "backend generates `contract/openapi.json`" although the spec is hand-written (D-16 amendment). Wording drift only |
| WARNING | CLAUDE.md layout lists `iosApp-customer/` and `iosApp-shopper/` as Xcode projects built on macOS CI; neither exists. `ios.yml` runs Gradle tasks only |
| WARNING | WR-03 of the backend review is only partly fixed: realm `verifyEmail` stays false locally, so the open-registration plus Google-linking pre-claim path exists in the local realm; a `--production` validator profile exists but nothing applies it in CI. Documented in `docs/KEYCLOAK-HARDENING.md`; must be closed when hosts are chosen |
| INFO | 18 review Info items were deliberately left untouched and remain open: backend IN-01..IN-05 (`.gitignore` self-ignore and stale IDE entries; PILOT-READINESS first line indented by four spaces, still true in the file; secret-scan allow-list gaps; Dockerfile comment claims a non-existent dependency layer; Compose images not digest-pinned and no Dependabot for `deploy/`), mobile IN-01..IN-06 (string-literal failure codes, no https check or shrinking in release builds, Android store drops the token file on any `GeneralSecurityException`, iOS Keychain delete-then-add and `!!`, no back handling plus lost permanent-denial copy on the scanner screen, parity test misses the Shopper catalog), web IN-01..IN-07 (PKCE state in localStorage, build-time authority vs runtime CSP origin, live `/realms/` proxies, silent 401 return to sign-in, `userManager` test does not assert PKCE, `ProfilePage` states lack a heading, dependency-review tests not in any script or workflow). The 3 Critical/Warning review rounds (CR-01, CR-02, WR-01..WR-08 backend; WR-01..WR-03 mobile; WR-01..WR-03 web) are fixed per the REVIEW-FIX files, which I did not re-audit line by line beyond the passing tests; several fixes are marked "requires human verification" (CR-02 bootstrap ownership logic, mobile sign-out `id_token_hint`, refresh handling, scanner permission state) |
| INFO | Backend flake "Not a managed type ... AppUser" was seen once earlier and is not reproduced in my run; CI has no retry, by design |
| INFO | Debt-marker grep (TBD, FIXME, XXX) over backend, shared, mobile modules, web, deploy, .github and receipt tools: no matches |

## Human verification required (human_needed items, not gaps)

These need a person, hardware or an external service. They are not code defects; each is listed in `behavior_unverified_items` in the frontmatter.

1. **Mobile sign-in on a physical Android phone (both apps).** Build the two debug APKs with `OIDC_ISSUER` and `API_BASE_URL` set (pointing at the host, e.g. `adb reverse tcp:8080 tcp:8080 && adb reverse tcp:8081 tcp:8081`, stack up with bootstrap enabled). Steps: sign in as shopper in the Shopper app, as customer in the Customer app (self-register through Keycloak), then the other role in each app; sign out and sign in again; kill the app and restart (session restore and the sign-out `id_token_hint`). Expected: own name and role shown; wrong role gets the refusal screen; Bosnian strings render. Record device model and Android version. This is the checklist in 01-10-SUMMARY and 01-11-SUMMARY.
2. **KScan on thermal paper (SC3 second half, D-11).** In the Shopper app open the scanner test screen on the same phone, scan each real receipt from paper (varied lighting, creased paper), record result per receipt in the manifest. Expected: payload equals the zxing-cpp decode. If it fails on thermal paper, implement the CameraX plus ML Kit fallback behind `QrScanner`.
3. **Google sign-in.** Put `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` into your own `deploy/.env`, restart Keycloak, press Google on the web and in both apps. Expected: a Google customer account is created and signs in on the Customer app; a staff email is not elevated; note the same-email linking case (needs verified email, see `docs/KEYCLOAK-HARDENING.md`).
4. **Run CI on GitHub.** Push a throwaway branch (not `master`), open a PR with one change under `web/` and one under `backend/`; then a commit renaming `getMe` in `contract/openapi.json` without adapting `MeController`. Expected: path filters start only the matching workflows; `backend`, `web`, `mobile`, `images`, `secret-scan` green; `backend` and `contract-drift` go red after the rename; `ios` on `macos-26` green or fix-forward changes recorded (Xcode selection, simulator, Kotlin/Native download, `sdkmanager`). Delete the branch afterwards.
5. **iOS.** After step 4, the iOS Gradle job covers tests and framework links. Before the pilot, author `iosApp-customer` and `iosApp-shopper`, build with `xcodebuild` on macOS CI and run sign-in and scanning on a physical iPhone (PILOT-READINESS item 6). Also decide the "Sign in with Apple" release question (item 2).
6. **Re-run the Playwright e2e** if the realm or web changed since 2026-12-12: start the Compose `app` profile with a scratch env, set `E2E_*` credentials, `npm run e2e` (expected 17 passed).

## Override suggestion for SC3 (user decision only; NOT applied)

The user already chose `go (FBiH)` on 2026-12-13 knowing the corpus was 3 receipts. If the intent is to close Phase 1 on that basis and carry the corpus and device scan as pre-Phase-3 or pre-pilot work, record it explicitly. Nothing below is in force until the user adds it:

```yaml
overrides:
  - must_have: "30 to 50 real receipts from the pilot company are collected with their decoded QR payloads and fiscal device vendor and committed as parser test fixtures, and the mobile scanner reads them from paper on a physical Android device"
    reason: "Pilot-company access not arranged; 3 substitute receipts decoded offline; user decided go (FBiH) on 2026-12-13 against an INVALID gate verdict with six accepted risks (GO-NO-GO.md). Collection of 30+ receipts (20+ sales) and the KScan device test are carried as pre-pilot and Phase 3 prerequisites, and a NO-GO or INVALID re-run reopens the decision."
    accepted_by: "<user>"
    accepted_at: "<ISO timestamp>"
```

If accepted, SC3 would read PASSED (override) and the status would drop to `human_needed` (the device, Google, CI and iOS items remain). Also suggested: amend ROADMAP SC2 to "the hand-written `contract/openapi.json` generates the backend interfaces, and the web and Kotlin clients" so the roadmap matches D-16.

## Gaps summary

One blocking gap: SC3 is not met as written (3 of 30 to 50 receipts, none from the pilot company, no device scan). It cannot be closed by planning code; it needs offline human collection and a phone, or a user-accepted amendment. Everything else the verifier could check without hardware holds and was re-run today. The remaining SC1 and SC2 shortfalls (mobile device sign-in, Google, GitHub CI, iOS) are human or external verification, listed above, and are the reason AUTH-01 should not stay ticked and FND-01 is only complete pending its first CI run.

---

_Verified: 2026-12-13_
_Verifier: Claude (gsd-verifier)_
