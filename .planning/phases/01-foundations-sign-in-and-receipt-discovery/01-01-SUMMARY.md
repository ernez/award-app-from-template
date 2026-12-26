---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 01
subsystem: backend
tags: [spring-boot-4.2, openapi-spec-first, openapi-generator, oauth2-resource-server, postgresql-18, flyway, modulith, jacoco]

requires: []
provides:
  - "Hand-written contract/openapi.json (OpenAPI 3.1.0, GET /api/me, getMe, Problem and FieldError schemas) as the source of truth"
  - "backend/ Spring Boot 4.2.0 module: deny-by-default OIDC resource server, role-prefixed routes, Problem Details errors, app_user table"
  - "OpenAPI Generator Maven plugin 7.28.0 wiring: spec validation plus interfaceOnly generation of MeApi and DTOs on every build"
  - "Test infrastructure: PostgreSQL 18 Testcontainers config, TestJwtIssuer (JWKS server and token builder), test-only probe spec and RoleProbeConfig"
  - "JaCoCo 80 percent line coverage gate, spec conformance test and springdoc drift test"
affects: [01-02 realm, 01-05 identity admin, 01-06 kotlin client, 01-07 web, 01-12 ci, 01-13]

actuals:
  tokens: 30600
  tasks: 3
  commits: 3
plan_head_before: 223bfbb418a9d986bc1540fb4ff5e7005f5c62bb
plan_head_after: ec1617dcd1dbb9d29f16b4ff3d373956ee1dabe7

tech-stack:
  added:
    - "Spring Boot 4.2.0 (webmvc, validation, data-jpa, flyway, actuator, oauth2 resource server), Java 21 target on JDK 25"
    - "org.openapitools:openapi-generator-maven-plugin 7.28.0"
    - "Spring Modulith 2.2.0 (starter-core, starter-test; BOM import)"
    - "springdoc-openapi-starter-webmvc-ui 3.2.1 (test scope only)"
    - "jacoco-maven-plugin 0.8.16"
    - "Testcontainers 2.0.5 with postgres:18, Maven wrapper 3.9.10"
  patterns:
    - "Spec-first: controllers implement generated XxxApi interfaces and carry no mapping annotations"
    - "Role route prefixes /api/admin, /api/company, /api/shopper, /api/customer, one hasRole matcher each, anyRequest authenticated"
    - "Test-only endpoints come from a separate probe spec generated into target/generated-test-sources"
    - "Validation failures become Problem Details with errors[{field, code, message}] in the fixed vocabulary"

key-files:
  created:
    - contract/openapi.json
    - backend/pom.xml
    - backend/src/main/resources/application.yml
    - backend/src/main/resources/db/migration/V1__create_app_user.sql
    - backend/src/main/java/pl/piomin/services/myaward/shared/SecurityConfig.java
    - backend/src/main/java/pl/piomin/services/myaward/shared/RealmRolesConverter.java
    - backend/src/main/java/pl/piomin/services/myaward/shared/ApiExceptionHandler.java
    - backend/src/main/java/pl/piomin/services/myaward/identity/MeController.java
    - backend/src/test/resources/openapi/probe-contract.json
  modified: []

key-decisions:
  - "The shared Modulith module is declared OPEN: without it ModulithStructureTest fails because identity depends on the generated shared.api types"
  - "spring.jackson.default-property-inclusion is non_null so an absent optional field is omitted, matching a contract without nullable types"
  - "Token issuer properties are published by a DynamicPropertyRegistrar bean so test classes with equal imports share one cached Spring context"
  - "ApiExceptionHandler rethrows AccessDeniedException and AuthenticationException so the catch-all never turns a 403 raised inside a controller into a 500"
  - "Validation errors use the generated FieldError.CodeEnum, so the code vocabulary is tied to the contract at compile time"

patterns-established:
  - "Pattern: generated packages live under shared (open module) so every module may use the generated types"
  - "Pattern: partial test runs pass -Djacoco.skip=true; only a clean full verify enforces the 80 percent gate"

requirements-completed: [AUTH-01, FND-01]

