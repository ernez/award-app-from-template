---
phase: "01"
slug: "foundations-sign-in-and-receipt-discovery"
status: draft
nyquist_compliant: false
wave_0_complete: false
created: "2026-12-08"
---

# Phase 01 — Validation Strategy

> Per-phase validation contract for feedback sampling during execution. Source: `01-RESEARCH.md` § Validation Architecture.

> **Spec-first amendment (2026-12-10):** `contract/openapi.json` is hand-written and nothing exports it. The FND-01 rows below that used a contract export test and `git diff --exit-code contract/` are replaced by spec validation, a backend compile against the generated interfaces, spec conformance and runtime drift tests, and a check that the build left `contract/` untouched. Plan 01-01 owns these tests (`ContractSpecTest`, `ContractDriftTest`, `GeneratedContractIT`).

---

## Test Infrastructure

| Property | Value |
|----------|-------|
| **Framework** | Backend: JUnit 6.1.3 + AssertJ + Testcontainers 2.0.5 (real `postgres:18`, Keycloak 26.8.2). Web: Vitest 5.1.2 + Testing Library, Playwright 1.65.2. Shared KMP: `kotlin.test`, Turbine, Ktor `MockEngine` |
| **Config file** | none — Wave 0 installs (`backend/pom.xml`, `web/vitest.config.ts`, `shared/build.gradle.kts`) |
| **Quick run command** | backend `./mvnw -B -q test`; web `npm test`; shared `./gradlew :shared:jvmTest` |
| **Full suite command** | backend `./mvnw -B verify` (80% JaCoCo); web `npm ci && npm run lint && npx tsc --noEmit && npm test -- --coverage && npm run build`; mobile `./gradlew :shared:jvmTest :androidApp-customer:assembleDebug :androidApp-shopper:assembleDebug` + Kover 70%; iOS on macOS CI only |
| **Estimated runtime** | ~180 seconds (all stacks, quick runs ~30 s each) |

---

## Sampling Rate

- **After every task commit:** Run the quick command of the touched stack only
- **After every plan wave:** Run the full suites of all stacks that exist, plus spec validation, the backend compile against the generated interfaces, and client regeneration compiles
- **Before `/gsd-verify-work`:** Full suite green in CI (iOS job reports its own result); manual items recorded as run / not run
- **Max feedback latency:** 180 seconds

---

## Per-Task Verification Map

| Task ID | Plan | Wave | Requirement | Threat Ref | Secure Behavior | Test Type | Automated Command | File Exists | Status |
|---------|------|------|-------------|------------|-----------------|-----------|-------------------|-------------|--------|
| 01-XX-XX | — | — | AUTH-01 | wrong role / audience | no token 401; other role 403; wrong `aud`/`iss` rejected | integration | `./mvnw -B verify -Dit.test=RoleMatrixIT` and `JwtValidationIT` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | AUTH-01 | staff holding `customer` | bootstrap idempotent, exact roles, no password logged | integration | `./mvnw -B verify -Dit.test=IdentityAdminIT` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | AUTH-01 | — | `/api/me` returns name, email, roles | unit | `./mvnw -B test -Dtest=MeControllerTest` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | AUTH-01 | wrong-role app | web role guard admits admin/company, refuses others | component | `npm test -- role-guard` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | AUTH-01 | wrong-role app | mobile refuses wrong-role token; claim parsing | unit | `./gradlew :shared:jvmTest --tests "*RoleGate*"` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | FND-01 | — | hand-written spec valid, version equals Maven version, backend compiles against generated interfaces, runtime does not drift from the spec | spec validation + build + integration | `./mvnw -B validate && ./mvnw -B verify && test -z "$(git status --porcelain -- contract/)"` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | FND-01 | validation errors, role matrix on generated interfaces | bean-validation failures are Problem Details 400, never 500; role matrix holds on generated mappings; full-size spec (PagedModel, Reference) generates and round-trips | integration | `./mvnw -B verify -Dit.test=GeneratedContractIT,RoleMatrixIT` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | FND-01 | — | TS client generates and typechecks | CLI | `npm run generate && npx tsc --noEmit` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | FND-01 | — | Kotlin client generates and compiles | Gradle | `./gradlew :shared:compileKotlinJvm` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | FND-01 | secret in repo | config from env only, no secret committed | CI grep + startup IT | `git grep -nE "(secret\|password)\s*[:=]" -- ':!*.md'` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | FND-01 | — | Modulith structure verifies | unit | `./mvnw -B test -Dtest=ModulithStructureTest` | ❌ W0 | ⬜ pending |
| 01-XX-XX | — | — | RCPT-08 | PII in fixtures | fixture manifest valid, no images, rate computed | unit | `./mvnw -B test -Dtest=ReceiptFixtureManifestTest` | ❌ W0 | ⬜ pending |

*Status: ⬜ pending · ✅ green · ❌ red · ⚠️ flaky. Task IDs are filled in once plans exist.*

---

## Wave 0 Requirements

- [ ] Wrappers: `mvnw`, `gradlew` (9.9.3), `.nvmrc`
- [ ] `backend/` skeleton + `ContractSpecTest`, `ContractDriftTest`, `GeneratedContractIT`, `RoleMatrixIT`, `JwtValidationIT`, `IdentityAdminIT`, `ModulithStructureTest`
- [ ] `web/` skeleton: Vitest config, coverage thresholds, ESLint/Prettier, Playwright config
- [ ] `shared/` with `jvm()` target, Kover config, `FakeTokenStore`, `FakeQrScanner`, Ktor `MockEngine` fixtures
- [ ] `deploy/docker-compose.yml` (Postgres 18, Keycloak 26.8.2 with realm mounted)
- [ ] Receipt fixture directory + schema + `ReceiptFixtureManifestTest`

---

## Manual-Only Verifications

| Behavior | Requirement | Why Manual | Test Instructions |
|----------|-------------|------------|-------------------|
| Real browser sign-in (email/password, Google) on web | AUTH-01 | Google needs a user-created OAuth client | Sign in per role, confirm name and role shown |
| Real sign-in on a physical Android device | AUTH-01 | needs hardware; iOS not runnable on Windows | `adb reverse tcp:8080`, sign in each mobile role |
| Scanner reads 30–50 real receipts from paper | RCPT-08 | needs physical device and the user's receipts | Scan each, log decode result in the fixture manifest |
| `RECEIPT-FORMAT` doc and go/no-go record | RCPT-08 | judgment from real samples | Verifier checks it cites sample count and decode rate |

---

## Validation Sign-Off

- [ ] All tasks have `<automated>` verify or Wave 0 dependencies
- [ ] Sampling continuity: no 3 consecutive tasks without automated verify
- [ ] Wave 0 covers all MISSING references
- [ ] No watch-mode flags
- [ ] Feedback latency < 180s
- [ ] `nyquist_compliant: true` set in frontmatter

**Approval:** pending
