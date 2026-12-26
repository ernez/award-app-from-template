---
phase: 01-foundations-sign-in-and-receipt-discovery
plan: 12
subsystem: ci
tags: [github-actions, ci, contract-drift, policy-check, dependabot, actionlint, macos]
status: complete

requires:
  - phase: 01-01
    provides: "spec-first backend, ContractSpecTest and ContractDriftTest, JaCoCo 80 percent gate"
  - phase: 01-05
    provides: "backend identity code the CI runs"
  - phase: 01-06
    provides: "Gradle build, Kotlin client generated from the spec, Kover gate"
  - phase: 01-07
    provides: "web app and its gates"
  - phase: 01-10
    provides: "Shopper Android app, iOS framework"
  - phase: 01-11
    provides: "Customer Android app, iOS framework"
  - phase: 01-13
    provides: "Dockerfiles, secret scan, repository-root docker build form"
provides:
  - "Seven path-filtered GitHub Actions workflows (backend, web, mobile, ios, contract-drift, images, secret-scan)"
  - "workflow-policy.mjs: static policy check (SHA pins, read-only token, no secrets, no pull_request_target, hardened checkout, paths filters, no publish commands) with 27 node:test cases"
  - "contract-drift.sh (stage-selectable, runnable locally) and contract-drift-drill.sh (breakage drill in a temporary worktree)"
  - "Dependabot for github-actions and docker; docs/CI.md"
affects: [01-14, 01-16, pilot deployment, branch protection decisions]

actuals:
  tokens: 14000
  tasks: 3
  commits: 7
plan_head_before: 622cfa1c907b13f33fd7a12f5a003328e61e011e
plan_head_after: 829f41cef6703e1f8b4c8df62a221a12d3c55fb2

tech-stack:
  added: []
  patterns:
    - "Every third-party action pinned to a full commit SHA with a version comment, enforced by a script with mutation tests"
    - "A gate is proven by a drill: break the spec in a throwaway worktree and require each stage to fail with its own error marker"
    - "Contract gate stages are individually runnable (contract-drift.sh <stage>) so the drill uses the real gate, not a copy"

key-files:
  created:
    - .github/workflows/backend.yml
    - .github/workflows/web.yml
    - .github/workflows/mobile.yml
    - .github/workflows/ios.yml
    - .github/workflows/contract-drift.yml
    - .github/workflows/images.yml
    - .github/workflows/secret-scan.yml
    - .github/scripts/contract-drift.sh
    - .github/scripts/contract-drift-drill.sh
    - .github/scripts/workflow-policy.mjs
    - .github/scripts/workflow-policy.test.mjs
    - .github/dependabot.yml
    - docs/CI.md
  modified:
    - deploy/scripts/check-no-secrets.mjs

key-decisions:
  - "Action pins resolved with git ls-remote, not gh (gh is not installed here); annotated tags dereferenced (gradle/actions v6.4.1 is annotated: the tag object 7296c77 is NOT the commit, the pinned commit is 8da46b5)"
  - "gradle/actions pinned at v6.4.1, not the newest v6.5.0 (published 2026-12-11, one day old); Dependabot will propose it"
  - "actionlint pinned at image tag 1.7.12 (digest sha256:b1934ee5f1c509618f2508e6eb47ee0d3520686341fec936f3b79331f9315667)"
  - "images.yml smoke-checks only the web container start and the backend runtime and user; the full Compose app profile stays a local proof"
  - "No retry wrapper on the backend job: the one unexplained intermittent AppUser failure stays visible"

patterns-established:
  - "Policy rules are line-based with comment stripping, so words in comments are not violations; each rule has a mutation test"

requirements-completed: [FND-01]

duration: "about 1 h 20 min"
completed: 2026-12-12

