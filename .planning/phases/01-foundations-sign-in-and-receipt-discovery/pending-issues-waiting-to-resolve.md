# Phase 1: pending issues waiting to resolve

Written 2026-12-25. Branch: `gsd/phase-01-foundations-sign-in-and-receipt-discovery`.

## Where Phase 1 stands

All 16 plans are executed and committed. Everything that can run on the Windows development machine passes: the backend (unit and integration tests, 80% coverage gate), the shared Kotlin module (70% gate), the web app (unit tests and 17 Playwright e2e tests), both Android debug builds, and the deploy and CI scripts.

Phase 1 is **not closed** because five checks need a physical phone, an external service or real pilot data. None of them is a known code defect. They are missing evidence. Until each one is observed and recorded, the phase stays open.

The same five items are tracked as blocked tests in `01-UAT.md` (the file GSD reads when deciding whether a phase can close). The full verifier report is `01-VERIFICATION.md`.

## The five pending issues

### 1. Mobile sign-in has never run on a phone

- **What is missing:** sign-in and role refusal in the Shopper and Customer apps on a physical Android phone.
- **Why it is pending:** no Android phone has been attached. Mobile sign-in is covered only by JVM tests with fakes, and the APKs only build and lint.
- **What resolves it:** a phone with USB debugging and both debug APKs built with `OIDC_ISSUER` and `API_BASE_URL` set (`adb reverse` for ports 8080 and 8081). In each app, sign in with the right role and see own name and role. Sign in with the wrong role and see the refusal. Sign out, and check the session is restored after the app is killed. Record the device model and Android version.
- **Affects:** roadmap success criterion 1. Requirement AUTH-01, which was re-opened for this reason.

### 2. KScan has never decoded a receipt from paper

- **What is missing:** a result for the KScan scanner on real thermal-paper receipts (decision D-11).
- **Why it is pending:** it needs the same phone as issue 1. The three fixtures were decoded offline from photos with a different decoder (zxing-cpp), so KScan itself is untested.
- **What resolves it:** scan each real receipt from paper in the Shopper app's scanner test screen, in varied light and with creased paper, and record the result per receipt. If KScan fails reliably, build the CameraX plus ML Kit fallback behind the `QrScanner` interface.
- **Affects:** roadmap success criterion 3, second half.

### 3. Google sign-in has never run

- **What is missing:** Google sign-in on the web app and in both mobile apps.
- **Why it is pending:** it needs the developer's own Google OAuth client and a real Google account. The credentials live in `deploy/.env`, which Claude is not allowed to read, so Google sign-in has not been verified anywhere.
- **What resolves it:** `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` set in `deploy/.env`, `MYAWARD_BOOTSTRAP_ENABLED=true` added, Keycloak restarted, then pressing Google on the web and in both apps. A Google customer account must be created and signed in. Also check the same-email linking case.
- **Affects:** roadmap success criterion 1. Requirement AUTH-01.

### 4. CI has never been seen running on GitHub

- **What is missing:** a recorded result from the first real CI run.
- **Why it is pending:** the branch is pushed, but no workflow result has been recorded, and the GitHub MCP token is still rejected, so Claude cannot read pull requests. The seven workflows are linted and policy-checked locally, and the local drift drill caught all four breakages. But no workflow has been observed running on GitHub, and the iOS job on a macOS runner has never run on any machine.
- **What resolves it:** a PR with one change under `web/` and one under `backend/` goes green. A commit renaming `getMe` in `contract/openapi.json` without adapting `MeController` turns `backend` and `contract-drift` red. The `ios` job on `macos-26` is green, or its fix-forward is recorded. For Claude to read the results, the GitHub MCP token must be fixed first (the new token only reaches Claude after a full restart of Claude Code).
- **Affects:** roadmap success criterion 2. Requirement FND-01.

### 5. There are not enough real pilot receipts

- **What is missing:** 30 or more real receipts, at least 20 of them sales, from the pilot company. The corpus has 3.
- **Why it is pending:** pilot-company access has not been arranged. The three fixtures are two real FBiH receipts from one shop and one Republika Srpska TaxCore test-environment receipt. The gate verdict is INVALID, not GO or NO-GO.
- **What resolves it:** collect receipts across several fiscal device vendors, shops, days and paper conditions, including copies, refunds and duplicates if available. Add them as fixtures (decoded payloads only, never images). Re-run `ReceiptCorpusGateTest` and update `docs/receipt-discovery/GO-NO-GO.md`.
- **Decision already taken:** on 2026-12-13 the user recorded "go (FBiH)" against the INVALID verdict and accepted six risks (small sample, unsigned and forgeable FBiH QR, dedupe key, refund detection, regulation transition, unrun checks). Phase 3 must carry them as blockers. They are listed in `GO-NO-GO.md`.
- **Affects:** roadmap success criterion 3, first half. Requirement RCPT-08, still pending.

## Also open, but not blocking the phase

- **iOS projects:** `iosApp-customer` and `iosApp-shopper` were deliberately not written in Phase 1 (user decision, 2026-12-13). The iOS Gradle job in CI is the only iOS check until they exist.
- **Review items IN-01 and IN-02** (`01-REVIEW.md`): the production realm check cannot reject a literal fake Google client id, and there is no policy yet for seller and device identifiers in fixtures.
- **`verifyEmail`:** still false in the local realm because there is no SMTP locally. The `--production` validator profile fails until it is on. See `docs/KEYCLOAK-HARDENING.md`.
- **Local setting:** `MYAWARD_BOOTSTRAP_ENABLED=true` has to be added to `deploy/.env`, because the CR-02 fix requires it.

## How the phase closes

When a check is done, change that test's `result:` in `01-UAT.md` from `blocked` to `pass` and write what was observed. When all five pass, Phase 1 can be verified again and closed. The next phase that depends on this work (Phase 3) must not be planned until the real receipt corpus exists.
