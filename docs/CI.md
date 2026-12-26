# Continuous integration

GitHub Actions builds and tests every stack and checks that the hand-written contract still builds the backend and both clients. CI builds container images but **deploys nothing and publishes nothing** (D-14: hosting is undecided). No workflow uses a secret: all configuration is non-secret workflow `env` or build arguments.

Everything under `.github/workflows/` runs on push to `master`, on pull requests and on manual dispatch (`workflow_dispatch`), filtered by `paths` (native filters, no third-party action). Every workflow declares `permissions: contents: read`, a `concurrency` group per ref that cancels superseded runs, a job timeout, and checks out with `persist-credentials: false`.

## Workflow map

| Workflow | Runs when these paths change | What it runs | Local equivalent |
|----------|------------------------------|--------------|------------------|
| `backend.yml` | `backend/**`, `contract/**`, `deploy/keycloak/**`, `deploy/scripts/**` | `./mvnw -B verify` on Temurin 21: unit and integration tests on a Testcontainers PostgreSQL, JaCoCo 80 percent gate; `jacoco:report` writes `backend/target/site/jacoco` in `verify` before the gate runs; the report is uploaded (7 days) on success and when the 80 percent gate fails, and a green build without a report fails the upload step | `cd backend && ./mvnw -B verify` (Docker running) |
| `web.yml` | `web/**`, `contract/**` | `npm ci`, `generate`, `lint`, `format:check`, `typecheck`, `test:coverage` (70 percent gate), `build` | `cd web && npm ci && npm run generate && npm run lint && npm run format:check && npm run typecheck && npm run test:coverage && npm run build` |
| `mobile.yml` | `shared/**`, `composeApp-*/**`, `androidApp-*/**`, `gradle/**`, `*.gradle.kts`, `gradle.properties`, `gradlew`, `contract/**`, `deploy/keycloak/**`, `deploy/scripts/**` | `:shared:jvmTest`, `:shared:koverVerify` (70 percent), both `assembleDebug`, both `lintDebug`; uploads both debug APKs (7 days) | `OIDC_ISSUER=http://localhost:8080/realms/myaward API_BASE_URL=http://localhost:8081 ./gradlew --no-daemon :shared:jvmTest :shared:koverVerify :androidApp-customer:assembleDebug :androidApp-shopper:assembleDebug :androidApp-customer:lintDebug :androidApp-shopper:lintDebug` |
| `ios.yml` | same paths as `mobile.yml` | on `macos-26`: `:shared:iosSimulatorArm64Test` and the two `linkDebugFrameworkIosSimulatorArm64` tasks | not possible on Windows or Linux (macOS only) |
| `contract-drift.yml` | `backend/**`, `contract/**`, `web/**`, `shared/**`, `gradle/**`, `*.gradle.kts`, `gradle.properties`, the script and the workflow | `bash .github/scripts/contract-drift.sh` (see below) | `bash .github/scripts/contract-drift.sh` |
| `images.yml` | `backend/**`, `web/**`, `contract/**`, `deploy/**` | builds both images, smoke checks them; no login, no push, no deploy | `docker build -f backend/Dockerfile -t myaward-backend:ci .` and `docker build -f web/Dockerfile -t myaward-web:ci --build-arg VITE_OIDC_AUTHORITY=http://localhost:8080/realms/myaward --build-arg VITE_OIDC_CLIENT_ID=myaward-ui .` |
| `secret-scan.yml` | every file (`**`) | `node --test deploy/scripts/check-no-secrets.test.mjs`, then `node deploy/scripts/check-no-secrets.mjs` | the same two commands |
| `tooling.yml` | `deploy/**`, `.github/**`, `docs/receipt-discovery/**`, `web/scripts/**`, `web/package.json`, `web/package-lock.json`, `backend/pom.xml`, `backend/.mvn/**` | `node deploy/scripts/validate-realm.mjs`, `node .github/scripts/workflow-policy.mjs`, then `node --test` over `deploy/scripts/*.test.mjs`, `.github/scripts/*.test.mjs`, `docs/receipt-discovery/tools/receipt-intake.test.mjs` and `web/scripts/dependency-review.test.mjs` (Node version from `web/.nvmrc`) | `node deploy/scripts/validate-realm.mjs && node .github/scripts/workflow-policy.mjs && node --test "deploy/scripts/*.test.mjs" ".github/scripts/*.test.mjs" docs/receipt-discovery/tools/receipt-intake.test.mjs web/scripts/dependency-review.test.mjs` |

