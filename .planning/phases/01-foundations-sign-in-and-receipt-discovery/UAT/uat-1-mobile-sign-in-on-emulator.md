# UAT 1: mobile sign-in and role refusal on an Android emulator

**Result: PASSED on 2026-12-25** (Pixel_8 AVD, Android 17, google_apis_playstore_ps16k). Evidence is in `01-UAT.md` test 1. Kept as the repeatable procedure.

Resolves pending issue 1 of Phase 1 (test 1 in `01-UAT.md`; roadmap success criterion 1; requirement AUTH-01, mobile half). An emulator is acceptable for this test: it exercises the same system-browser sign-in (Custom Tabs, PKCE), token storage, API calls and role refusal as a phone.

**Not covered by an emulator:** the KScan test on thermal paper (test 2 in `01-UAT.md`). That one still needs a physical phone and real receipts.

## Preconditions

1. The backend, Keycloak and PostgreSQL run locally (`docs/LOCAL-RUN.md` sections 2 and 3). `deploy/.env` has `MYAWARD_BOOTSTRAP_ENABLED=true` and the three bootstrap emails and passwords (at least 12 characters, three different emails).
2. An Android Virtual Device from Device Manager in Android Studio:
   - a system image **with Google APIs or Google Play** (it contains Chrome; the apps sign in through the system browser), API 34 or higher, x86_64;
   - Windows hardware acceleration on (Windows Hypervisor Platform), otherwise it is too slow to use.
3. The Keycloak issuer must be the same address for the apps, the web app and the backend. Use `http://localhost:8080/realms/myaward`, and reverse the ports (below). Do not use `10.0.2.2`: the token `iss` would differ and the backend would answer 401.

## Steps

1. Start the emulator and wait for the home screen. Check `adb devices` lists it.
2. Forward the ports (repeat after every emulator restart):
   ```bash
   adb reverse tcp:8080 tcp:8080   # Keycloak
   adb reverse tcp:8081 tcp:8081   # backend
   ```
3. Build and install both debug apps:
   ```bash
   OIDC_ISSUER=http://localhost:8080/realms/myaward API_BASE_URL=http://localhost:8081 \
     ./gradlew :androidApp-shopper:installDebug :androidApp-customer:installDebug
   ```
4. Accounts: the Shopper account is the bootstrap shopper from `deploy/.env`. The Customer account is a new email you register yourself on the Keycloak login page (Register link). For the wrong-role tests also keep the Admin or Company bootstrap account.

## Checks (each must be observed, then written in `01-UAT.md`)

| # | App | Action | Expected |
|---|-----|--------|----------|
| 1 | Shopper | Sign in as the bootstrap shopper | Chrome opens the Keycloak page, then the app shows the shopper's own name and role "Shopper" |
| 2 | Shopper | Sign in as a customer (or as Admin/Company) | Refusal screen "This account cannot use this app" with a "Use another account" button (it ends the session and returns to login); no profile data, no crash |
| 3 | Customer | Sign in as the registered customer | The app shows the customer's own name and role "Customer" |
| 4 | Customer | Sign in as the bootstrap shopper | Refusal screen "This account cannot use this app" with "Use another account"; no crash |
| 5 | Each app | Sign out | Back at the signed-out screen; signing in again asks for credentials |
| 6 | Each app | Sign in, then force-stop the app and reopen it | The session is restored without asking for credentials |
| 7 | Each app | Stop the backend, then reopen the signed-in app | A network error with a retry, not a sign-out; start the backend and retry works |

Checks 2 and 4 are the role refusal; they must not be skipped. Note: the only production endpoint today is `GET /api/me`, which every role may call, so the refusal seen in the app is the app's role guard. The server-side refusal of a wrong role is proven by the backend's role-matrix tests (`RoleMatrixIT`), not by this emulator test.

## Evidence to record

In `UAT/01-UAT.md` set test 1 to `result: pass` only if all seven checks were seen. Write: the AVD name, Android version and system image, the date, which checks passed, and anything odd. Screenshots stay outside the repository (they show email addresses). If any check fails, set `result: issue`, quote what you saw, and set the severity.

## If something goes wrong

- **Chrome never returns to the app after sign-in:** the redirect scheme is `pl.piomin.services.myaward.shopper` or `.customer`; check that the other app is not installed with the same scheme, and that the system image has a browser.
- **401 right after a successful sign-in:** the issuer differs; the apps must be built with `http://localhost:8080/realms/myaward` and the ports reversed.
- **App cannot reach Keycloak:** the reverse was lost; run `adb reverse` again and check Keycloak at `http://localhost:8080` from the emulator's Chrome.
- **Registration is rejected on the Keycloak page:** use an email that does not already exist, and not one of the bootstrap emails.
