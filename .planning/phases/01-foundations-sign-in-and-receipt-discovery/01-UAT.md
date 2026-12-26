---
status: partial
phase: 01-foundations-sign-in-and-receipt-discovery
source: [01-01-SUMMARY.md .. 01-16-SUMMARY.md, 01-VERIFICATION.md]
started: 2026-12-25T00:00:00Z
updated: 2026-12-25T00:00:00Z
---

# Phase 1 acceptance: why the phase is not closed

All 16 plans are executed and committed, and every check that can run on the Windows development machine passes (backend, shared, web, Android debug builds, deploy and CI scripts, web e2e). Phase 1 cannot be closed yet because two of the five checks below are still blocked: they need an external service or real pilot data (test 1 passed on an emulator on 2026-12-25; test 2 passed on a physical phone on 2026-12-26, with limited evidence; test 4 passed on GitHub on 2026-12-26). None of them is a code defect. Details and evidence are in `01-VERIFICATION.md` (section "Human verification required") and `docs/receipt-discovery/GO-NO-GO.md`.

Do not mark these passed from a build or a unit test. Each one needs the observation written under "expected".

## Current Test

number: 3
name: Google sign-in on web and in both mobile apps
expected: |
  See test 3 below.
awaiting: the developer's own Google OAuth client in deploy/.env

## Tests

### 1. Mobile sign-in and role refusal on an Android emulator (both apps)
expected: Follow `UAT/uat-1-mobile-sign-in-on-emulator.md` (an emulator is enough for this test; decided 2026-12-25). Install both debug APKs built with `OIDC_ISSUER` and `API_BASE_URL` set, with `adb reverse` for ports 8080 and 8081. In the Shopper app a shopper signs in and sees own name and role; a customer account is refused. In the Customer app a customer signs in and sees own name and role; a shopper account is refused. Sign out works, and the session is restored after the app is killed. Record the emulator name, Android version and system image. (Roadmap success criterion 1; requirement AUTH-01, which was re-opened for this reason.)
result: pass
evidence: Run 2026-12-25 by Claude (driven with adb, screenshots read and judged one by one). Emulator `Pixel_8` (Pixel 8 AVD), Android 17 (API 37), system image `system-images;android-37.2;google_apis_playstore_ps16k;x86_64`, Chrome Custom Tabs. Stack: packaged backend (Compose `app` profile, throwaway env outside the repo, bootstrap enabled), Keycloak 26.8.2, PostgreSQL 18; apps built with `OIDC_ISSUER=http://localhost:8080/realms/myaward`, `API_BASE_URL=http://localhost:8081`, ports reversed with `adb reverse`. Check 1 PASS (Shopper app: bootstrap shopper shows name "Bootstrap Shopper", role Shopper). Check 2 PASS (Shopper app: bootstrap admin, bootstrap company and a newly registered customer each got "This account cannot use this app / This app is for Shoppers." with a "Use another account" button; no profile data, no crash; the button leads to a fresh Keycloak login). Check 3 PASS (Customer app: the registered customer shows name "Uat Customer", role Customer). Check 4 PASS (Customer app: bootstrap shopper got "This app is for Customers." with "Use another account"). Check 5 PASS (Sign out in both apps returned to the signed-out screen; signing in again showed the Keycloak credentials form). Check 6 PASS (force-stop and reopen restored the profile without credentials, both apps). Check 7 PASS (backend container stopped, app force-stopped and reopened: "Could not reach the server. Check your connection and try again." with "Try again", still signed in; backend restarted, "Try again" showed the profile again, both apps). No FATAL EXCEPTION in logcat during the run.
notes: The refusal screen wording differs from the checklist text ("not available" / "sign-out button"): the app says "This account cannot use this app" and the button is "Use another account"; it ends the session, so it serves as the sign-out. Not covered: Google sign-in (test 3), thermal-paper scanning (test 2), iOS. The first emulator boot restored a stale quick-boot snapshot whose system server died (adb showed `Can't find service: package`); a cold boot with `-no-snapshot` fixed it. That is an emulator quirk, not an app defect.

### 2. KScan decodes real receipts from thermal paper (decision D-11)
expected: In the Shopper app's scanner test screen on a physical Android phone, scan each real receipt from paper (varied light, creased paper) and record the result per receipt. If KScan fails reliably, build the CameraX plus ML Kit fallback behind the `QrScanner` interface. (Roadmap success criterion 3, second half.)
result: pass
evidence: Run 2026-12-26 by Claude together with the developer, TCL 6165H, Android 12 (API 31), Shopper debug app, KScan 0.10.0, Scanner test screen, three real thermal-paper FBiH receipts from three different fiscal devices, normal room light. All three decoded as QR_CODE with the expected four-field FBiH text and no buyer data. Receipt 3 needed three attempts (two failed, the third decoded); its decoded payload equals, character for character, the payload that an offline decoder (zxing-cpp 3.2.2) read from a close photo of the same receipt and matches the printed device id, receipt number, date and total. The attempt counts of receipts 1 and 2 were not recorded. The Shopper app is signed in as a throwaway bootstrap shopper; screenshots and the photo stay outside the repository (not committed).
notes: LIMITED EVIDENCE: 3 receipts, all FBiH, all in normal light. Not tested: a faded or creased receipt, dim light, a tilted code, a Republika Srpska TaxCore receipt (none at hand). Receipt 3 has a small QR on a wide receipt and was the hard case: nothing decoded with the whole receipt in view, and the first two close attempts also failed; the QR was about 15 percent of the preview width when it finally decoded, so size alone does not explain it (hold time and focus probably matter). This does not trigger the CameraX plus ML Kit fallback, but it is a warning: the real scanner screen in Phase 3 should show scan guidance. Do not read this as a statement about thermal paper in general; see Deferred Follow-Ups.

