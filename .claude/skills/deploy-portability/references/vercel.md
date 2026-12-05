# Vercel adapter (web SPA)

Confirm details against Vercel's current documentation before use. Vercel hosts the **static build** of `web/`; it does not run the Spring backend.

## Shape

- Project root directory `web/`; framework preset Vite; install `npm ci`, build `npm run build`, output `dist/`.
- SPA fallback and the same-origin proxy are configured in `web/vercel.json` with `rewrites`:
  - `/api/(.*)` -> `https://<backend-host>/api/$1`
  - the auth paths of the IdP (Keycloak `/realms/...`, `/resources/...`) -> the IdP host, if the IdP is self-hosted and must be same-origin
  - everything else -> `/index.html`
  The backend and IdP hosts come from the deployment target, not from the source; since `vercel.json` cannot read env vars, keep one file per environment, or generate it in the build step from env, and never commit a production host that the project treats as private.
- This preserves the contract rule "no CORS" (portability contract 7). If rewrites to an external origin are not acceptable for a reason (latency, timeouts on long requests), the alternative is the nginx image on the backend's host; CORS is the last resort and needs the owner's approval.

## Variables

- `VITE_*` values are **public and baked at build time**: authority URL, client id, roles claim, API base path (`/api`). Never put a secret there.
- Per-environment values are set in Vercel's Production / Preview / Development scopes. A preview deployment must target a non-production backend and IdP.

## OIDC redirect URIs

Add the production domain and, if previews log in, the preview pattern to the `<realm>-ui` client's redirect URIs, post-logout redirect URIs and web origins. Remove the localhost entries from production realms.

## Not for Vercel

Long-running backend processes, the Keycloak server, and the database. Use Railway/another container host and Neon/another PostgreSQL.
