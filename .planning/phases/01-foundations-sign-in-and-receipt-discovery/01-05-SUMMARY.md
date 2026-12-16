---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 05
subsystem: identity
tags: [keycloak-26.8.2, keycloak-admin-client, testcontainers, oidc-pkce, bootstrap, spring-boot-4.2]

requires:
  - phase: 01-01
    provides: "resource server (audience myaward-api, realm role converter), Role enum, app_user table, RoleProbeConfig, 80 percent gate"
  - phase: 01-02
    provides: "realm myaward with four roles, three PKCE public clients scope-mapped to one role each, service-account client myaward-backend"
provides:
  - "identity.IdentityAdmin port (ensureUser, findRoles) and its only adapter KeycloakIdentityAdmin over keycloak-admin-client 26.0.13"
  - "Env-driven, idempotent, role-agnostic BootstrapRunner creating an Admin, a Company and a Shopper user; refuses bad configuration before creating anything"
  - "Real Keycloak 26.8.2 test infrastructure: KeycloakContainerConfig (singleton container, realm import, backend secret set after import) and KeycloakTokenClient (headless authorization code flow with PKCE)"
  - "Per-client token matrix (12 rows) proving role isolation end to end against the real resource server"
affects: [01-07 web sign-in, 01-09 to 01-11 mobile sign-in, 01-13 e2e, phase 2 admin and invite flows]

actuals:
  tokens: 19900
  tasks: 3
  commits: 4
plan_head_before: fe7f61be2aad39e653a6c87b8f3d02dd40c00620
plan_head_after: 1347868b65bb1cfd8c1101ed5a5140bb7a28f577

tech-stack:
  added:
    - "org.keycloak:keycloak-admin-client 26.0.13 (pinned; brings RESTEasy 6.2.15 and Jackson 2.21 beside the Jackson 3 of Boot)"
    - "commons-io 2.20.0 managed in dependencyManagement (see deviation 1)"
  patterns:
    - "Port plus one adapter: only KeycloakIdentityAdmin imports org.keycloak in src/main; errors carry the operation and HTTP status, never a message or cause"
    - "Real-Keycloak ITs import KeycloakContainerConfig instead of PostgresContainerConfig, so tokens come from the real realm and never from TestJwtIssuer"
    - "Test credentials are generated at runtime (random per JVM or per test), never literals"

key-files:
  created:
    - backend/src/main/java/pl/piomin/services/myaward/identity/IdentityAdmin.java
    - backend/src/main/java/pl/piomin/services/myaward/identity/IdentityAdminException.java
    - backend/src/main/java/pl/piomin/services/myaward/identity/KeycloakAdminProperties.java
    - backend/src/main/java/pl/piomin/services/myaward/identity/KeycloakIdentityAdmin.java
    - backend/src/main/java/pl/piomin/services/myaward/identity/BootstrapProperties.java
    - backend/src/main/java/pl/piomin/services/myaward/identity/BootstrapRunner.java
    - backend/src/test/java/pl/piomin/services/myaward/support/KeycloakContainerConfig.java
    - backend/src/test/java/pl/piomin/services/myaward/support/KeycloakTokenClient.java
    - backend/src/test/java/pl/piomin/services/myaward/identity/IdentityAdminIT.java
    - backend/src/test/java/pl/piomin/services/myaward/identity/BootstrapRunnerTest.java
    - backend/src/test/java/pl/piomin/services/myaward/identity/BootstrapStartupIT.java
    - backend/src/test/java/pl/piomin/services/myaward/identity/RealKeycloakTokenIT.java
  modified:
    - backend/pom.xml
    - backend/src/main/resources/application.yml

key-decisions:
  - "The backend client secret in tests is set through the master admin API after the realm import (same as deploy/scripts/set-backend-secret.mjs), because the realm file carries no secret (plan 01-02 deviation); the container is not given MYAWARD_BACKEND_CLIENT_SECRET because nothing reads it"
  - "Cookies in KeycloakTokenClient are kept by a small own jar: java.net.CookieManager does not return Keycloak's Version=1 cookies for the host localhost and the login form then fails with 'Restart login cookie not found'"
  - "KeycloakIdentityAdmin finds the HTTP status through the cause chain of a ProcessingException (a wrong client secret surfaces that way) and copies neither message nor cause"
  - "commons-io is managed to 2.20.0, the version commons-compress 1.28 asks for, because resteasy-multipart-provider (admin client) pins 2.11.0 and breaks the Testcontainers file copy"
  - "BootstrapRunner and the two properties records each register their own properties with @EnableConfigurationProperties, so Application.java stays untouched"

