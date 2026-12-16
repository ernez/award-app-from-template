---
phase: 01-foundations-sign-in-and-receipt-discovery
reviewed: 2026-12-12T00:00:00Z
depth: standard
files_reviewed: 96
files_reviewed_list:
  - .claude/skills/api-contract-sync/SKILL.md
  - .claude/skills/kmp-conventions/SKILL.md
  - .claude/skills/spring-boot/references/ui-contract.md
  - .gitattributes
  - .github/dependabot.yml
  - .github/scripts/contract-drift-drill.sh
  - .github/scripts/contract-drift.sh
  - .github/scripts/workflow-policy.mjs
  - .github/scripts/workflow-policy.test.mjs
  - .github/workflows/backend.yml
  - .github/workflows/contract-drift.yml
  - .github/workflows/images.yml
  - .github/workflows/ios.yml
  - .github/workflows/mobile.yml
  - .github/workflows/secret-scan.yml
  - .github/workflows/web.yml
  - .gitignore
  - CLAUDE.md
  - README.md
  - backend/.gitignore
  - backend/.mvn/wrapper/maven-wrapper.properties
  - backend/Dockerfile
  - backend/Dockerfile.dockerignore
  - backend/mvnw
  - backend/mvnw.cmd
  - backend/pom.xml
  - backend/src/main/java/pl/piomin/services/myaward/Application.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/AppUser.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/AppUserRepository.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/AppUserService.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/BootstrapProperties.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/BootstrapRunner.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/IdentityAdmin.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/IdentityAdminException.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/KeycloakAdminProperties.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/KeycloakIdentityAdmin.java
  - backend/src/main/java/pl/piomin/services/myaward/identity/MeController.java
  - backend/src/main/java/pl/piomin/services/myaward/shared/ApiExceptionHandler.java
  - backend/src/main/java/pl/piomin/services/myaward/shared/RealmRolesConverter.java
  - backend/src/main/java/pl/piomin/services/myaward/shared/Role.java
  - backend/src/main/java/pl/piomin/services/myaward/shared/SecurityConfig.java
  - backend/src/main/java/pl/piomin/services/myaward/shared/package-info.java
  - backend/src/main/resources/application.yml
  - backend/src/main/resources/db/migration/V1__create_app_user.sql
  - backend/src/test/java/pl/piomin/services/myaward/ContractDriftTest.java
  - backend/src/test/java/pl/piomin/services/myaward/ContractSpecTest.java
  - backend/src/test/java/pl/piomin/services/myaward/ModulithStructureTest.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/AppUserIT.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/BootstrapRunnerTest.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/BootstrapStartupIT.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/IdentityAdminIT.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/MeControllerTest.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/MeEndToEndIT.java
  - backend/src/test/java/pl/piomin/services/myaward/identity/RealKeycloakTokenIT.java
  - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/CorpusGate.java
  - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/CorpusStats.java
  - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/CorpusStatsTest.java
  - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/FixtureSchema.java
  - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/ManifestValidator.java
  - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/ReceiptCorpusGateTest.java
  - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/ReceiptFixtureManifestTest.java
  - backend/src/test/java/pl/piomin/services/myaward/receipt/fixtures/SyntheticCorpus.java
  - backend/src/test/java/pl/piomin/services/myaward/shared/ActuatorAndErrorsIT.java
  - backend/src/test/java/pl/piomin/services/myaward/shared/GeneratedContractIT.java
  - backend/src/test/java/pl/piomin/services/myaward/shared/JwtValidationIT.java
  - backend/src/test/java/pl/piomin/services/myaward/shared/RealmRolesConverterTest.java
  - backend/src/test/java/pl/piomin/services/myaward/shared/RoleMatrixIT.java
  - backend/src/test/java/pl/piomin/services/myaward/support/KeycloakContainerConfig.java
  - backend/src/test/java/pl/piomin/services/myaward/support/KeycloakTokenClient.java
  - backend/src/test/java/pl/piomin/services/myaward/support/PostgresContainerConfig.java
  - backend/src/test/java/pl/piomin/services/myaward/support/RoleProbeConfig.java
  - backend/src/test/java/pl/piomin/services/myaward/support/TestJwtIssuer.java
  - backend/src/test/resources/application.properties
  - backend/src/test/resources/openapi/probe-contract.json
  - backend/src/test/resources/receipt-fixtures/README.md
  - contract/openapi.json
  - deploy/.env.example
  - deploy/docker-compose.yml
  - deploy/keycloak/myaward-realm.json
  - deploy/scripts/check-no-secrets.mjs
  - deploy/scripts/check-no-secrets.test.mjs
  - deploy/scripts/dev-backend.sh
  - deploy/scripts/set-backend-secret.mjs
  - deploy/scripts/smoke-app.mjs
  - deploy/scripts/smoke-stack.mjs
  - deploy/scripts/smoke-unset-secret.mjs
  - deploy/scripts/validate-realm.mjs
  - deploy/scripts/validate-realm.test.mjs
  - docs/CI.md
  - docs/LOCAL-RUN.md
  - docs/PILOT-READINESS.md
  - docs/dependency-review/web-phase1.md
  - docs/receipt-discovery/CAPTURE-CHECKLIST.md
  - docs/receipt-discovery/DECODING-PROCEDURE.md
  - docs/receipt-discovery/FIXTURE-SCHEMA.md
  - docs/receipt-discovery/README.md