### 3. Google sign-in on web and in both mobile apps
expected: With `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` set in the developer's own `deploy/.env`, Keycloak restarted and `MYAWARD_BOOTSTRAP_ENABLED=true` set, pressing Google on the web app and in both mobile apps creates a Google customer account and signs it in. Also check the same-email linking case. (Roadmap success criterion 1; requirement AUTH-01.)
result: blocked
blocked_by: third-party
reason: Needs the developer's Google OAuth client and a real Google account. The credentials were never read or verified by Claude, so Google sign-in has not run anywhere.

### 4. First CI run on GitHub
expected: Push of the branch starts only the path-matching workflows. A PR with one change under `web/` and one under `backend/` goes green. A commit that renames `getMe` in `contract/openapi.json` without adapting `MeController` turns `backend` and `contract-drift` red. The `ios` job on `macos-26` is green, or the fix-forward is recorded. (Roadmap success criterion 2; requirement FND-01.)
result: pass
evidence: Observed on GitHub 2026-12-26 (PR #3 and a throwaway draft PR #4, now closed with its branch deleted). (1) Green: all eight workflows (backend, web, mobile, contract-drift, images, tooling, secret-scan, ios on macos-26) ended green on f42c12d; getting there took two fix-forwards, both committed (921f7ca: unzip for the Maven wrapper checksum in the backend image build; f42c12d: no comma in two test names for Kotlin/Native); the first iOS retry was cancelled after 15 minutes waiting for a macOS runner, the second passed (run 51981749016). (2) Red drill: PR #4 changed one line, renaming the operationId getMe in contract/openapi.json without adapting MeController; backend, contract-drift, web (Typecheck), images (backend image build) and mobile all went red; the cause was reproduced locally: MeController is not abstract and does not override abstract method getMeRenamed(). (3) Path filtering: that one-line PR started backend, contract-drift, web, mobile, images, ios and secret-scan but NOT tooling, so only path-matching workflows start. The earlier all-eight runs on PR #3 are explained by pull_request paths matching against the whole PR diff, not the last commit.
notes: The red drill went red in five workflows, not two, because web, mobile and images also build from the spec; that is the intended contract gate working. The ios run of PR #4 was still queued when the PR was closed and was not waited for. Keep the macOS queue in mind: it can take 15 minutes or more to get a runner.

### 5. Real pilot receipts collected and the go/no-go re-evaluated
expected: At least 30 receipts, at least 20 of them sales, collected from the pilot company across several fiscal device vendors, shops, days and paper conditions (including copies, refunds and duplicates if available) are added as fixtures (decoded payloads only, never images). `ReceiptCorpusGateTest` then reports GO or NO-GO instead of INVALID, and `docs/receipt-discovery/GO-NO-GO.md` is updated. (Roadmap success criterion 3, first half; requirement RCPT-08, still pending.)
result: blocked
blocked_by: third-party
reason: Pilot-company access has not been arranged. The corpus has 3 receipts (2 real FBiH receipts from one shop, 1 RS TaxCore test-environment receipt), so the gate verdict is INVALID. The user recorded "go (FBiH)" on 2026-12-13 against that verdict and accepted six risks, listed in GO-NO-GO.md; Phase 3 must carry them as blockers.

## Summary

total: 5
passed: 3
issues: 0
pending: 0
skipped: 0
blocked: 2

## Gaps

None recorded. The blocked items are missing evidence, not known defects.

## Deferred Follow-Ups

- KScan on thermal paper (test 2) was proven on 3 FBiH receipts in normal light only. Still to test when receipts are available: faded and creased paper, dim light, tilted codes, and Republika Srpska TaxCore receipts. Repeat with at least 5 to 10 receipts before the pilot.
- Phase 3 scanner screen should guide the shopper (distance, hold still) because small QR codes on wide receipts needed three attempts.
- iOS projects (`iosApp-customer`, `iosApp-shopper`): not authored in Phase 1 by the user's decision on 2026-12-13. The iOS Gradle job in CI is the only iOS check until they exist.
- Review items IN-01 (production realm check cannot reject a literal fake Google client id) and IN-02 (policy for seller and device identifiers in fixtures) from `01-REVIEW.md`.
- `verifyEmail` is still false in the local realm (no SMTP locally); the `--production` validator profile fails until it is on. See `docs/KEYCLOAK-HARDENING.md`.
