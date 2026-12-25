---
status: partial
phase: 01-foundations-sign-in-and-receipt-discovery
source: [01-01-SUMMARY.md .. 01-16-SUMMARY.md, 01-VERIFICATION.md]
started: 2026-12-25T00:00:00Z
updated: 2026-12-25T00:00:00Z
---

# Phase 1 acceptance: why the phase is not closed

All 16 plans are executed and committed, and every check that can run on the Windows development machine passes (backend, shared, web, Android debug builds, deploy and CI scripts, web e2e). Phase 1 cannot be closed yet because four of the five checks below are still blocked: they need a physical phone, an external service or real pilot data (test 1, on an emulator, passed on 2026-12-25). None of them is a code defect. Details and evidence are in `01-VERIFICATION.md` (section "Human verification required") and `docs/receipt-discovery/GO-NO-GO.md`.

Do not mark these passed from a build or a unit test. Each one needs the observation written under "expected".

## Current Test

number: 2
name: KScan decodes real receipts from thermal paper (decision D-11)
expected: |
  See test 2 below.
awaiting: a physical Android phone with a camera and real receipts

## Tests

### 1. Mobile sign-in and role refusal on an Android emulator (both apps)
expected: Follow `UAT/uat-1-mobile-sign-in-on-emulator.md` (an emulator is enough for this test; decided 2026-12-25). Install both debug APKs built with `OIDC_ISSUER` and `API_BASE_URL` set, with `adb reverse` for ports 8080 and 8081. In the Shopper app a shopper signs in and sees own name and role; a customer account is refused. In the Customer app a customer signs in and sees own name and role; a shopper account is refused. Sign out works, and the session is restored after the app is killed. Record the emulator name, Android version and system image. (Roadmap success criterion 1; requirement AUTH-01, which was re-opened for this reason.)
result: pass
evidence: Run 2026-12-25 by Claude (driven with adb, screenshots read and judged one by one). Emulator `Pixel_8` (Pixel 8 AVD), Android 17 (API 37), system image `system-images;android-37.2;google_apis_playstore_ps16k;x86_64`, Chrome Custom Tabs. Stack: packaged backend (Compose `app` profile, throwaway env outside the repo, bootstrap enabled), Keycloak 26.8.2, PostgreSQL 18; apps built with `OIDC_ISSUER=http://localhost:8080/realms/myaward`, `API_BASE_URL=http://localhost:8081`, ports reversed with `adb reverse`. Check 1 PASS (Shopper app: bootstrap shopper shows name "Bootstrap Shopper", role Shopper). Check 2 PASS (Shopper app: bootstrap admin, bootstrap company and a newly registered customer each got "This account cannot use this app / This app is for Shoppers." with a "Use another account" button; no profile data, no crash; the button leads to a fresh Keycloak login). Check 3 PASS (Customer app: the registered customer shows name "Uat Customer", role Customer). Check 4 PASS (Customer app: bootstrap shopper got "This app is for Customers." with "Use another account"). Check 5 PASS (Sign out in both apps returned to the signed-out screen; signing in again showed the Keycloak credentials form). Check 6 PASS (force-stop and reopen restored the profile without credentials, both apps). Check 7 PASS (backend container stopped, app force-stopped and reopened: "Could not reach the server. Check your connection and try again." with "Try again", still signed in; backend restarted, "Try again" showed the profile again, both apps). No FATAL EXCEPTION in logcat during the run.
notes: The refusal screen wording differs from the checklist text ("not available" / "sign-out button"): the app says "This account cannot use this app" and the button is "Use another account"; it ends the session, so it serves as the sign-out. Not covered: Google sign-in (test 3), thermal-paper scanning (test 2), iOS. The first emulator boot restored a stale quick-boot snapshot whose system server died (adb showed `Can't find service: package`); a cold boot with `-no-snapshot` fixed it. That is an emulator quirk, not an app defect.

### 2. KScan decodes real receipts from thermal paper (decision D-11)
expected: In the Shopper app's scanner test screen on a physical Android phone, scan each real receipt from paper (varied light, creased paper) and record the result per receipt. If KScan fails reliably, build the CameraX plus ML Kit fallback behind the `QrScanner` interface. (Roadmap success criterion 3, second half.)
result: blocked
blocked_by: physical-device
reason: Needs a physical phone with a camera and real thermal-paper receipts; an emulator cannot judge thermal paper, so test 1 does not cover it. The three fixtures were decoded offline with zxing-cpp from photos, not by KScan on a device.

### 3. Google sign-in on web and in both mobile apps
expected: With `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` set in the developer's own `deploy/.env`, Keycloak restarted and `MYAWARD_BOOTSTRAP_ENABLED=true` set, pressing Google on the web app and in both mobile apps creates a Google customer account and signs it in. Also check the same-email linking case. (Roadmap success criterion 1; requirement AUTH-01.)
result: blocked
blocked_by: third-party
reason: Needs the developer's Google OAuth client and a real Google account. The credentials were never read or verified by Claude, so Google sign-in has not run anywhere.

### 4. First CI run on GitHub
expected: Push of the branch starts only the path-matching workflows. A PR with one change under `web/` and one under `backend/` goes green. A commit that renames `getMe` in `contract/openapi.json` without adapting `MeController` turns `backend` and `contract-drift` red. The `ios` job on `macos-26` is green, or the fix-forward is recorded. (Roadmap success criterion 2; requirement FND-01.)
result: blocked
blocked_by: third-party
reason: The branch is pushed (as of 2026-12-15) but no result has been recorded. The workflows are linted and policy-checked locally; the local drift drill caught all four breakages, but no workflow has been observed running on GitHub, and the iOS job has never run on any machine. The GitHub MCP token also has to be fixed before Claude can read PR results.

### 5. Real pilot receipts collected and the go/no-go re-evaluated
expected: At least 30 receipts, at least 20 of them sales, collected from the pilot company across several fiscal device vendors, shops, days and paper conditions (including copies, refunds and duplicates if available) are added as fixtures (decoded payloads only, never images). `ReceiptCorpusGateTest` then reports GO or NO-GO instead of INVALID, and `docs/receipt-discovery/GO-NO-GO.md` is updated. (Roadmap success criterion 3, first half; requirement RCPT-08, still pending.)
result: blocked
blocked_by: third-party
reason: Pilot-company access has not been arranged. The corpus has 3 receipts (2 real FBiH receipts from one shop, 1 RS TaxCore test-environment receipt), so the gate verdict is INVALID. The user recorded "go (FBiH)" on 2026-12-13 against that verdict and accepted six risks, listed in GO-NO-GO.md; Phase 3 must carry them as blockers.

## Summary

total: 5
passed: 1
issues: 0
pending: 0
skipped: 0
blocked: 4

## Gaps

None recorded. The blocked items are missing evidence, not known defects.

## Deferred Follow-Ups

- iOS projects (`iosApp-customer`, `iosApp-shopper`): not authored in Phase 1 by the user's decision on 2026-12-13. The iOS Gradle job in CI is the only iOS check until they exist.
- Review items IN-01 (production realm check cannot reject a literal fake Google client id) and IN-02 (policy for seller and device identifiers in fixtures) from `01-REVIEW.md`.
- `verifyEmail` is still false in the local realm (no SMTP locally); the `--production` validator profile fails until it is on. See `docs/KEYCLOAK-HARDENING.md`.