coverage:
  - id: D1
    description: "GET /api/me answers 200 from token claims through the controller of the generated MeApi and writes one app_user row in PostgreSQL 18"
    requirement: "AUTH-01"
    verification:
      - kind: integration
        ref: "backend/src/test/java/pl/piomin/services/myaward/identity/MeEndToEndIT.java"
        status: pass
    human_judgment: false
  - id: D2
    description: "Token validation rejects wrong or missing audience, wrong issuer, expired, not-yet-valid, foreign key, alg none, garbage and no token with 401"
    requirement: "AUTH-01"
    verification:
      - kind: integration
        ref: "backend/src/test/java/pl/piomin/services/myaward/shared/JwtValidationIT.java"
        status: pass
    human_judgment: false
  - id: D3
    description: "Role matrix: only the matching role reaches its prefix, off-role gets 403, no token gets 401, on generated interfaces"
    requirement: "AUTH-01"
    verification:
      - kind: integration
        ref: "backend/src/test/java/pl/piomin/services/myaward/shared/RoleMatrixIT.java"
        status: pass
    human_judgment: false
  - id: D4
    description: "Hand-written contract is spec-first: validated and compiled into interfaces on every build, asserted by conformance test, runtime drift detected"
    requirement: "FND-01"
    verification:
      - kind: unit
        ref: "backend/src/test/java/pl/piomin/services/myaward/ContractSpecTest.java"
        status: pass
      - kind: integration
        ref: "backend/src/test/java/pl/piomin/services/myaward/ContractDriftTest.java"
        status: pass
      - kind: other
        ref: "cd backend && ./mvnw -B clean verify (BUILD SUCCESS, drills a, b, c in this summary)"
        status: pass
    human_judgment: false
  - id: D5
    description: "Validation errors, paging and a full-size spec shape work on generated interfaces; errors never leak internals; actuator exposure is limited"
    requirement: "FND-01"
    verification:
      - kind: integration
        ref: "backend/src/test/java/pl/piomin/services/myaward/shared/GeneratedContractIT.java"
        status: pass
      - kind: integration
        ref: "backend/src/test/java/pl/piomin/services/myaward/shared/ActuatorAndErrorsIT.java"
        status: pass
    human_judgment: false
  - id: D6
    description: "Backend coverage gate of 80 percent line coverage is enforced in verify"
    requirement: "FND-01"
    verification:
      - kind: other
        ref: "cd backend && ./mvnw -B clean verify (All coverage checks have been met, 99.2 percent gated); a clean run with one test class fails the gate"
        status: pass
    human_judgment: false

duration: 26min
completed: 2026-12-10
status: complete
---

# Phase 1 Plan 01: Backend Core Summary

**Spring Boot 4.2.0 resource server whose only endpoint, GET /api/me, is served by a controller implementing the interface generated by OpenAPI Generator 7.28.0 from the hand-written OpenAPI 3.1.0 contract, with role-gated route prefixes, Problem Details errors, one PostgreSQL 18 read and write, and an enforced 80 percent coverage gate.**

## Performance

- **Duration:** 26 min
- **Started:** 2026-12-10T21:00:00Z (approximate, the start time was not captured at spawn)
- **Completed:** 2026-12-10T21:26:00Z
- **Tasks:** 3 of 3
- **Files modified:** 35 paths in the three task commits (all new)

## Accomplishments

- Spec-first tracer works end to end: `contract/openapi.json` (hand-written, LF only, `info.version` 1.0.0 equal to the Maven version) is validated and turned into `MeApi`, `MeResponse`, `Problem` and `FieldError` on every build; `MeController implements MeApi` with no mapping annotation and upserts an `app_user` row in real PostgreSQL 18.
- Deny-by-default security: signature, issuer and audience `myaward-api` validated server-side; ten token cases return 401; the 7 token kinds against 5 paths matrix returns 200/403/401 as designed on generated mappings.
- Errors are RFC 9457 Problem Details: bean-validation failures give 400 with `errors[{field, code, message}]` in the fixed vocabulary; a forced 500 never echoes the exception message; `/actuator/env` is 401 without a token.
- 109 tests pass (31 Surefire unit, slice and conformance tests, 78 Failsafe integration tests including the 36 matrix rows), `./mvnw -B clean verify` is green, gated line coverage 99.2 percent (120 of 121 lines), threshold 80 percent.

## Task Commits

1. **Task 1: Tracer - hand-written spec to generated MeApi to GET /api/me to app_user row** - `43a8680` (feat)
2. **Task 2: Role-gated route prefixes on generated interfaces, token-validation negatives, Problem Details and actuator exposure** - `5f14fbb` (feat)
3. **Task 3: Coverage gate at 80 percent, database tests, spec conformance and the drift check** - `ec1617d` (feat)

**Plan metadata:** recorded in the docs commit that follows this summary.