coverage:
  - id: C1
    description: "Workflows comply with the pin, permission, secret and trigger policy and pass actionlint"
    requirement: FND-01
    verification:
      - kind: other
        ref: "node --test .github/scripts/*.test.mjs (27 pass); node .github/scripts/workflow-policy.mjs .github/workflows (7 comply); actionlint 1.7.12 exit 0"
        status: pass
    human_judgment: false
  - id: C2
    description: "The contract gate passes on the current tree"
    requirement: FND-01
    verification:
      - kind: other
        ref: "bash .github/scripts/contract-drift.sh: all six stages passed, exit 0"
        status: pass
    human_judgment: false
  - id: C3
    description: "A breaking spec change fails the backend, web and Kotlin builds and a dangling reference fails validation"
    requirement: FND-01
    verification:
      - kind: other
        ref: "bash .github/scripts/contract-drift-drill.sh: four 'failed as expected', exit 0, working tree and worktree list unchanged"
        status: pass
    human_judgment: false
  - id: C4
    description: "The workflows run correctly on GitHub-hosted runners (including macos-26)"
    requirement: FND-01
    verification:
      - kind: other
        ref: "NOT RUN: nothing was pushed; no GitHub run exists for any workflow"
        status: not_run
    human_judgment: true
---

# Phase 1 Plan 12: CI workflows and the contract gate Summary

**Seven path-filtered GitHub Actions workflows with every action pinned to a commit SHA and enforced by a mutation-tested policy script, plus a stage-selectable contract gate that a local drill proves fails on a renamed operationId and on a dangling schema reference. Nothing has run on GitHub yet: every hosted-runner result below is NOT RUN.**

## Status at a glance

| Part | Status |
|------|--------|
| Workflow files, policy script and tests, actionlint | Done and verified locally |
| Local equivalents of the backend/contract, web, mobile (Android) and image jobs | Run here and passing (details below) |
| Contract breakage drill | Passed locally (second run); the first run flagged my own concurrent edits, see Issues |
| Any run on GitHub (all seven workflows), the `macos-26` iOS job, the pull-request human-check | **NOT RUN** (no push; see below) |
| iOS Gradle tasks (`iosSimulatorArm64Test`, the two `linkDebugFramework...` tasks) | **NOT RUN** locally and never run anywhere (macOS only; Gradle disables the targets on Windows) |

**CI is not shown to be green.** The workflows are validated statically (policy check, actionlint) and by running each job's commands on this machine, not by GitHub.

## Tasks

| Task | Name | Commits |
|------|------|---------|
| 1 (tracer) | Policy check, backend workflow, contract-drift gate | f3bf3ac, c6a67ac (executable bit) |
| 2 | Web, mobile, iOS, images and secret-scan workflows | 18ea935, b466172 (secret-scan allowlist, out-of-plan file) |
| 3 | Breakage drill, Dependabot, docs/CI.md | 09e70c3, 1b6f341 (executable bit), 829f41c |

Tracer gate: the tracer `<verify>` is automated-only and `human_verify_mode` is `end-of-phase`, so it was re-run end to end (27 tests, policy, actionlint, the drift script) before expansion; no checkpoint.

## Verification results

