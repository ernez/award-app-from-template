---
name: web-spa-conventions
description: WEB SPA ONLY - conventions for the TypeScript single-page web UI (React + Vite, client and forms generated from the OpenAPI contract, OIDC login, nginx image). Use for any *.ts, *.tsx, package.json, vite config or web/ work, and when the UI consumes the backend contract. Not for the Spring Boot backend or Kotlin Multiplatform code.
metadata:
  version: "1.0.0"
  domain: web
  role: guide
  scope: conventions
---

# Web SPA Conventions

The web SPA follows the template it was created from (for example crud-ui-blueprint). **The UI repo's or module's own `CLAUDE.md`, `docs/API-CONTRACT.md` and `docs/DEPLOY-CONVENTION.md` win over this file**; this skill only fixes the harness-level rules so the SPA coexists with the backend and the mobile clients. Backend rules are in `spring-conventions`, mobile in `kmp-conventions`, the contract in `api-contract-sync`.

## Layout

In a monorepo the SPA is the `web/` module (own `package.json`, lockfile, Dockerfile, `nginx.conf`); in a separate repo it is the repo root. It reads `../contract/openapi.json` (monorepo) or the path in `CONTRACT_SOURCE` (`.env`), never a copy that someone edited.

## Mandatory Rules

- **TypeScript strict** (`strict: true`, no implicit `any`); no `@ts-ignore` without an explanatory comment and an issue link; `unknown` over `any` at boundaries.
- **Generated client, types, and validation come from the contract.** Never hand-write an endpoint type, a request body type or a validation rule that the contract already states; regenerate (`api-contract-sync`) and fix compile errors. Generated files are not edited and are excluded from lint and review.
- **Server state** through the generated hooks/data-fetching layer (cache, retry, invalidation); no `fetch` scattered through components; one HTTP wrapper adds the bearer token and maps Problem Details.
- **Errors:** map the fixed `FieldError` `code` values to localized messages; never display the server `detail` text; a 409 on update means reload and show the conflict, not silent retry.
- **Auth:** OIDC Authorization Code + PKCE (library as the template provides); tokens in memory, not `localStorage`; roles from `realm_access.roles`; role checks hide UI only, the server enforces.
- **Config:** only public `VITE_*` values reach the bundle (`VITE_OIDC_AUTHORITY`, `VITE_OIDC_CLIENT_ID`, ...); no secret, no hardcoded host; relative `/api` base so there is no CORS.
- **Components:** function components and hooks; no business rules in JSX; accessible by default (labels, roles, keyboard, focus, contrast); no `dangerouslySetInnerHTML` with untrusted input.
- **i18n:** every visible string through the translation catalog (`en` default, `pl` when the template has it); no string concatenation for sentences; dates and numbers through `Intl`.
- **Lint/format/types in CI:** ESLint, Prettier (or the template's tool), `tsc --noEmit`; warnings do not accumulate.
- **Dependencies:** lockfile committed; `npm ci` in CI; add a dependency only when the platform or existing libraries cannot do it; no unreviewed postinstall scripts.
- **Tests:** unit/component tests with Vitest + Testing Library (or the template's runner), end-to-end with Playwright against the Docker Compose stack; positive and negative cases (validation errors, 401/403/404/409, empty and loading states).
- **Build/deploy:** `npm run build` output is static files, host-neutral (`deploy-portability`). Served either by an nginx image that proxies `/api/`, the health endpoints and the realm paths (`docker-expert`), or by a static host such as Vercel whose rewrites do the same forwarding (`references/vercel.md`). The browser always sees one origin: no CORS and no backend URL in the bundle. `VITE_*` values are public and baked at build time, never secrets.

## Commands (typical; use the scripts the project defines)

```
npm ci
npm run lint && npx tsc --noEmit
npm test            # unit/component
npm run build
npx playwright test # e2e, needs the Compose stack
```

## Anti-Patterns

Hand-edited generated code; types copied from the API by hand; tokens in `localStorage`; `any` to silence the compiler; fetching in `useEffect` instead of the data layer; server error text shown to the user; feature flags or hosts baked into the bundle.