Tracer gate: auto mode off, `human_verify_mode` is end-of-phase and the tracer `<verify>` is automated only, so the tracer verify command was re-run (green: ContractSpecTest 6, ModulithStructureTest 1, MeEndToEndIT 4, MeApi.java generated) and expansion continued.

## Files Created/Modified

- `contract/openapi.json` - hand-written OpenAPI 3.1.0 contract, only `/api/me`
- `backend/pom.xml` - Boot 4.2.0 parent, generator plugin (validate, generate, test-probe generate), JaCoCo gate, Surefire/Failsafe contract properties
- `backend/src/main/resources/application.yml`, `db/migration/V1__create_app_user.sql` - environment-only configuration and the `app_user` table
- `backend/src/main/java/pl/piomin/services/myaward/` - `Application`, `shared/{package-info,Role,SecurityConfig,RealmRolesConverter,ApiExceptionHandler}`, `identity/{AppUser,AppUserRepository,AppUserService,MeController}`
- `backend/src/test/` - probe spec, `PostgresContainerConfig`, `TestJwtIssuer`, `RoleProbeConfig`, and the unit, slice and integration tests listed in the plan
- `backend/mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` - Maven wrapper 3.9.10, `mvnw` committed with mode 100755

## Verdicts for the spike gaps (for the ui-contract.md "Not verified by the spike" list)