patterns-established:
  - "Pattern: IT classes that need the real realm use @Import(KeycloakContainerConfig.class); classes with equal imports share one Spring context and one Keycloak"
  - "Pattern: assert tokens by decoding the payload (roles, aud) first and only then call the API, so a failing row says whether the realm or the resource server is wrong"

requirements-completed: [AUTH-01]

coverage:
  - id: D1
    description: "A user created through the IdentityAdmin port in a real Keycloak 26.8.2 holds exactly one role, signs in through the real authorization-code flow with PKCE, and is accepted by GET /api/me (one app_user row)"
    requirement: "AUTH-01"
    verification:
      - kind: integration
        ref: "backend/src/test/java/pl/piomin/services/myaward/identity/IdentityAdminIT.java#shopperCreatedThroughThePortSignsInAndReachesTheApi"
        status: pass
    human_judgment: false
  - id: D2
    description: "ensureUser is idempotent and exact: CREATED then UNCHANGED keeps the first password (second refused), changed roles give ROLES_RECONCILED with exactly the new set, staff never hold customer, a customer holds exactly customer"
    requirement: "AUTH-01"
    verification:
      - kind: integration
        ref: "IdentityAdminIT (9 tests: secondCallWithAnotherPassword..., changedRoleSetReconciles..., staffNeverHoldCustomer..., unknownEmailHasNoRoles, emptyRoleSet...)"
        status: pass
    human_judgment: false
  - id: D3
    description: "Bootstrap creates Admin, Company and Shopper from the environment, skips unconfigured roles, validates everything before the first call, repeats safely and leaks no password or admin secret into logs, messages or toString"
    requirement: "AUTH-01"
    verification:
      - kind: unit
        ref: "backend/src/test/java/pl/piomin/services/myaward/identity/BootstrapRunnerTest.java (14 tests, no Docker)"
        status: pass
      - kind: integration
        ref: "backend/src/test/java/pl/piomin/services/myaward/identity/BootstrapStartupIT.java (one Keycloak user per email after a second run; captured output has none of three passwords nor the backend secret)"
        status: pass
    human_judgment: false
  - id: D4
    description: "Wrong or blank admin client secret fails with IdentityAdminException (blank before any network call, wrong with status 401) and the message never contains the secret; the backend starts with no Keycloak (lazy client)"
    requirement: "AUTH-01"
    verification:
      - kind: integration
        ref: "IdentityAdminIT#blankClientSecretFails..., #wrongClientSecretFails...; the whole non-Keycloak suite starts with an empty secret"
        status: pass
    human_judgment: false
  - id: D5
    description: "Real tokens carry audience myaward-api and exactly the role the client maps (myaward-ui: admin or company, myaward-shopper: shopper, myaward-customer: customer); every other pairing signs in with no role and gets 403 on all role-gated routes; wrong password, unknown user and an unregistered redirect never yield a token"
    requirement: "AUTH-01"
    verification:
      - kind: integration
        ref: "backend/src/test/java/pl/piomin/services/myaward/identity/RealKeycloakTokenIT.java (16 tests: 12 matrix rows plus 4 negatives)"
        status: pass
    human_judgment: false
  - id: D6
    description: "Whole backend build stays green with the 80 percent gate and the contract is unchanged"
    requirement: "AUTH-01"
    verification:
      - kind: other
        ref: "cd backend && ./mvnw -B clean verify (45 Surefire + 104 Failsafe tests, All coverage checks have been met) && git diff --exit-code -- contract/"
        status: pass
    human_judgment: false

duration: ~35min
completed: 2026-12-10
status: complete
---

# Phase 1 Plan 05: Identity Admin Port, Bootstrap and Real-Token Matrix Summary

