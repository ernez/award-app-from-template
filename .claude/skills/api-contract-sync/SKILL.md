---
name: api-contract-sync
description: CROSS-STACK - the OpenAPI contract (contract/openapi.json) shared by the Spring Boot backend, the Kotlin Multiplatform mobile clients and the web SPA. Use when a change touches the contract, a DTO or error code, authentication/Keycloak clients, or when a client is generated, regenerated or consumes an endpoint. Covers contract-change flow across all stacks and the rules specific to non-browser (mobile) clients.
metadata:
  version: "1.0.0"
  domain: cross-stack
  role: guide
  scope: contract
---

# API Contract Sync

The OpenAPI contract is the only interface between the backend and every client. The server side of the contract (the spec-first backend setup with the OpenAPI Generator Maven plugin and controllers implementing the generated interfaces, error codes, versioning, Keycloak realm) is defined in `spring-boot` → `references/ui-contract.md`; this skill defines how clients stay in sync and what differs for mobile.

## Source of Truth

- `contract/openapi.json` at the repository root is hand-written, committed, and the source of truth for every stack (spec-first). Nothing generates it from controllers: the backend generates its Spring interfaces and DTOs from it, each client generates its client from it, no client works around it, and nobody edits generated code.
- If the project has `docs/API-CONTRACT.md` / `docs/DEPLOY-CONVENTION.md` they win over every skill.
- The contract version (`info.version`) is the backend Maven version. A contract change bumps it (PATCH compatible fix, MINOR backward-compatible addition, MAJOR breaking). `info.version` is kept equal to the backend Maven version and asserted by a backend test (`ui-contract.md` section 2).

## Change Flow (who does what)

1. **Spec and backend** (`spring-boot-engineer`): edit `contract/openapi.json` first (this is the contract change), bump `info.version`, lint the spec; then regenerate the backend interfaces and DTOs (the compile errors are the migration list), adapt the controllers, add or update backend tests. State in the report: endpoints/schemas added, changed, removed, and whether it is breaking.
2. **Clients** (`kmp-engineer`, `web-spa-engineer`): regenerate the client from the changed spec (TypeScript via hey-api, Kotlin via OpenAPI Generator `multiplatform`), fix the compile errors this surfaces (these are the migration list), adapt UI and tests. Never hand-edit generated code.
3. **Verification:** spec lint, backend `./mvnw verify`, web typecheck/test/build, KMP `:shared` tests. A contract change is not done until every client compiles against it.
4. **Breaking change:** introduce it as MAJOR; mobile apps in the field cannot be updated instantly, so prefer an additive change plus a deprecation period (`deprecated: true` in the contract) and remove it only when the minimum supported app version no longer uses it.

When planned through GSD, a phase that changes the contract must list the client regeneration tasks as dependent tasks in the same phase or in an explicitly later phase, never as an unplanned follow-up. The spec edit is the first task, the backend regeneration the second, and the client regeneration comes after.

## Rules That Hold for Every Client

- Generated code is output, not source: generated into a build directory or a dedicated, clearly named module; ignored by lint and by review (review the contract diff instead). The backend's generated Spring interfaces and DTOs under `target/generated-sources` are the same kind of output: never committed, never hand-edited, reviewed through the spec diff.
- Errors are RFC 9457 Problem Details with the fixed `FieldError` codes of `ui-contract.md` section 3. Clients map the `code` values, never the English `detail` text, to user messages.
- Updates use `PUT` with the required `version`; a 409 means somebody else changed the record, so the client reloads and offers the merge, it does not retry blindly.
- Lists are `PagedModel`; relations are `Reference {id, label}`; filters are query parameters. Clients do not assume sort or page size beyond the contract.
- Roles come from the token (`realm_access.roles`: `admin`, `company`, `shopper`, `customer`); the client hides what a role cannot do, the server decides.

## Mobile (Kotlin Multiplatform) Differences

The browser rules in `ui-contract.md` assume one origin and relative URLs. A mobile app is a separate origin with no relative URLs, so:

| Topic | Browser SPA | Mobile client |
|-------|-------------|---------------|
| Base URL | relative `/api` | absolute `https://<public-host>/api`, one build-time or remote-config value per environment; never hardcode a host in shared code |
| CORS | none (same origin) | not applicable (native HTTP); do not add CORS to the API for mobile |
| OIDC client | `myaward-ui` (public, PKCE, `/*` redirect, roles `admin` and `company`) | two separate public clients, one per app: `myaward-customer` (role `customer`) and `myaward-shopper` (role `shopper`). PKCE `S256`, exact redirect URIs `<app-scheme>://oauth/callback` (custom scheme `pl.piomin.services.myaward.customer` / `.shopper`) or a verified app link / universal link, no wildcard, no implicit/password flow. Each client is scope-mapped to its own role only (`fullScopeAllowed` false), the app also checks the role claim and refuses a user of the wrong role, and the server enforces roles regardless |
| Realm paths | through the UI host's nginx | the same public host (`/realms/<realm>/`), so the issuer is identical to the one the API validates |
| Token storage | in memory | Keychain / Keystore backed secure storage |
| Contract client | generated TypeScript + Zod | generated Kotlin client on Ktor (`kotlinx.serialization`) in the shared module |

- The `myaward-customer` and `myaward-shopper` clients live in `deploy/keycloak/myaward-realm.json` (it holds no host or secret value; the redirect scheme is not a secret).
- Keycloak builds the token issuer from the host the app used; mobile must call Keycloak through the same public host as the web SPA, otherwise `iss` validation fails.
- Mobile is not always online: the shared module treats network errors, 401 (refresh once, then sign out) and 409 as normal results (sealed result type), not exceptions leaking to the UI.

## Generating the Kotlin Client

Pick one generator per project, record it in `CLAUDE.md`, and do not mix. This project uses OpenAPI Generator 7.28.0 `kotlin`, `library=multiplatform`:

- OpenAPI Generator `kotlin` generator, `library=multiplatform` (Ktor + kotlinx.serialization), wired as a Gradle task that runs before compilation of the `:shared:api` module; or
- a hand-written thin Ktor client over generated models only, when the generated API surface is too heavy.

Keep the generator version pinned in the version catalog, the spec path in one Gradle property (`../contract/openapi.json`), and the output in `build/generated` so it is never committed unless the team decides otherwise (then CI verifies it is current).
For the web SPA use the generator named in the UI repo (`web-spa-conventions`).

## Checks Before Finishing a Contract Change

- [ ] `contract/openapi.json` edited first (spec-first), spec lint passes, `info.version` bumped
- [ ] Backend regenerated from the spec, controllers implement the generated interfaces, backend tests pass (drift-check test included if the project keeps one)
- [ ] KMP `:shared` regenerated, compiles, tests pass (JVM/Android target locally; iOS in CI on macOS)
- [ ] Web SPA regenerated, typecheck/lint/tests pass
- [ ] Keycloak realm file updated if roles, scopes or clients changed, with no host or secret in it
- [ ] Breaking changes called out in the README / release notes