`tooling.yml` installs only Node, so it runs no test that spawns Maven. Two receipt-discovery tests run `./mvnw` (they need JDK 21 and the Maven distribution) and are therefore left to local runs: `docs/receipt-discovery/tools/results-docs.test.mjs` and `docs/receipt-discovery/tools/receipt-intake.e2e.test.mjs` (the Maven end-to-end test of the intake tool). The job names `receipt-intake.test.mjs` explicitly rather than by glob so the e2e file is not picked up; the local glob `node --test --test-concurrency=1 "docs/receipt-discovery/tools/*.test.mjs"` runs all three (serially, because both Maven tests share `backend/target`). The CI test run and its timeout (15 minutes) assume pure Node tests only.

Runners: `ubuntu-latest` everywhere except `ios.yml` (`macos-26`). Java is Temurin 21 (backend and Gradle, the template floor); Node comes from `web/.nvmrc` (22), the secret scan uses Node 22.

The Keycloak realm file is checked by `node deploy/scripts/validate-realm.mjs` and its tests (`node --test "deploy/scripts/*.test.mjs"`). `tooling.yml` runs both in CI. A change under `deploy/keycloak/` or `deploy/scripts/` also starts `backend.yml`, `mobile.yml` and `ios.yml`, because the backend real-Keycloak integration tests and the shared jvm realm tests read the realm file. The local file keeps `verifyEmail` off because the local stack has no mail server; the residual risk and the `--production` profile that fails on it are in `docs/KEYCLOAK-HARDENING.md`.

The Maven wrapper verifies its download: `backend/.mvn/wrapper/maven-wrapper.properties` pins `distributionSha256Sum` of `apache-maven-3.9.10-bin.zip` (a wrong value makes `./mvnw` stop with "Failed to validate Maven distribution SHA-256"). When the Maven version changes, update both lines; Maven Central publishes only a `.sha512`, so download the zip, check it against that `.sha512` and compute the SHA-256 of the verified file.

CI environment values (all non-secret, set in the workflow): `OIDC_ISSUER=http://localhost:8080/realms/myaward` and `API_BASE_URL=http://localhost:8081` for the debug Android builds only (a release build fails without real values); `VITE_OIDC_AUTHORITY` and `VITE_OIDC_CLIENT_ID` as build arguments of the web image (public values baked into the bundle by design). Both are required: the Dockerfile has no default and the build fails when either is empty or missing; `deploy/scripts/web-image-args.test.mjs` (run by `tooling.yml`) checks the Dockerfile, the Compose file and `images.yml` together.

### What the jobs install

- **Android SDK:** Compose Multiplatform 1.13.0 needs `compileSdk` 37.1, so `mobile.yml`, `ios.yml` and `contract-drift.yml` accept licences and install `platforms;android-37.1` with `sdkmanager` (runner images change). `mobile.yml` also installs `build-tools;37.0.0`.
- **Playwright:** the Playwright specs under `web/e2e` are **not run in CI in Phase 1**: they need the whole stack (Keycloak, PostgreSQL, backend, web). Run them manually from `web/` after starting the stack, with `npx playwright install` first (browsers are not part of `npm ci`).
- **Backend flakiness:** one unexplained intermittent `Not a managed type: ...identity.AppUser` failure was seen once in a full backend verify on a developer machine. CI has **no retry wrapper**: a failure stays visible so the cause can be found. If it appears in CI, keep the run log and open an issue instead of re-running until green.

## The contract gate

The contract is spec-first (D-12, amended): `contract/openapi.json` is hand-written and is the source of truth. Nothing exports it, so there is nothing to regenerate and diff. The gate instead checks that the spec is valid and that everything built from it still builds. `contract-drift.sh` runs these stages in order and stops at the first failure:

| Stage | Command | Fails when |
|-------|---------|-----------|
| `spec` | `./mvnw validate` in `backend/` (OpenAPI Generator plugin lint) | the spec is invalid, for example a reference to a schema that does not exist |
| `backend` | `./mvnw test -Dtest=ContractSpecTest,ContractDriftTest` | regenerating the Spring interfaces and DTOs breaks the controllers (a renamed operationId or property is a compile error), or the spec conformance or the runtime drift test fails |
| `untouched` | `git status --porcelain -- contract/` | any build step changed the hand-written spec (it runs again after the client builds) |
| `web` | `npm ci`, `npm run generate`, `npx tsc --noEmit`, `npm test` in `web/` | the regenerated TypeScript client no longer matches the code that uses it |
| `kotlin` | `./gradlew --no-daemon :shared:jvmTest` | the regenerated Kotlin client no longer compiles or the shared tests fail |