findings:
  critical: 2
  warning: 8
  info: 5
  total: 15
  necessity: 0
status: issues_found
---

# Phase 01 (part A: backend, deploy, CI, contract, docs): Code Review Report

**Reviewed:** 2026-12-12
**Depth:** standard
**Files Reviewed:** 96
**Status:** issues_found

## Summary

Scope was the backend module, deploy files, CI workflows and scripts, the contract, docs and harness files. Every file in the list was opened except the following, which were not read line by line and were only checked by name, imports and cross-references: `CorpusStatsTest`, `ReceiptFixtureManifestTest`, `SyntheticCorpus`, `RealmRolesConverterTest`, the three `*.test.mjs` files, `docs/dependency-review/web-phase1.md`, the receipt-discovery docs other than a grep, the two skill files and `backend/mvnw(.cmd)`.

Two points were verified by inspection and not taken from the code comments:

- The `keycloak-admin-client` 26.0.13 jar was disassembled to confirm that `KeycloakBuilder` and `ClientBuilderWrapper` set no timeouts (WR-05).
- `git status` and `git check-ignore` were run to confirm that the staged receipt image is not ignored (CR-01).

The backend core is sound. The resource server validates signature, issuer and audience, the role matrix is deny-by-default, the Problem Details handler does not leak exception messages, and secrets are kept out of `toString()`, logs and exception messages. The tests are strong on those points.

The real defects are:

- A privilege-escalation path in the first-user bootstrap combined with open, unverified registration (CR-02).
- A receipt image staged in git, which the repository's own D-09 rule forbids, and which the secret scan and `.gitignore` are blind to (CR-01).
- Realm settings that weaken the anti-fraud account model: no password policy, no email verification, no refresh-token rotation.
- A CI step that uploads a JaCoCo report that is never generated.
- Several local-stack and supply-chain hardening gaps.

Already documented and not re-reported: the intermittent `Not a managed type ...AppUser` failure, the missing backend secret in the realm file, and iOS and Google sign-in being unrun.

## Critical Issues

### CR-01: A receipt image is staged for commit, and neither `.gitignore` nor the secret scan can stop it

**File:** `docs/recepit-samples/RS/brojac-racuna-1.jpeg` (git index, status `A`); guards at `.gitignore:33-41` and `deploy/scripts/check-no-secrets.mjs:65`

**Issue:**

- `git status` shows `A  docs/recepit-samples/RS/brojac-racuna-1.jpeg`. The docs state a hard rule: "Never commit an image, photo, scan or PDF of a receipt (D-09)" (`docs/receipt-discovery/CAPTURE-CHECKLIST.md:50`, `docs/receipt-discovery/FIXTURE-SCHEMA.md:8`).
- A fiscal receipt photo carries the issuer identity, the fiscal counter and the QR payload, so it is exactly the material D-09 keeps out of git. Once pushed, history cannot be cleanly retracted.
- `git check-ignore -v` on the path returns nothing (exit 1), so it is not ignored.
- The path misses both guards. `.gitignore` covers only `docs/receipt-discovery/raw` and `backend/src/test/resources/receipt-fixtures/**/*.<ext>`. The `forbidden-file` rule in `check-no-secrets.mjs:65` only matches `(^|/)receipt-fixtures/.*\.(png|jpe?g|...)$`.
- The folder name is a typo (`recepit-samples`), but any image dropped under `docs/` or anywhere outside `receipt-fixtures/` passes `secret-scan.yml` in CI.

**Fix:** Unstage the file now with `git rm --cached docs/recepit-samples/RS/brojac-racuna-1.jpeg` and keep it outside the repository, or in the git-ignored `docs/receipt-discovery/raw/`. Then close the guard gap by making the scanner rule path-independent and by ignoring the extensions repo-wide:

```js
// check-no-secrets.mjs, FORBIDDEN_FILES
{ rule: 'forbidden-file', why: 'receipt image or PDF (D-09: decoded payloads only)',
  test: (p) => /(^|\/)(receipt[^/]*|recepit[^/]*|brojac[^/]*)\//i.test(p) && /\.(png|jpe?g|heic|webp|gif|pdf|bmp|tiff?)$/i.test(p) },
```

If the repo has no legitimate raster images outside `web/` and `androidApp-*`, a broader allow-list (images permitted only under named asset directories) is safer than a deny-list keyed on folder names. Add a mutation test in `check-no-secrets.test.mjs`.

### CR-02: Bootstrap grants `admin`, `company` or `shopper` to any pre-existing account with the configured email, and the realm allows open, unverified self-registration

**File:** `backend/src/main/java/pl/piomin/services/myaward/identity/KeycloakIdentityAdmin.java:57-71, 133-161`; `deploy/keycloak/myaward-realm.json:5,10`

**Issue:**

- `ensureUser` looks the user up by email. If one exists, it keeps that user's password and only reconciles roles with `reconcileRoles`, so the existing account receives the bootstrap role.
- The realm has `"registrationAllowed": true` and `"verifyEmail": false`. Anyone can therefore register `admin@<company-domain>` on the Keycloak login page with a password of their choosing, before the backend first runs with `MYAWARD_BOOTSTRAP_ADMIN_EMAIL` set.
- On first start the backend finds that account, reports it as already existing (`ROLES_RECONCILED`) and adds the `admin` role. The attacker then holds an Admin token and a password the operator does not know.
- The same code also strips `default-roles-myaward` (and with it `customer`) from a real self-registered customer who happens to share a bootstrap email.
- The image is the same for every environment (`deploy-portability`), and the guard is only a doc warning (PILOT-READINESS item 5: "a production deployment must not rely on it"). Nothing in code stops this in an environment where the variables happen to be set.

**Fix:** Do not elevate an account the bootstrap did not create. For example:

- Tag users the runner creates, with an attribute such as `bootstrap=true`, and refuse to reconcile roles on an existing user without that tag, failing with a message that names the role only.
- Or fail startup when the user exists and was not created by this runner.
- Also disable the runner unless an explicit profile or flag such as `myaward.bootstrap.enabled=true` is set, so a stray variable in production does nothing.

```java
if (user.isPresent() && !isBootstrapOwned(user.get())) {
    throw new IdentityAdminException("Keycloak ensure user refused: existing account is not bootstrap-owned");
}
```

## Warnings

### WR-01: The realm does not rotate refresh tokens for the public mobile and web clients

**File:** `deploy/keycloak/myaward-realm.json` (realm level; the field is absent), `deploy/scripts/validate-realm.mjs`

**Issue:**

- `revokeRefreshToken` is not set, so Keycloak's default (off) applies: a stolen refresh token from a phone is reusable until the session ends.
- The three clients are public (no client secret, no sender constraint), and the shared client in `shared/` expects rotated refresh tokens (the test fixture `refresh-2` in `check-no-secrets.mjs:51-55`).
- For a platform whose core value is point-fraud resistance, a replayable long-lived refresh token on a shopper or customer device undermines the model.
- `validate-realm.mjs` does not check for it, so nothing would catch the gap.

**Fix:** Set `"revokeRefreshToken": true, "refreshTokenMaxReuse": 0` and a bounded `ssoSessionIdleTimeout` and `ssoSessionMaxLifespan` in the realm file. Add a rule to `validate-realm.mjs` that fails when `revokeRefreshToken !== true`.

### WR-02: No password policy on a realm with open self-registration

**File:** `deploy/keycloak/myaward-realm.json:5` (`registrationAllowed: true`; no `passwordPolicy` key anywhere in the file)

**Issue:**

- Customers register themselves on the Keycloak page and the realm file defines no `passwordPolicy`, so Keycloak accepts any password, including a single character.
- The 12-character minimum exists only in `BootstrapRunner` (`MIN_PASSWORD_LENGTH`), which covers three staff accounts and never customers.
- Brute-force detection is on, but a weak password is the cheaper path to taking over a customer's points balance.

**Fix:** Add to the realm file, for example `"passwordPolicy": "length(10) and notUsername and notEmail"`, and extend `validate-realm.mjs` with a rule that requires a `length(` clause.

### WR-03: `verifyEmail: false` makes email-matching account linking a pre-hijack path