| Check | Result |
|-------|--------|
| `node --test ".github/scripts/*.test.mjs"` | 27 run, 27 pass, 0 fail (1 compliant, mutation per rule: unpinned tag, short SHA, docker without digest, missing version comment, missing permissions, no `contents: read`, top-level write, job-level write, `pull_request_target`, secrets expression in dot and index form, checkout without and with `persist-credentials: true`, missing `paths` on push and on pull_request, `paths-ignore`, inline trigger, `docker push`, `docker login`, `kubectl`; plus comment handling, CLI exit codes, empty directory, and "every real workflow complies") |
| `node .github/scripts/workflow-policy.mjs .github/workflows` | `7 workflow file(s) comply` |
| actionlint | `docker run --rm -v "$PWD:/repo" -w /repo rhysd/actionlint:1.7.12 -color`, tag 1.7.12 verified as the latest release (2026-03-30), image digest `sha256:b1934ee5f1c509618f2508e6eb47ee0d3520686341fec936f3b79331f9315667`; exit 0 (it found one shellcheck SC2012 info on `ls` in ios.yml on the first run; fixed with `find`). Run with `MSYS_NO_PATHCONV=1` under Git Bash |
| `bash .github/scripts/contract-drift.sh` | exit 0. Stage `spec`: BUILD SUCCESS. Stage `backend`: ContractDriftTest 4 and ContractSpecTest 11 run, 0 failures (Testcontainers). `untouched`: contract/ unchanged (run twice). `web`: 8 files, 60 tests pass. `kotlin`: BUILD SUCCESSFUL (mostly up-to-date from the Gradle build cache, so this run was not a cold compile) |
| Web job locally (`npm ci`, `generate`, `lint`, `format:check`, `typecheck`, `test:coverage`, `build`) | exit 0; 60 tests pass; coverage 98.23 lines against the 70 percent gate |
| Mobile job locally (`:shared:jvmTest :shared:koverVerify` both `assembleDebug` both `lintDebug`, with the two `env` values) | BUILD SUCCESSFUL in 47 s, but 183 of 195 tasks were up to date from cache; both debug APKs exist. Not a cold build |
| Images job locally | `docker build` of both images succeeded (layers cached, 2-3 s). Smoke steps of `images.yml` run by hand: Java 21.0.13 Temurin, backend uid 10001; web container `/healthz` answered, `index.html` has `<div id="root">`, CSP header present, web uid 101; container removed |
| Secret scan | `node --test "deploy/scripts/*.test.mjs"` 47 pass; `node deploy/scripts/check-no-secrets.mjs` PASS among 332 tracked files |
| Acceptance grep `grep -rniE "docker (push\|login)\|registry\|kubectl\|[$][{][{] *secrets[.]" .github/workflows` | prints nothing. Guard mutation: a `docker push` step appended to a copy of images.yml makes the policy script exit 1 with `publish-command` |
| Every workflow has `paths:` on push and pull_request and the same top-level `permissions: contents: read` | yes (counted per file) |
| `git ls-tree HEAD` for both scripts | mode 100755 |

### Drill output (second run, exit 0)

```
failed as expected: (a) backend compile against the regenerated interface   (exit 1; marker 'COMPILATION ERROR')
failed as expected: (b) web typecheck against the regenerated TypeScript client (exit 2; marker 'error TS[0-9]+')
    src/pages/ProfilePage.tsx(7,10): error TS2724: ... has no exported member named 'getMeOptions'. Did you mean 'getMyselfOptions'?
failed as expected: (c) Kotlin compile against the regenerated Kotlin client (exit 1; marker 'Unresolved reference')
    e: ... shared/.../api/MeRepository.kt:24:35 Unresolved reference 'getMe' on receiver of type 'MeApi'.
failed as expected: (d) spec validation of a dangling reference (exit 1; marker 'Spec has [0-9]+ error|Validation has error')
    [ERROR] Spec has 2 error(s).
drill passed: all four breakages were caught
```

The working-tree `git status --porcelain` was identical before and after, and `git worktree list` shows only the main worktree. Each stage must fail with its own error marker, so an infrastructure failure does not count as a pass.

## Human-check on GitHub (plan Task 3): NOT RUN

| Step | Result |
|------|--------|
| 1 workflows whose `paths` match start and the others do not | NOT RUN (no push) |
| 2 backend, web, mobile, images finish green | NOT RUN |
| 3 iOS workflow on `macos-26` finishes green or fixes are recorded | NOT RUN. Expect fix-forward changes on the first run (Xcode selection, simulator availability, Kotlin/Native download, whether `sdkmanager` exists on the macOS image) |
| 4 renaming `getMe` on a pull request turns backend and contract-drift red | NOT RUN (the local drill is the stand-in evidence) |

Reason: the plan requires the user's agreement to push a throwaway branch and open a pull request, and no such agreement was given to this executor. To perform it: push a branch (not `master`) with a trivial change under `web/` and one under `backend/`, open a pull request, record which workflows start and the results, then push a commit that renames `getMe` in `contract/openapi.json` without adapting `MeController` and expect `backend` and `contract-drift` to go red; delete the branch afterwards.

## Pinned actions (resolved 2026-12-12)