**IdentityAdmin port over keycloak-admin-client 26.0.13 with an env-driven idempotent bootstrap of an Admin, a Company and a Shopper user (default-roles composite removed so staff never hold customer), proven against a real Keycloak 26.8.2 by a 12-row per-client token matrix that runs the real authorization-code + PKCE flow into the real resource server.**

## Performance

- **Duration:** about 35 min (the start time was not captured at spawn; estimated from container log timestamps)
- **Completed:** 2026-12-10T22:20Z
- **Tasks:** 3 of 3
- **Files:** 14 paths (12 new, 2 modified: `backend/pom.xml`, `application.yml`)

## Accomplishments

- Tracer: `ensureUser` creates a shopper in a real Keycloak 26.8.2 through the port, `findRoles` returns exactly {SHOPPER}, the user signs in on `myaward-shopper` through a headless browser flow (PKCE S256, no password grant), the token has `aud` containing `myaward-api` and the resource server answers `GET /api/me` with 200, role `shopper`, and one `app_user` row.
- Exact roles: the adapter removes the realm's `default-roles-myaward` composite and any application role not requested, then adds the missing ones; results are CREATED, ROLES_RECONCILED or UNCHANGED. A re-run with a different password does not change the password (original signs in, new one refused).
- Bootstrap: one `ensureUser` per configured role with the exact single-role set and never `CUSTOMER`; email without password, password without email, password under 12 characters, email without `@` and one email for two roles (compared lower-cased) stop startup with a message naming the role; all accounts are validated before the first call, so nothing is created on a misconfiguration.
- No credential leak: `toString` of both properties records masks secrets, exceptions carry only operation and status, the runner wraps failures without cause, and `BootstrapStartupIT` captures the startup log and asserts none of three passwords nor the backend client secret appears.
- Token matrix: every one of the three public clients against every one of the four roles (12 rows). Each row decodes the token (`realm_access.roles` exactly as expected, `aud` contains `myaward-api`), calls `/api/me` (200, roles equal) and all four role probes (200 only for the mapped role, 403 otherwise). Staff on `myaward-customer` carry no role.

## Task Commits

1. **Task 1 (tracer): IdentityAdmin creates a shopper in real Keycloak, the real token reaches /api/me** - `a45b6fa` (feat, 9 paths)
2. **Task 2 RED: bootstrap rules, startup bootstrap, port edge cases (tests only, do not compile)** - `4b6cb07` (test, 3 paths)
3. **Task 2 GREEN: env-driven idempotent bootstrap** - `16ee9e1` (feat, 4 paths)
4. **Task 3: real-Keycloak token matrix** - `1347868` (test, 1 path)

Task 2 footprint over its two commits is 6 distinct paths (see deviation 3). Tracer gate: auto mode off, `human_verify_mode` end-of-phase and the tracer `<verify>` is automated only, so the verify command was re-run end to end and expansion continued.

Note on `commits: 4`: `git rev-list --count fe7f61b..HEAD` prints 6 because two commits of plan 01-04 (`95d6469`, `00edc2b`) landed on the same branch while this plan ran; the four above are this plan's own.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking] commons-io managed to 2.20.0 (Task 1)**
- **Found during:** Task 1 first run
- **Issue:** `keycloak-admin-client` pulls `resteasy-multipart-provider`, which pins `commons-io` 2.11.0 and wins over the 2.20.0 that `commons-compress` 1.28 needs. Testcontainers' `copyFileToContainer` then died in a thread with `NoClassDefFoundError: FileTimes`, the realm file was never copied and the realm lookup gave 404.
- **Fix:** `commons-io:commons-io:2.20.0` in `dependencyManagement` of `backend/pom.xml` with a comment. It also raises the transitive commons-io of the production classpath (benign, the admin client only needs it for multipart).
- **Files modified:** `backend/pom.xml`
- **Commit:** a45b6fa