**File:** `deploy/keycloak/myaward-realm.json:10` together with the Google provider at lines 158-172

**Issue:**

- Registration accepts any email without proof of ownership. An attacker can register `victim@gmail.com` with the attacker's password.
- When the victim later signs in with Google, Keycloak's first-broker-login flow offers to link to the existing same-email account. The flow ends in an account the attacker has the password for.
- PILOT-READINESS item 4 notes the missing SMTP and the `trustEmail=false` linking step, but not that `verifyEmail=false` is what makes the pre-claim possible. It is not listed as a pilot blocker.
- This is the same trust gap that CR-02 exploits for staff emails.

**Fix:** Set `"verifyEmail": true` for any environment that is not purely local, and add it to PILOT-READINESS as a pilot gate. The realm file is shared across environments, so make this an environment override applied alongside `set-backend-secret.mjs`, or add a second realm file.

### WR-04: The local Compose stack publishes every service on all host interfaces with publicly known default credentials

**File:** `deploy/docker-compose.yml:12-13, 34-36, 97-98, 139-140`; `deploy/.env.example:8-27`

**Issue:**

- All port mappings have no host IP: PostgreSQL 5432, Keycloak 8080 and management 9000, backend 8081, web 8082.
- The default values in `.env.example` (`local-dev-only-change-me`) are public, and the bootstrap Admin account derived from them holds the application `admin` role.
- On a shared or café network, anyone who can reach the developer machine can log in to the Keycloak master console as `admin`, or sign in to the web app as the Admin. Keycloak runs in `start-dev` mode.

**Fix:** Bind to loopback, for example `"127.0.0.1:5432:5432"` and the same for 8080, 9000, 8081 and 8082. Keep the backend-to-Keycloak path on the compose network, which already works through `keycloak:8080`.

### WR-05: The Keycloak admin client has no connect or read timeout, so an unresponsive Keycloak hangs backend startup indefinitely

**File:** `backend/src/main/java/pl/piomin/services/myaward/identity/KeycloakIdentityAdmin.java:183-199` (client construction), called from `BootstrapRunner.run` (an `ApplicationRunner`)

**Issue:**

- `KeycloakBuilder` is used with no custom RESTEasy client. Disassembly of `keycloak-admin-client-26.0.13.jar` shows neither `KeycloakBuilder` nor `ClientBuilderWrapper` sets any timeout, and RESTEasy's defaults are unbounded.
- `BootstrapRunner` runs every `ensureUser` call synchronously inside `ApplicationRunner.run`. Application readiness is therefore blocked, with no log line, for as long as the Keycloak connection stays open.
- Only a refused connection or a clean HTTP error fails fast, and only that case is covered by tests.
- The same adapter will be used by request-time admin flows in Phase 2.

**Fix:** Build the client with explicit timeouts and reuse it:

```java
ResteasyClient http = (ResteasyClient) ClientBuilderWrapper.create(null, false) /* or ClientBuilder.newBuilder() */
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build();
client = KeycloakBuilder.builder()/*...*/.resteasyClient(http).build();
```

Add an `IdentityAdminIT` case against a blackholed port.

### WR-06: CI "uploads the JaCoCo report", but no step ever generates one

**File:** `backend/pom.xml:188-227`, `.github/workflows/backend.yml:52-59`, `docs/CI.md:11`

**Issue:**

- The JaCoCo plugin declares only the `prepare-agent` and `check` goals. There is no `report` execution, so `backend/target/site/jacoco` is never created.
- The upload step uses `if-no-files-found: ignore`, so the workflow is green and the `backend-jacoco` artifact is silently absent.
- `docs/CI.md` documents it as "uploads the JaCoCo report (7 days)". The 80% gate still works, but the claimed diagnostic output does not exist when the gate fails.

**Fix:** Add a report execution after the tests, and make the upload fail loudly:

```xml
<execution>
    <id>report</id>
    <phase>verify</phase>
    <goals><goal>report</goal></goals>
</execution>
```

Then set `if-no-files-found: error` in `backend.yml` (the report is then expected on every verify run, including failures where `if: always()` applies).

### WR-07: The Maven wrapper downloads Maven with no checksum verification

**File:** `backend/.mvn/wrapper/maven-wrapper.properties:3`

**Issue:**

- The file has `distributionUrl` only. There is no `distributionSha256Sum`.
- `backend/Dockerfile`, `backend.yml` and `contract-drift.sh` all run `./mvnw`, so the build tool executes unverified. The repository otherwise pins GitHub Actions by commit SHA and base images by digest, and `CI.md` frames this as supply-chain hardening.
- The TLS connection to Maven Central is the only protection for the Maven distribution itself.

