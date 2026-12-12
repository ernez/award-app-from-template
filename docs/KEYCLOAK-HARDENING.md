# Keycloak realm hardening and the local-only exceptions

`deploy/keycloak/myaward-realm.json` is imported by every environment, and it is written for the local Compose stack, which has no mail server. This note lists what the file enforces everywhere, what it deliberately does not enforce locally, and how a non-local environment closes the gap. The check is `deploy/scripts/validate-realm.mjs` (tests: `deploy/scripts/validate-realm.test.mjs`).

## Enforced in every environment (validated by `node deploy/scripts/validate-realm.mjs`)

| Setting | Value | Why |
|---------|-------|-----|
| `revokeRefreshToken`, `refreshTokenMaxReuse` | `true`, `0` | The three public clients hold refresh tokens on phones and in browsers. Each refresh token works once; replaying a used one is refused (integration test `IdentityAdminIT.aRefreshTokenWorksOnceAndItsReplayIsRefused`). |
| `ssoSessionIdleTimeout`, `ssoSessionMaxLifespan` | 7 days, 30 days | A stolen session does not live forever. The validator caps them at 30 and 90 days. |
| `passwordPolicy` | `length(12) and notUsername and notEmail` | Customers register themselves on the Keycloak page. 12 is the same minimum the bootstrap enforces (`BootstrapRunner.MIN_PASSWORD_LENGTH`). Integration test: `IdentityAdminIT.realmRejectsAPasswordShorterThanTheBootstrapRuleAndAcceptsOneThatMeetsIt`. |
| group `backend-provisioned` | present, no roles | Marks the accounts the backend created. The backend only reconciles roles of marked accounts, so a pre-registered account is never elevated (review CR-02). |

## Local-only exception: `verifyEmail` is `false`

**Residual risk (review WR-03, not fixed in the realm file).** Registration is open and `verifyEmail` is `false`, so anyone can register an address they do not own, for example `victim@gmail.com`, with their own password. If the real owner later signs in with Google, Keycloak's first-broker-login flow offers to link the Google identity to that existing same-email account, and the result is an account whose password the attacker knows. The identity provider keeps `trustEmail` at `false`, which forces a verification step on linking but does not remove the attacker's password.

The same missing proof is what the pre-registration attack on staff emails relied on. The backend no longer elevates such an account (CR-02), but customer accounts remain exposed to the Google linking path.

**Why it is not simply switched on.** With `verifyEmail: true` every self-registered user is sent a verification mail. The local stack has no SMTP server, so no customer could finish signing in, which would break the local sign-in flows and the integration tests that register users. Accounts created by the backend are created with a verified email and are not affected.

**What is in place.**

- `validateRealm(realm, { production: true })`, or `node deploy/scripts/validate-realm.mjs --production <realm file>`, additionally requires `verifyEmail: true`, a configured `smtpServer` and `sslRequired` of `external` or `all`. Run against the committed local file it fails on purpose (tests in `validate-realm.test.mjs`); this shows the gap in a runnable form.
- Before any non-local deployment: copy the realm file, set `verifyEmail` to `true`, add an `smtpServer` block (host, port, from, and the credentials as `${...}` placeholders, never literals), run `node deploy/scripts/validate-realm.mjs --production <that file>` and import that file. Do the same for the first-broker-login flow check: sign in with Google against an address that has an unverified password account and confirm linking requires the mail verification.

**Not yet done.** No second realm file or CI step applies the production profile, because the hosting target is undecided (D-14). The profile is a gate to run when that decision is made, and it still needs a person to wire it into the deployment.

## Other local-stack notes

- Compose publishes every service on `127.0.0.1` only (`deploy/docker-compose.yml`). The default credentials in `deploy/.env.example` are public values and must never be used on a reachable host.
- Keycloak runs in `start-dev` mode locally. A real environment runs `start` behind TLS.
