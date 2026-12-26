# Phase 01 web end-to-end tests

Files: `web/e2e/auth-states.spec.ts` (12 tests), `web/e2e/helpers.ts` (shared sign-in helpers). `web/e2e/signin.spec.ts` is unchanged (5 tests).
Credentials only from E2E_* variables: E2E_ADMIN_*, E2E_COMPANY_*, E2E_CUSTOMER_* (new); a test without its variables is skipped. No production code changed.

## Tests added

| ID | Test | Positive / negative |
|----|------|---------------------|
| E1 | Company signs in, sees own email, a filled Name row and the Company role (not Administrator); a second test shows Admin sees Administrator and not Company | both |
| E2 | Customer account (self-registered through the Keycloak Register form by the helper when unknown, otherwise signs in) lands on "Not available": no heading "Your profile", no definition list, no role label | negative |
| E3 | Clean visit shows no alert (control); `/?error=access_denied&error_description=...&state=...` shows exactly one localized alert, the query string is stripped, and after reload there is no alert (WR-01) | both |
| E4 | `/api/me` aborted: localized network error plus "Try again", no profile; unroute and retry shows the profile; 401 returns to the sign-in page (IN-04: no message, asserted as such in a comment); 403 shows the forbidden message and stays signed in | both |
| E5 | Switch to Bosnian: heading "Prijava", intro, Google button, group "Jezik", `html lang=bs`, no English intro; back to English; signed-in profile in Bosnian ("Vaš profil", "Uloga", "Odjava"); a `bs-BA` browser starts in Bosnian | both |

All strings come from `web/src/i18n/en.json` and `bs.json`.

## RED-GREEN evidence (temporary mutation, file restored afterwards; `git status` shows no src change)

| Test | Mutation | Failure observed |
|------|----------|------------------|
| E3 | `AuthRoot.tsx`: `if (error && false)` (cleanup never runs) | search expected `""`, received `?error=access_denied&error_description=denied&state=not-a-real-state` |
| E4 network | `client.ts`: network failure classified as `unknown` | alert text was "Something went wrong. Please try again." instead of the network message |
| E4 401 | `client.ts`: `removeUser()` removed from the 401 interceptor | sign-in button not found (user stays on the profile screen) |
| E1 | `ProfilePage.tsx`: email row never rendered | email text not found |
| E2 | `RoleGuard.tsx`: always renders children | "Not available" heading not found. (First attempt, adding `customer` to the allowed roles in `App.tsx`, did NOT fail the test: see gap 1.) |
| E5 | `App.tsx`: language button always switches to `en` | Bosnian heading not found |
The E4 403, retry, Admin role, Bosnian profile and `bs-BA` tests were not mutated individually.

## Run results

- Stack: Compose `app` profile, project `myaward-e2e`, scratch env outside the repo (copy of `deploy/.env.example`, bootstrap enabled). `deploy/.env` never read. Stack removed afterwards (`down -v` on that project only).
- `npm run lint`, `format:check`, `typecheck`, `test:coverage` (9 files, 64 tests, 99.18 percent statements), `build`: all pass.
- `npm run e2e` (Vite dev server on 5173 against the packaged backend 8081 and Keycloak 8080): 17 passed, 0 failed, 0 skipped. `check-no-secrets.mjs` was run (see commit notes).

## Gaps and notes

1. A self-registered customer's token for the web client `myaward-ui` apparently carries no `customer` role (roles are scoped per client), so the web guard shows "Not available" because the roles list is empty, not because `customer` is rejected. E2 therefore proves "a customer sees no profile", not "a token with the customer role is refused". The latter is covered by the Vitest `RoleGuard` tests.
2. IN-04 (401 returns to sign-in with no message) is asserted as current behaviour; flip the assertion when a message is added.
3. The packaged web image on 8082 was not the e2e target; the specs ran against the Vite dev server (same code), as `playwright.config.ts` does by default. Set `E2E_BASE_URL` to target the image.
4. Chromium only; no CI wiring added (not requested).
