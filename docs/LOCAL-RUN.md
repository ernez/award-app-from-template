# Running My Award locally (version 1.0.0, Phase 1)

How a new developer starts the identity stack, the backend, the web app and an Android build from a clean checkout. Everything here is local-only: no deployment target is chosen yet (decision D-14, see `docs/PILOT-READINESS.md`).

## 1. Prerequisites

| Tool | Version | Used for |
|------|---------|----------|
| Docker (Desktop or Engine with Compose v2) | any current | PostgreSQL 18, Keycloak 26.8.2, the packaged images |
| JDK | 21 or newer (Temurin) | backend build and tests; the Gradle build also runs on it |
| Node.js | 22 (`web/.nvmrc`; at least 22.22.2) | web app, the scripts in `deploy/scripts/` |
| Android SDK with `adb` | platform and build-tools as Gradle requests | Android apps (physical phone recommended: the emulator camera does not count for scanning) |
| `gh` | any | CI work only (plan 01-12), not needed to run the app |

Ports used on the host: 5432 (PostgreSQL), 8080 (Keycloak), 9000 (Keycloak management), 8081 (backend), 8082 (packaged web), 5173 (web dev server). Free them first.

## 2. First-time setup

```bash
cp deploy/.env.example deploy/.env      # local-only placeholders; deploy/.env is git-ignored and never committed
```

`VITE_OIDC_AUTHORITY` and `VITE_OIDC_CLIENT_ID` must be present in `deploy/.env` (the example file has both): the web image build has no default for them and fails when either is empty or missing; Compose evaluates required variables of every service, also of the `app` profile when it is not selected, so the base stack (without `--profile app`) refuses to start too when either value is missing from the environment (checked with `docker compose config`); an older copy of `deploy/.env` without them needs the two lines added, the values come from `deploy/.env.example`.

Edit `deploy/.env` if you want other local values. The bootstrap passwords must be at least 12 characters and the three bootstrap emails must differ. To use "Sign in with Google" also set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`: create an OAuth client of type Web application in Google Cloud with the authorized redirect URI `http://localhost:8080/realms/myaward/broker/google/endpoint`. With them empty, Compose passes the value `unset` and the realm still imports the Google provider enabled, so the "Sign in with Google" button is shown and leads to a Google page that refuses the placeholder client; email and password sign-in is unaffected. The production profile of `deploy/scripts/validate-realm.mjs` rejects that state (`docs/KEYCLOAK-HARDENING.md`).

## 3. Start the identity stack and the backend (development mode)

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d --wait
node --env-file=deploy/.env deploy/scripts/set-backend-secret.mjs     # the realm file holds no backend secret
bash deploy/scripts/dev-backend.sh                                    # backend on http://localhost:8081
```

Keycloak is on http://localhost:8080 (the realm `myaward` is imported fresh on every `up`, because Keycloak has no volume). The backend creates the bootstrap users on first start (section 6). Stop the stack with `docker compose --env-file deploy/.env -f deploy/docker-compose.yml stop`; `down -v` also deletes the PostgreSQL data.

## 4. Web app

```bash
cd web
npm ci                  # lifecycle scripts stay off (web/.npmrc)
cp .env.example .env.local
npm run dev             # http://localhost:5173, /api is forwarded to http://localhost:8081 (one origin, no CORS)
```

`npm run dev` generates the typed client from `contract/openapi.json` first. Sign in with the Admin or Company bootstrap user. Shopper and customer accounts are not served on the web (the app shows a "not available" page with a sign-out button).

## 5. Android apps

The two apps (Customer and Shopper) are Gradle modules `androidApp-customer` and `androidApp-shopper` over the shared module. A phone cannot reach `localhost` on your computer, and the token issuer must be the same address for web, device and backend (otherwise the backend answers 401 because `iss` differs), so forward both ports over USB with `adb reverse`:

```bash
adb devices                          # the phone, with USB debugging on, is listed
adb reverse tcp:8080 tcp:8080        # Keycloak: the device sees it as localhost:8080, the same issuer as the web app
adb reverse tcp:8081 tcp:8081        # backend
OIDC_ISSUER=http://localhost:8080/realms/myaward API_BASE_URL=http://localhost:8081 \
  ./gradlew :androidApp-shopper:installDebug :androidApp-customer:installDebug