**2. [Rule 1 - Bug / realm contract change from plan 01-02] Backend client secret set after import, not by import substitution (Task 1)**
- **Found during:** orchestrator note and plan 01-02 summary
- **Issue:** the plan text assumes the secret comes from the realm file (`MYAWARD_BACKEND_CLIENT_SECRET` env on the container). The realm file now carries no secret (an unset placeholder authenticated, T-01-08).
- **Fix:** `KeycloakContainerConfig.setBackendSecret()` logs in to the master realm with the per-JVM random bootstrap admin and updates `myaward-backend` through the admin API, the same steps as `deploy/scripts/set-backend-secret.mjs`. The container is not given `MYAWARD_BACKEND_CLIENT_SECRET` (nothing would read it). Intent kept: env-supplied (here random per JVM), never committed, wrong and blank secrets both fail (tested).
- **Files modified:** `KeycloakContainerConfig.java` (planned file)
- **Commit:** a45b6fa

**3. [Rule 1 - Bug] Adapter lost the HTTP status of a rejected client secret (Task 2)**
- **Found during:** Task 2 (`wrongClientSecretFailsWithTheStatusButNotTheSecret`)
- **Issue:** the admin client wraps the token endpoint's 401 in a `jakarta.ws.rs.ProcessingException`, so the adapter reported status 0.
- **Fix:** the adapter walks the cause chain for a `WebApplicationException` to read the status; it still copies neither message nor cause.
- **Files modified:** `KeycloakIdentityAdmin.java` (a Task 1 file, outside Task 2's `<files>`; the Task 2 commits touch 6 paths instead of 5: `BootstrapRunnerTest`, `BootstrapStartupIT`, `IdentityAdminIT`, `BootstrapProperties`, `BootstrapRunner`, `KeycloakIdentityAdmin`)
- **Commit:** 16ee9e1

**4. [Rule 3 - Blocking] Own cookie jar in `KeycloakTokenClient` (Task 1)**
- **Found during:** Task 1 first sign-in
- **Issue:** with `java.net.CookieManager` the login POST failed with HTTP 400 "Restart login cookie not found": Keycloak sets `Version=1` cookies and the JDK jar does not return them for the host `localhost`.
- **Fix:** a minimal name-to-value jar that copies `Set-Cookie` pairs and sends a `Cookie` header; fresh per sign-in, so no SSO session carries over. Documented in the class Javadoc.
- **Files modified:** `KeycloakTokenClient.java` (planned file)
- **Commit:** a45b6fa

**5. [Info] `RoleProbeConfig.java` not touched (Task 3)**
- The plan listed `RoleProbeConfig.java` and `KeycloakTokenClient.java` as possible small extensions; neither needed a change in Task 3, so the Task 3 commit has 1 path (the new matrix test). No coverage top-up tests were needed.

**6. [Info] Wiring choices not in the plan**
- `KeycloakContainerConfig` is a `@TestConfiguration` that also declares the PostgreSQL 18 bean, so Keycloak tests import it instead of `PostgresContainerConfig` (otherwise `TestJwtIssuer`'s properties would collide with the real issuer). `BootstrapStartupIT` uses its own `@DynamicPropertySource`, so it starts a second Spring context and a second PostgreSQL container; the Keycloak container is shared per JVM.

**Total deviations:** 4 auto-fixed (2 Rule 1, 2 Rule 3), 2 info; 0 architectural. **Impact:** one file beyond a task's list (Task 2 footprint 6 paths instead of 5); pom has one extra managed dependency version.

## Differences from research (Keycloak behaviours seen)

- The research spike's flow worked as described: `client_credentials` token, `users.create` with a non-temporary credential, default-roles composite removal, effective roles exactly the requested set.
- `aud` in the access token is written as a plain string when it has one audience (helper accepts string or array).
- Failure of the admin token call surfaces as `ProcessingException` wrapping the HTTP error, not as a `WebApplicationException` (deviation 3).
- Profile-required fields: every user in the tests has a first and last name derived from a two-word display name and could log in. A display name with one word gets the last name `-` as a defensive choice; this single-word case was NOT exercised against a login, so whether the realm profile would have blocked it is unverified.
- Which of "realm_access absent" or "realm_access with empty roles" Keycloak emits for a token with no mapped role was not pinned: the helper and the resource server treat both the same and the 8 off-role rows pass either way.

## Acceptance criteria

- Task 1: `pom.xml` has `keycloak-admin-client` 26.0.13: PASS. Four `myaward.keycloak.*` keys with env placeholders and empty secret default: PASS. `IdentityAdminIT` asserts CREATED, exact {SHOPPER}, `aud` with `myaward-api`, 200 from `/api/me`, one `app_user` row: PASS. `ModulithStructureTest` green: PASS. `grep -rln org.keycloak backend/src/main/java` lists only `KeycloakIdentityAdmin.java`: PASS (`KeycloakAdminProperties` does not import it). Commit footprint 9 paths, all in `<files>`: PASS.
- Task 2: 14 `BootstrapRunnerTest` cases, no Docker: PASS. `BootstrapRunner` has no `CUSTOMER`: PASS (grep count 0). `BootstrapStartupIT` one user per email after a second run and log capture without secrets: PASS. `log.` lines carry only role, masked email and result: PASS. Test passwords generated at runtime: PASS. Footprint 5 planned plus `KeycloakIdentityAdmin.java`: named deviation 3.
- Task 3: 12 matrix rows (3 clients x 4 roles), each asserting roles claim, audience, `/api/me` status and all four probe routes: PASS. `./mvnw -B clean verify` prints "All coverage checks have been met": PASS. `git diff --exit-code -- contract/`: PASS. `grep -rn "directAccessGrants\|grant_type=password" backend/src/test`: 0 matches (PASS). Note: `masterAdmin()` uses the built-in `admin-cli` of the master realm with a password, which only the test container's throwaway master admin uses; no password grant is enabled on any client of the `myaward` realm.

## Verification (plan level)

- `(cd backend && ./mvnw -B clean verify)`: BUILD SUCCESS, 45 Surefire and 104 Failsafe tests, 0 failures, 0 skipped, all Keycloak-backed ITs ran against a real `quay.io/keycloak/keycloak:26.8.2` (Docker 29.2.1).
- Coverage: gated line coverage about 97.1 percent (297 of 306 lines, `Application` and `shared/api/**` excluded as configured), threshold 80 percent. Uncovered lines are 7 in `KeycloakIdentityAdmin` (HTTP failure branches such as a non-201/409 create status and the missing-user path after create) and 1 in `BootstrapProperties.Account`.
- `git diff --exit-code -- contract/`: clean.
- Not run: nothing in this plan was skipped. Google sign-in, iOS and the mobile redirect handoff on a device are out of this plan's scope; the custom-scheme redirects were exercised only as the registered `redirect_uri` of the authorization request (the headless client reads the `Location` header, no app opens).

## Issues Encountered

None open. One thing for later plans: `.planning/state.json` shows as modified in the working tree from before this plan; it was left unstaged as instructed.

## Known Stubs

None.

## Threat Flags

None. Surface matches the plan's register: the backend gained an outbound admin client (T-01-18 to T-01-22 mitigations tested above); no new endpoint. Dependency review (T-01-SC): `keycloak-admin-client` 26.0.13 pinned, coordinates already resolved in the research spike, transitive RESTEasy 6.2.15 and Jackson 2.21 seen in `dependency:tree`, the adapter is the only importer.

## Next Phase Readiness

Ready for the client plans. For them: the three public clients, redirect URIs and per-client role behaviour are now proven against a real Keycloak, and `KeycloakContainerConfig` plus `KeycloakTokenClient` are reusable for the end-to-end plan. To bootstrap locally, set `MYAWARD_BOOTSTRAP_{ADMIN,COMPANY,SHOPPER}_{EMAIL,PASSWORD,NAME}` and `KEYCLOAK_ADMIN_CLIENT_SECRET` (the same value as `MYAWARD_BACKEND_CLIENT_SECRET`), run `docker compose up`, then `node --env-file=deploy/.env deploy/scripts/set-backend-secret.mjs` (Keycloak re-imports on every start and has no volume), then start the backend: the bootstrap runs at startup.

## Self-Check: PASSED

- Files: all 14 paths in key-files exist on disk (checked with `[ -f ]`).
- Commits `a45b6fa`, `4b6cb07`, `16ee9e1`, `1347868` are ancestors of HEAD.
- Full `./mvnw -B clean verify` green with the gate; contract diff empty.