One stage can be run alone: `bash .github/scripts/contract-drift.sh web`.

### When the gate fails

The spec is the source: fix `contract/openapi.json` first, then regenerate and adapt the backend (the compile errors are the migration list), then regenerate and adapt the web and Kotlin clients. Nothing generates the spec, so **never commit a spec produced by a tool**, and never edit generated code (`api-contract-sync`).

### The breakage drill

`bash .github/scripts/contract-drift-drill.sh` proves the gate catches breakage. In a temporary git worktree of `HEAD` (outside the repository, removed on exit) it renames the operationId `getMe` and expects the backend compile, the web typecheck and the Kotlin compile to fail; then it points a schema reference at a schema that does not exist and expects `./mvnw validate` to fail. Each stage must fail for the stated reason (the output must contain the expected error marker). It exits 0 only when all four failed as expected and never changes the real working tree. It drills committed state only, so commit the scripts before running it. It needs the same toolchain as the gate and takes a few minutes.

## Policy check on the workflows

`node .github/scripts/workflow-policy.mjs [dir]` (default `.github/workflows`) enforces, for every workflow file:

- every third-party action is pinned to a full 40-character commit SHA with a version comment (`# v7.0.1`); a `docker://` reference needs `@sha256:<digest>`; local `./` actions are exempt;
- a top-level `permissions:` block that contains `contents: read` and no `write` permission anywhere;
- no `pull_request_target`; no expression that reads a secret; every `actions/checkout` has `persist-credentials: false`;
- a `paths:` filter on `push` and `pull_request`;
- no `docker push`, `docker login` or `kubectl` command.

Its tests (`node --test ".github/scripts/*.test.mjs"`, the glob form: the directory form fails on Node 22) contain one compliant file and one mutation per rule, and also check that every workflow of the repository complies. `actionlint` is run separately through Docker:

```
docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:1.7.12 -color
```

(use `MSYS_NO_PATHCONV=1` in Git Bash on Windows). The pinned actions and their versions at the time of writing are listed in each workflow; the tag is not trusted, the SHA is.

## Updating pins

Dependabot (`.github/dependabot.yml`, weekly, grouped, at most three open pull requests per ecosystem) proposes action and Docker base-image updates as pull requests: `github-actions` for the SHA pins and `docker` for `backend/` and `web/`. A pull request that touches a workflow must pass `workflow-policy.mjs` and `actionlint`. To bump by hand, resolve the commit of the new tag, taking care with **annotated tags**, where the tag object differs from the commit:

```
git ls-remote https://github.com/<owner>/<repo> "refs/tags/<tag>" "refs/tags/<tag>^{}"
```

Use the `^{}` line when it is present, otherwise the plain tag line. npm and Maven dependency review stay a deliberate human step (`docs/dependency-review/`).

## Required status checks (read before enabling branch protection)

A path-filtered workflow that does not run for a change never reports a status, so a **required** check from it stays pending forever and blocks the merge. Do not mark these workflows as required checks as they are. Either leave them non-required, or first add an always-running aggregate job (for example a final job in a workflow without a `paths` filter that fails when any selected workflow failed) and require only that job. `secret-scan.yml` is the one workflow that always runs and can be required as is.

## iOS limits

The Phase 1 iOS check is Gradle-level on macOS: the shared iOS simulator tests and the two framework links. **No Xcode host project exists**, so `xcodebuild` is not run, and iOS sign-in, scanning and any on-device behaviour are **not run** anywhere. Host projects and `xcodebuild` are tracked in `docs/PILOT-READINESS.md`. macOS minutes cost more than Linux minutes, and the first runs on a macOS runner may need fix-forward changes (Xcode selection, simulator availability, Kotlin/Native downloads); `ios.yml` prints the installed Xcode versions and selects the newest. Kotlin/Native downloads are cached under `~/.konan`.

## What is not covered

- Playwright specs (manual, above).
- Real GitHub-hosted runs: the workflows were validated locally (policy check, actionlint, and each job's commands run on a developer machine), not on GitHub. Check the first runs of a pushed branch and record the results. This includes `tooling.yml`: its first GitHub run is unchecked.
- Container start with a database and Keycloak: `images.yml` only starts the web image (`/healthz`, CSP header, non-root) and checks the backend runtime and user. The full stack is proven locally by the Compose `app` profile (`deploy/scripts/smoke-app.mjs`, see `docs/LOCAL-RUN.md`).
- No deploy of any kind (D-14), no registry, no secrets.