```

`OIDC_ISSUER`, `API_BASE_URL` and `VERSION_CODE` (default 1) are read by Gradle at build time; the values above are the debug defaults. Debug builds use cleartext HTTP to localhost only; release builds block cleartext. The apps appear as modules once their directories exist, so a checkout that predates the app plans builds only `shared`.

**iOS is not built or tested on this machine.** The iOS targets need macOS and Xcode; the CI substitute is the macOS job in `.github/workflows/ios.yml` (see `docs/CI.md`). Anything iOS is "not run" locally and must be checked from the CI run.

## 6. Bootstrap users and signing in

With `MYAWARD_BOOTSTRAP_ENABLED=true` and `MYAWARD_BOOTSTRAP_*` set in `deploy/.env` (the example file has both), the backend creates one user per role on first start, idempotently. Without `MYAWARD_BOOTSTRAP_ENABLED=true` the bootstrap does nothing (it logs a warning when accounts are configured), so a stray set of variables in another environment creates no account. Staff users never hold the `customer` role.

The bootstrap only ever manages accounts it created itself (they are members of the realm group `backend-provisioned`). A user that already exists under a bootstrap email but was not created by the backend, for example one registered on the open login page, is never given a role and keeps its password: startup stops with a message that names the role. Delete that account in the Keycloak console (or use another email) and start again. If you copied `deploy/.env` before this setting existed, add `MYAWARD_BOOTSTRAP_ENABLED=true` to it.

| Role | Variables | Signs in on |
|------|-----------|-------------|
| Admin | `MYAWARD_BOOTSTRAP_ADMIN_EMAIL` and `_PASSWORD` | web app (http://localhost:5173 or the packaged web on 8082) |
| Company | `MYAWARD_BOOTSTRAP_COMPANY_EMAIL` and `_PASSWORD` | web app |
| Shopper | `MYAWARD_BOOTSTRAP_SHOPPER_EMAIL` and `_PASSWORD` | Shopper Android app |
| Customer | none: customers register themselves on the Keycloak login page, or sign in with Google | Customer Android app |

Open the app, choose sign in, and enter the email and password from `deploy/.env` on the Keycloak page. A role signing in on the wrong surface gets a "not available" message, not a crash.

## 7. Packaged images (Compose `app` profile)

The backend and web images are built from the repository root and run beside PostgreSQL and Keycloak, configured only by environment variables:

```bash
docker compose --env-file deploy/.env -f deploy/docker-compose.yml --profile app up -d --build --wait
node --env-file=deploy/.env deploy/scripts/smoke-app.mjs     # backend, bootstrap users, web headers and proxy
docker compose --env-file deploy/.env -f deploy/docker-compose.yml --profile app stop
```

A one-shot `keycloak-init` service applies the backend client secret before the backend starts, so no manual step is needed. The backend is then on http://localhost:8081 and the packaged web app on http://localhost:8082 (nginx proxies `/api/` to the backend; the browser sees one origin). The images run as non-root users and contain no `.env` file and no secret. To use another project name (for example to keep a separate set of volumes), add `-p <name>`.

Other smoke scripts: `node --env-file=deploy/.env deploy/scripts/smoke-stack.mjs` (Keycloak realm, with the base stack running) and `node deploy/scripts/validate-realm.mjs`.

## 8. Tests, checks and thresholds

| Stack | Command | Threshold |
|-------|---------|-----------|
| Backend (`backend/`) | `cd backend && ./mvnw verify` (integration tests need Docker: Testcontainers starts PostgreSQL 18 and Keycloak) | 80 percent line coverage (JaCoCo) |
| Shared Kotlin (`shared/`) | `./gradlew :shared:jvmTest :shared:koverVerify` | 70 percent (Kover) |
| Web (`web/`) | `cd web && npm run lint && npm run format:check && npm run typecheck && npm run test:coverage` | 70 percent (Vitest) |
| Web end to end | `cd web && npm run e2e` (Playwright, needs the stack) | none |
| Deploy scripts | `node --test "deploy/scripts/*.test.mjs"` | none |
| No secret committed | `node deploy/scripts/check-no-secrets.mjs` | no finding |

Receipt discovery (collecting and decoding real fiscal receipts, RCPT-08) has its own kit: `docs/receipt-discovery/README.md`.

## 9. Environment variables

"Secret" means: never commit it, never print it, take it from a secret store outside local development. The values in `deploy/.env.example` are public local placeholders.

| Variable | Owner | Secret | Meaning |
|----------|-------|--------|---------|
| `POSTGRES_DB`, `POSTGRES_USER` | Compose | no | database name and user of the local PostgreSQL |
| `POSTGRES_PASSWORD` | Compose | yes | password of that user |
| `KC_BOOTSTRAP_ADMIN_USERNAME` | Keycloak | no | master-realm console admin (local) |
| `KC_BOOTSTRAP_ADMIN_PASSWORD` | Keycloak | yes | its password |
| `MYAWARD_BACKEND_CLIENT_SECRET` | Compose, Keycloak | yes | secret of the service-account client `myaward-backend`; applied after realm import by `set-backend-secret.mjs` |
| `GOOGLE_CLIENT_ID` | Keycloak | no | Google OAuth client id (empty: the provider is still imported enabled with the value `unset`; the Google button then reaches a Google error page, email and password sign-in works) |
| `GOOGLE_CLIENT_SECRET` | Keycloak | yes | Google OAuth client secret (empty: imported as `unset`, see `GOOGLE_CLIENT_ID`) |
| `PORT` | backend | no | listen port (default 8081) |
| `DB_URL` | backend | no | JDBC URL |
| `DB_USERNAME` | backend | no | database user |
| `DB_PASSWORD` | backend | yes | database password |
| `OIDC_ISSUER` | backend | no | public issuer the token `iss` must equal; identical for web, device and API |
| `JWK_SET_URI` | backend | no | where the backend fetches signing keys (may be a container-internal address) |
| `OIDC_AUDIENCE` | backend | no | required token audience (default `myaward-api`) |
| `KEYCLOAK_ADMIN_URL` | backend | no | base URL of the Keycloak admin API |
| `KEYCLOAK_REALM` | backend | no | realm name (default `myaward`) |
| `KEYCLOAK_ADMIN_CLIENT_ID` | backend | no | admin client (default `myaward-backend`) |
| `KEYCLOAK_ADMIN_CLIENT_SECRET` | backend | yes | the client's secret (same value as `MYAWARD_BACKEND_CLIENT_SECRET`) |
| `MYAWARD_BOOTSTRAP_ENABLED` | backend | no | `true` switches the first-user bootstrap on; default `false` (local stack only) |
| `MYAWARD_BOOTSTRAP_ADMIN_EMAIL`, `_COMPANY_EMAIL`, `_SHOPPER_EMAIL` | backend | no | first users' emails (all three roles distinct; unset skips the role) |
| `MYAWARD_BOOTSTRAP_ADMIN_PASSWORD`, `_COMPANY_PASSWORD`, `_SHOPPER_PASSWORD` | backend | yes | their passwords (at least 12 characters) |
| `BACKEND_URL` | web image (run time) | no | where nginx forwards `/api/`, no path |
| `KEYCLOAK_URL` | web image (run time) | no | where nginx forwards `/realms/` and `/resources/`, no path |
| `KEYCLOAK_PUBLIC_URL` | web image (run time) | no | Keycloak origin the browser may contact (CSP `connect-src`) |
| `NGINX_RESOLVER` | web image (run time) | no | optional; DNS server(s), space separated, that nginx uses to resolve `BACKEND_URL` and `KEYCLOAK_URL` at request time. When unset or empty, `web/docker-entrypoint.d/16-resolver.envsh` fills it at container start with the `nameserver` entries of the container's own `/etc/resolv.conf` (IPv6 addresses in brackets), and the container exits with an error if that file lists none. Compose sets nothing, so the default applies. On another host (for example Kubernetes) set it explicitly, for example `10.0.0.2` |
| `VITE_OIDC_AUTHORITY` | web (build time) | yes (build argument, no default) | public issuer baked into the bundle; public by design. The image build fails when it is empty or missing |
| `VITE_OIDC_CLIENT_ID` | web (build time) | yes (build argument, no default) | public client id (`myaward-ui`). The image build fails when it is empty or missing |
| `OIDC_ISSUER`, `API_BASE_URL`, `VERSION_CODE` | Android Gradle build | no | build-time inputs of the apps (same names as the backend's `OIDC_ISSUER`, different consumer) |

## 10. Troubleshooting

- **401 from the backend after a successful sign-in.** The issuer differs. The token `iss` is the address the client used to reach Keycloak; the backend compares it with `OIDC_ISSUER`. Use `http://localhost:8080/realms/myaward` everywhere (web, `adb reverse` on the device, backend) and fetch keys over `JWK_SET_URI`.
- **Android cannot reach the stack.** `adb reverse` forwards are lost when the cable is unplugged or `adb` restarts; run both commands again. `adb reverse --list` shows them.
- **Cleartext HTTP blocked.** Only debug builds allow cleartext to localhost. A release build needs an https issuer and API address.
- **The Keycloak login page shows a Register link, also for the Admin web.** Known and tracked in `docs/PILOT-READINESS.md` (item 4): self-registration is visible on every client. A stranger can create only a `customer` account, which the web app refuses.
- **Backend does not start with a bootstrap message.** An email without a password (or the reverse), a password under 12 characters, an email without `@`, or one email for two roles stops startup; the message names the role. Nothing is created on a misconfiguration. The same happens when an account with a bootstrap email already exists that the backend did not create (see section 6); nothing is changed on it.
- **`up --wait` says the backend is unhealthy.** Read `docker compose --env-file deploy/.env -f deploy/docker-compose.yml --profile app logs backend`. The usual cause is a wrong `MYAWARD_BACKEND_CLIENT_SECRET` (`keycloak-init` and the backend must see the same value) or a port already in use.
- **Playwright or integration tests cannot find Docker.** Start Docker first; Testcontainers needs the daemon.