| Action | Version | Commit |
|--------|---------|--------|
| `actions/checkout` | v7.0.1 | `3d3c42e5aac5ba805825da76410c181273ba90b1` |
| `actions/setup-java` | v6.3.0 | `d1374f8ac74474200d16ef8ecee22c7ae7a51880` |
| `actions/setup-node` | v7.2.0 | `8fccf151e3ba8038c300f83b40c8fd1e94f9c5ce` |
| `gradle/actions/setup-gradle` | v6.4.1 | `8da46b539cd8fe6ab27ca75128919a18d757604c` (annotated tag, dereferenced) |
| `actions/upload-artifact` | v7.0.2 | `cf430e030ddbb5b0abf93d22962f4752f3646cd9` |
| `actions/cache` | v6.1.0 | `55cc8345863c7cc4c66a329aec7e433d2d1c52a9` |

Latest releases confirmed through the unauthenticated GitHub REST API (`releases/latest`) for checkout, setup-java, setup-node, upload-artifact and cache; `gradle/actions` latest is v6.5.0 (see key decisions).

## Deviations from Plan

### Auto-fixed Issues

**1. [Rule 3 - Blocking] Task 1 precondition names `gh`, which is not installed**
- **Found during:** Task 1 start (`gh: command not found`)
- **Issue:** the precondition requires `gh --version` for resolving action SHAs. The fact the task actually needs, resolving the current release and its commit, can be established without `gh`.
- **Fix:** read releases through the unauthenticated REST API with `curl` and commits through `git ls-remote` (tag and `^{}` dereference). This is read-only and has no side effects. If the plan author wants the precondition to stay a hard stop, this is the one place I judged the intent to be met by another route; flagged here for review.
- **Files:** none
- **Commit:** none