| Gap | Verdict | Evidence |
|-----|---------|----------|
| Problem Details mapping of validation errors | WORKS, with a handler that covers three exception types. A request body violation arrives as `MethodArgumentNotValidException`; a query-parameter violation arrives as `jakarta.validation.ConstraintViolationException` (the generated interface carries `@Validated`, so the AOP validation proxy wins and `HandlerMethodValidationException` never occurs); a non-numeric parameter arrives as `MethodArgumentTypeMismatchException`. All three become 400 `application/problem+json` with `errors[{field, code, message}]`, never 500. Generated bean validation produces `@Size(min=1)` for a required text, so an empty value maps to `required` by checking the rejected value (the handler reports only `required` for that field). | `GeneratedContractIT` (14 tests) plus a DEBUG log of `ExceptionHandlerExceptionResolver` |
| Spring Security on generated interfaces | WORKS. Role matchers, 401 and 403 hold on controllers that implement generated interfaces (MeApi and the probe ProbeApi). Gotchas: Spring Security 7 adds a `FACTOR_BEARER` authority to every bearer token (filter on the `ROLE_` prefix when asserting authorities), and a catch-all `@ExceptionHandler(Exception.class)` would turn an `AccessDeniedException` raised inside a controller into a 500, so the handler rethrows security exceptions. | `RoleMatrixIT` (36 rows), `JwtValidationIT`, `MeControllerTest` |
| Spring Modulith with generated packages | WORKS only if the module holding the generated packages is OPEN. With `@ApplicationModule(type = OPEN)` on `shared`, `ApplicationModules.verify()` passes with starter-core and starter-test only. Without it, verify fails: "Module 'identity' depends on non-exposed type ...shared.api.MeApi within module 'shared'" (reproduced, then restored). The predicate-ignore overload was not needed. D-16 spike: Modulith 2.2.0 runs on Boot 4.2.0; the hand-rolled outbox fallback is not needed. | `ModulithStructureTest` |
| Full-size spec (PagedModel, Reference, Problem, FieldError) | WORKS. The probe spec generates, compiles and round-trips: `PagedModel` with `Reference` entries deserializes into the generated class with every required field present. `page`, `size` and `sort` reach the controller as plain typed arguments (the generator emits typed `@RequestParam`s), from which a `Pageable` is built. `sort` arrival pinned: a single `sort=label,asc` arrives as the two elements `["label","asc"]`; the repeated form `sort=label,asc&sort=id,desc` arrives as `["label,asc","id,desc"]`. A real controller must accept both (the probe's `toSort` does). | `GeneratedContractIT`, `RoleProbeConfig` |
| `generateSupportingFiles` placement | WORKS as a plugin parameter (not a `configOptions` entry). `find backend/target/generated-sources -name '*.java'` lists exactly 4 files: `MeApi`, `MeResponse`, `Problem`, `FieldError`, in `pl.piomin.services.myaward.shared.api` and `...shared.api.model`. The probe tree has 8 files under `pl.piomin.services.testprobe` in `target/generated-test-sources`. The spec-validation goal `validate` exists in 7.28.0 and is bound to phase `validate`. | `./mvnw generate-sources`, pom |

Other findings: generated model code uses `com.fasterxml.jackson.annotation` annotations (they keep their package in Jackson 3) and serializes an absent optional field as `null` until `spring.jackson.default-property-inclusion: non_null` is set (done, and asserted by `MeEndToEndIT`). The generated interface also puts `@Validated` on the interface and `@Valid` on the return type. A type-level `@RequestMapping` alone no longer makes a handler since Spring Framework 6, and a nested `@RestController` of a `@TestConfiguration` is registered as a member class (not by scanning), which is how the probe controller stays out of contexts that do not import `RoleProbeConfig`.

## Drill outputs (nothing committed)

(a) Renamed operationId in a copy of the spec, `./mvnw -B -q -Djacoco.skip=true compile -Dcontract.spec=<copy>` exits 1:
`MeController.java:[18,8] ...MeController is not abstract and does not override abstract method whoAmI() in ...shared.api.MeApi` and `MeController.java:[26,5] method does not override or implement a method from a supertype`.

(b) Dangling `$ref` in a copy, `./mvnw -B compile -Dcontract.spec=<copy>`: the first plugin line is `openapi-generator:7.28.0:validate (validate-contract)`, which fails with `Could not find /components/schemas/Missing in contents of #/components/schemas/Missing` and `Spec has 2 error(s)`; BUILD FAILURE before the compiler plugin runs.

(c) Temporary `@GetMapping("/api/secrets")` method on `MeController`, `./mvnw test -Dtest=ContractDriftTest`: `runtimeMappingsEqualTheHandWrittenSpec` fails with `only at runtime: GET /api/secrets operationId=secrets success=[200]`. File restored with `git checkout --`.

After the drills and after the commits `git status --porcelain -- contract/ backend/src` prints nothing, and it stays empty after a full build (the build never writes the spec). Extra bite checks: a clean `verify` with a single test class fails the gate ("Rule violated for bundle myaward: lines covered ratio is 0.00, but expected minimum is 0.80"); the jar `target/myaward-1.0.0.jar` lists no entry containing `springdoc`.

## Coverage

Gated line coverage (JaCoCo BUNDLE, LINE, minimum 0.80): 120 of 121 lines, 99.2 percent. The gate excludes exactly `Application.class` (bootstrap, 3 lines) and `shared/api/**` (generator output, 177 lines); without the second exclusion the unfiltered figure is 51.7 percent (156 of 302 lines), so that exclusion is what makes the gate meaningful and it is visible in the pom with a comment. No coverage top-up tests were needed. Note: the JaCoCo exec file appends across runs, so use `clean verify` in CI.

## Decisions Made

See `key-decisions` above. Package placement: generated code lives in `pl.piomin.services.myaward.shared.api` and `.model` inside the open `shared` module; test probes in `pl.piomin.services.testprobe.*` outside the application tree.

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking] Added `backend/.gitignore` and `.gitattributes` (Task 1)**
- **Found during:** Task 1
- **Issue:** The repository had no ignore rule for `target/`, so the generated sources would be committed; `core.autocrlf=true` on this machine would rewrite `contract/openapi.json` and `mvnw` to CRLF in the working tree, which breaks the LF-only rule and Linux CI.
- **Fix:** `backend/.gitignore` (`target/`) and a root `.gitattributes` forcing `eol=lf` for `contract/openapi.json`, `backend/mvnw` and `*.sh`.
- **Files modified:** `backend/.gitignore`, `.gitattributes` (22 paths in the Task 1 commit instead of the budget of 20)
- **Commit:** 43a8680

**2. [Rule 3 - Blocking] Token issuer properties through a `DynamicPropertyRegistrar` bean instead of per-class `@DynamicPropertySource` (Tasks 1 and 2)**
- **Found during:** Task 2
- **Issue:** A `@DynamicPropertySource` method in every IT gives each class its own context cache key, so every IT would start its own Spring context and PostgreSQL container.
- **Fix:** `PostgresContainerConfig` also declares a `DynamicPropertyRegistrar` that calls `TestJwtIssuer.register`; `MeEndToEndIT` lost its own method. Test classes with equal imports now share a context.
- **Files modified:** `PostgresContainerConfig.java`, `MeEndToEndIT.java` (both Task 1 files; Task 2 commit has 14 paths instead of 12)
- **Commit:** 5f14fbb

**3. [Rule 1 - Bug] `RealmRolesConverterTest` filters `FACTOR_BEARER`**
- **Found during:** Task 2
- **Issue:** Spring Security 7 adds a `FACTOR_BEARER` authority to every bearer token, so "no authorities" assertions failed.
- **Fix:** the helper keeps only `ROLE_` authorities. Production code unchanged.
- **Commit:** 5f14fbb