**Fix:** Add the SHA-256 of `apache-maven-3.9.10-bin.zip`:

```
distributionSha256Sum=<sha256 from https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.10/apache-maven-3.9.10-bin.zip.sha256>
```

### WR-08: A long `name` claim breaks `/api/me` with a 500 for a valid token

**File:** `backend/src/main/java/pl/piomin/services/myaward/identity/MeController.java:35-37`, `AppUserService.java:19`, `backend/src/main/resources/db/migration/V1__create_app_user.sql:5`

**Issue:**

- `display_name` is `varchar(255)`, and `MeController` passes the first non-blank of `name`, `preferred_username` or `email` to the upsert without bounding it.
- Keycloak builds `name` from first name plus last name. Each field allows 255 characters by default, so the combined claim can exceed 255.
- Postgres raises a data-length error, which `ApiExceptionHandler.handleUnexpected` turns into a 500 and logs as an unexpected error. That user cannot complete sign-in to any app that calls `/api/me`.
- No test covers an over-long name. `AppUserIT` tests blank subject and null name only.

**Fix:** Truncate (or widen the column) before the upsert, and add a test:

```java
String stored = displayName.length() > 255 ? displayName.substring(0, 255) : displayName;
appUserService.recordSeen(subject, email, stored);
```

The response should keep returning the full value, or the contract should state a `maxLength`.

## Info

### IN-01: `.gitignore` ignores itself and keeps stale IDE entries

**File:** `.gitignore:4-9`

**Issue:** The lines `/.gitignore`, `/award-app.iml`, `/awsToolkit.xml`, `/misc.xml`, `/modules.xml` and `/vcs.xml` look like template leftovers. `/.gitignore` has no effect while the file is tracked, but it hides a future rewrite of the file from `git add` after a `git rm --cached`.

**Fix:** Remove lines 4-9. `/.idea/` already covers the IDE files.

### IN-02: The first line of `PILOT-READINESS.md` is indented by four spaces

**File:** `docs/PILOT-READINESS.md:1`

**Issue:** `    # Pilot readiness` has a four-space indent, so Markdown renders it as a code block and not as a heading.

**Fix:** Remove the leading spaces.

### IN-03: The secret scanner's allow-list and file coverage have gaps

**File:** `deploy/scripts/check-no-secrets.mjs:27, 38-41, 79-81`

**Issue:**

- `ALLOWED_VALUE_PREFIXES` is matched with `startsWith('unset')` and `startsWith('local-dev-only')`. A real value that happens to start with either prefix, for example `password: unset-9fK...`, is never reported.
- `SOURCE_EXTENSIONS` has no `.swift`, `.plist`, `.sql` or `.md`, so credentials in the future Xcode host projects are not scanned by pattern. Only `GoogleService-Info.plist` is blocked by name.

**Fix:** Match the allow-list on exact values (`local-dev-only-change-me`, `unset`), and add `.swift` and `.plist` to the scanned extensions when `iosApp-*` appears.

### IN-04: The Dockerfile comment claims a dependency layer that does not exist

**File:** `backend/Dockerfile:11-19`

**Issue:**

- The comment says "Dependency layer first", but `pom.xml`, `mvnw`, `.mvn`, `contract` and the whole `src` tree are all copied before the single `mvnw package` run.
- Any source edit therefore invalidates the Maven layer. Only the BuildKit `--mount=type=cache` of `~/.m2` keeps rebuilds fast. In CI (`images.yml`) that cache is empty on every run.

**Fix:** Either fix the comment, or add a `RUN ./mvnw -B -ntp dependency:go-offline` step after the `pom.xml` copy and before `COPY backend/src`.

### IN-05: Compose images are not digest-pinned and Dependabot does not cover `deploy/`

**File:** `deploy/docker-compose.yml:7, 21`; `.github/dependabot.yml:20-24`

**Issue:** `postgres:18` is a floating tag and `keycloak:26.8.2` is pinned by tag only, while the `node` image in the same file and both Dockerfiles are pinned by digest. The Dependabot `docker` ecosystem lists only `/backend` and `/web`, so Compose image updates never arrive as reviewable pull requests.

**Fix:** Pin tag plus digest for `postgres` and `keycloak`, and add `/deploy` to `directories` in `dependabot.yml`.

---

_Reviewed: 2026-12-12_
_Reviewer: Claude (gsd-code-reviewer)_
_Depth: standard_