**2. [Rule 3 - Blocking] Secret scan fails on the repository as committed**
- **Found during:** Task 2 verify (`node deploy/scripts/check-no-secrets.mjs`; also test 21 of `check-no-secrets.test.mjs` "CLI exits 0 on the repository as committed")
- **Issue:** two mocked token-endpoint JSON literals (`access-2`, `refresh-2`) in `shared/src/commonTest/.../OidcAuthClientTest.kt` (plan 01-09) tripped the assignment rule, so the new `secret-scan.yml` would be red on its first run.
- **Fix:** two exact path-and-value allowlist entries, each with a reason, the same mechanism plan 01-13 used for two web fixtures. No rule was loosened.
- **Files modified (out of this plan's list):** `deploy/scripts/check-no-secrets.mjs` (plan 01-13 file)
- **Commit:** b466172

**3. [Rule 1 - Bug] `git commit --only` dropped the executable bit**
- **Found during:** Task 1 and Task 3 commits (`ls-tree` showed 100644)
- **Fix:** `git update-index --chmod=+x` and a one-line follow-up commit each (c6a67ac, 1b6f341). Both scripts are 100755 in HEAD.

### Plan-text deviations and notes

- **Directory form of `node --test`.** The plan's verify command `node --test .github/scripts/` fails on Node 22 (carry-forward from plan 01-13); the glob form `node --test ".github/scripts/*.test.mjs"` was used and is what `docs/CI.md` states.
- **`contract-drift.sh` takes optional stage names** (`spec`, `backend`, `untouched`, `web`, `kotlin`; default all) and runs the `untouched` check a second time after the client builds. The drill uses these stages so it exercises the real gate. Not in the plan text, additive.
- **Extra policy rule `missing-version-comment`** (the acceptance criteria require a version comment on each pin). It also has a mutation test.
- **actionlint tag.** The plan's example tag 1.7.7 is not the latest; 1.7.12 was verified and used.
- **Extra checks in the drill:** each stage must also show its own error marker, and the real tree must be unchanged.
- **`images.yml` does not use the Compose app profile** (the plan allows either). Only the web container is started; the backend gets a runtime and uid check. The full-stack proof stays local (`deploy/scripts/smoke-app.mjs`).
- **`mobile.yml` also installs `build-tools;37.0.0`** (the version present on the developer machine); if the package name is wrong on the runner this step fails visibly.
- **No context7 lookups**: no library API was needed.
- **File budgets:** Task 1 5 paths (budget 5); Task 2 5 paths (budget 5) plus the out-of-plan `check-no-secrets.mjs`; Task 3 3 paths (budget 3). Mode-only follow-up commits touched one already-listed path each.

## Issues Encountered

- **First drill run exited 1 although all four stages failed as expected.** The guard "real working tree changed during the drill" fired because I created `docs/CI.md` and `.github/dependabot.yml` while the drill ran in the background; `diff` of the status snapshots showed exactly those two new files and nothing else. I committed them and re-ran the drill with no concurrent edits: exit 0, status identical. This is evidence that the guard works, not a defect of the drill.
- **Annotated tag trap.** `gradle/actions` v6.4.1 resolved to the tag object `7296c77...` with `git ls-remote`; the commit is the `^{}` line `8da46b5...`. Pinning the tag object would have been wrong. `docs/CI.md` documents the dereference command.

## Known Stubs

None.

## Threat surface

- T-01-47 / T-01-SC (mutable actions and images): every action pinned to a commit SHA with a version comment, enforced by `workflow-policy.mjs` (rule tests for tag, short SHA, missing digest, missing comment); Dependabot proposes updates. The actionlint image is pinned to an exact tag, and its digest is recorded above (docs/CI.md uses the tag).
- T-01-48 (token scope, secrets, `pull_request_target`): `permissions: contents: read` everywhere, no secret expression anywhere, `pull_request_target` forbidden, `persist-credentials: false`; all enforced and mutation-tested.
- T-01-49 (silent or pending checks): the drill proves the drift gate fails; `docs/CI.md` explains the path-filter and required-check caveat.
- T-01-50 (artifacts): only the JaCoCo report and the two debug APKs are uploaded, 7-day retention, no signing key exists.
- No new network endpoint, secret, key or credential. `deploy/.env` was never read or touched.

## Not run or limited

- **GitHub-hosted runs: none.** Runner image contents (`ubuntu-latest` Android SDK location `$ANDROID_HOME/cmdline-tools/latest`, `macos-26` Xcode names `Xcode_*.app`, `sdkmanager` on macOS) are assumptions taken from general knowledge of the runner images and unverified here.
- **iOS:** the three iOS Gradle tasks do not exist on this Windows host (targets disabled), so they were not run, and no Xcode project exists. iOS sign-in and scanning remain not run.
- **Cold builds:** the mobile and Kotlin runs here used the Gradle build cache and up-to-date checks; the web and image builds were warm too. A cold CI run may find problems this machine did not.
- **Dependabot configuration** was not validated by GitHub (no push).
- **Playwright specs** are not part of CI in Phase 1 (documented).
- **CRLF:** git warns that the working copy of the YAML files converts to CRLF on this machine (`core.autocrlf`); runners check out LF. `.gitattributes` was not changed (outside this plan).
- **Backend flake:** the one intermittent `Not a managed type: ...identity.AppUser` failure was not reproduced during the backend stage (one run, passing) and has no retry policy in CI.
- **Pre-existing, left alone:** `.planning/state.json` and `docs/PILOT-READINESS.md` have uncommitted user edits; neither was staged or touched.

## Next steps for a person

1. Push a throwaway branch and open a pull request (not `master`) and run the human-check above; record results and fix macOS issues in `ios.yml`.
2. Decide on branch protection only after reading the required-check section of `docs/CI.md`.
3. Optionally add `Dockerfile* text eol=lf` and `*.template text eol=lf` to `.gitattributes` (from plan 01-13's notes).

## Self-Check: PASSED

- Files exist: all thirteen created files and the modified `deploy/scripts/check-no-secrets.mjs` (checked with `git ls-files .github` listing 12 tracked `.github` files plus `docs/CI.md`).
- Commits f3bf3ac, c6a67ac, 18ea935, b466172, 09e70c3, 1b6f341, 829f41c are ancestors of HEAD; `git rev-list --count plan_head_before..HEAD` was 7 before this SUMMARY.
- The GitHub runs, the iOS job and the pull-request human-check are listed as NOT RUN, not as passed.