**4. [Rule 3 - Blocking] Probe controller registered as a member class, not a `@Bean`**
- **Found during:** Task 2
- **Issue:** A `@Bean` plus nested `@RestController` registered the controller twice (ambiguous mapping); a type-level `@RequestMapping` alone is not a handler in Spring 6 and later.
- **Fix:** the nested `@RestController` member class of `RoleProbeConfig` is registered with the configuration, no `@Bean` method for it.
- **Commit:** 5f14fbb

**5. [Rule 2 - Missing critical] Security exceptions rethrown by the advice; type mismatch handler**
- **Found during:** Task 2
- **Issue:** a catch-all `@ExceptionHandler(Exception.class)` turns `AccessDeniedException` thrown in a controller into a 500; a non-numeric query parameter produced a 400 without `errors`.
- **Fix:** `rethrowSecurityException` for `AccessDeniedException` and `AuthenticationException`; `handleTypeMismatch` adds `errors[{field, code invalid}]`. Both tested.
- **Files modified:** `ApiExceptionHandler.java`
- **Commit:** 5f14fbb

**6. [Rule 3 - Blocking] Added `backend/src/test/resources/application.properties` (Task 3)**
- **Found during:** Task 3
- **Issue:** with springdoc on the test classpath its endpoint exists in every test context, which would contradict "the application serves no /v3/api-docs".
- **Fix:** test defaults `springdoc.api-docs.enabled=false` and `springdoc.swagger-ui.enabled=false`; `ContractDriftTest` opts in with inline properties. The Task 3 commit has 5 paths instead of 4. The test `productionApplicationServesNoApiDocs` therefore asserts the default-off behaviour of the test context; the real production guarantee is that the jar contains no springdoc entry (checked above).
- **Commit:** ec1617d

**7. [Info] Acceptance criterion wording**
- Task 1's "one `<interfaceOnly>true</interfaceOnly>`" holds for the production execution; after Task 2 the pom has two (the probe execution, as Task 2 requires the same options), so the count is 2.
- Drill step "git status --porcelain -- contract/ backend/src empty after the drills" printed the not yet committed Task 3 test files while the drills ran; it is empty after the commit and after rebuilds.

**Total deviations:** 6 auto-fixed (1 Rule 1, 1 Rule 2, 4 Rule 3), 0 architectural. **Impact:** none on the contract or on behaviour; two commits exceed their file budget by 2 files each, all named above.

## Issues Encountered

None open. Not run: nothing in this plan was skipped. Docker 29.2.1 was available, so every Testcontainers test ran against real PostgreSQL 18 (no test is reported as passed without having run; the Surefire report of `ContractDriftTest` shows `skipped="0"`).

Dependency review (T-01-SC): no artifact outside the plan was added by hand. Versions come from the Boot 4.2.0 BOM except the generator plugin 7.28.0, springdoc 3.2.1 (test scope), Modulith BOM 2.2.0 and JaCoCo 0.8.16, all resolved from Maven Central.

## Known Stubs

None.

## Threat Flags

None. The surface matches the plan's threat model (no endpoint beyond `GET /api/me`, probes only in test code, springdoc absent from the jar).

## Next Phase Readiness

Ready for 01-02 (realm file with roles, clients and the `myaward-api` audience mapper) and the client plans. Contract rules for them: the spec lives at `contract/openapi.json`; renaming an operationId or property breaks the backend build on purpose; an `info.version` change must also change the Maven version (asserted by `ContractSpecTest`); `./mvnw -B clean verify` is the gate (partial runs pass `-Djacoco.skip=true`). The orchestrator should copy the five verdict lines above into the "Not verified by the spike" list of `ui-contract.md` section 2 (this plan did not edit the skill file).

## Self-Check: PASSED

- Files: contract/openapi.json, backend/pom.xml, SecurityConfig, RealmRolesConverter, ApiExceptionHandler, MeController, V1 migration, probe-contract.json, ContractDriftTest, AppUserIT all exist on disk.
- Commits 43a8680, 5f14fbb, ec1617d are ancestors of HEAD; `git rev-list --count 223bfbb..HEAD` was 3 before this summary.
- `./mvnw -B clean verify`: 31 Surefire plus 78 Failsafe tests, 0 failures, 0 skipped, "All coverage checks have been met", BUILD SUCCESS.
