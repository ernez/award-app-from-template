---
name: deploy-portability
description: CROSS-STACK / PLATFORM-NEUTRAL - how to deploy and operate the backend, web SPA and database without binding the code to one hosting platform (Railway, Vercel, Neon or other managed Postgres, Kubernetes/OpenShift, a VM). Use for any deployment, hosting, CI/CD, Dockerfile, environment variable, health check, managed database, same-origin proxy or "where do we host this" work. Defines the portability contract every target must meet and points to one adapter reference per platform.
---

# Deployment portability

The application must run on any host that can run a container (or a JAR), serve static files and reach a PostgreSQL URL. Hosting is a **decision per product**, recorded in `CLAUDE.md` under "Deployment target". Never assume Kubernetes, and never write platform names into application code.

## 1. Find the target first

1. Read `CLAUDE.md` "Project coordinates / Deployment target" (backend host, database, web host, auth provider, CI, registry).
2. A value still `<unset>`: propose a default from section 6, state the assumption, and ask for confirmation before creating platform files. Do not create files for several platforms "just in case".
3. Load only the adapter reference for the chosen target. Targets can differ per component (for example backend on Railway, database on Neon, web on Vercel).

## 2. Portability contract (applies to every target)

| # | Rule | Why |
|---|------|-----|
| 1 | **One artifact per component:** backend = OCI image (Dockerfile or buildpack) built from the same sources everywhere; web = static `dist/`; mobile = signed app bundle, never hosted by us | the host only chooses where it runs |
| 2 | **Configuration only from environment variables**, with local defaults (`${VAR:default}`). Nothing in the image or repo names a host, domain, registry, project or secret | same artifact in every environment |
| 3 | **Listen on `${PORT:8080}`** (`server.port=${PORT:8080}`); platforms that inject `PORT` then work unchanged | Railway, Cloud Run, Heroku-style hosts |
| 4 | **Health endpoints** `/actuator/health/liveness` and `/readiness` are the only contract with the platform's health check; configure the path per platform | restart and traffic gating |
| 5 | **Database = a standard PostgreSQL JDBC URL** from env. Flyway migrates at startup over a *direct* (non-pooled) connection; the app may use a pooled one (see `references/neon.md`) | managed or serverless Postgres, no vendor SDK |
| 6 | **Stateless backend:** no local files that matter, logs to stdout, graceful shutdown on `SIGTERM` | restarts and scale-out |
| 7 | **Same origin for the browser:** the web SPA calls `/api/...` and the realm/auth paths on its own host; the host's proxy or rewrite forwards them to the backend (and IdP). The mechanism is platform-specific (nginx, `vercel.json` rewrites, Railway private networking); the **contract rule "no CORS" is unchanged**. Turning on CORS is a decision that needs the user's approval and a security-engineer review | `ui-contract.md` and `web-spa-conventions` |
| 8 | **Secrets live in the platform's secret store**, injected as env vars; never in git, images, `VITE_*` variables or the mobile app. `VITE_*` values are public by definition and baked at build time | `security-engineer` |
| 9 | **Auth provider is OIDC, not Keycloak specifically:** the backend needs only issuer / JWK set URI and role claim mapping; the web and mobile apps need authority and client id. Keycloak is the template default and is itself a deployable container with its own database; a managed IdP is allowed if the claim mapping in `api-contract-sync` still holds | portable auth |
| 10 | **Docker Compose is the local development stack only**, identical for every target | dev/prod parity without coupling |
| 11 | **Platform files live next to what they configure** and are the only place a platform appears: `backend/railway.toml`, `web/vercel.json`, `deploy/kubernetes|openshift/` (shared manifests). Delete them when the target changes | no leakage |
| 12 | **Mobile apps** need only an API base URL per build flavour (dev, staging, prod). No hosting work beyond store delivery (see `devops-engineer`) | |

## 3. CI is separate from hosting

- CI (GitHub Actions, CircleCI, GitLab CI) builds, tests and publishes artifacts; it is the only place that must be told about macOS (iOS) runners.
- Deploy trigger is one of: the host's Git integration (preferred when it can wait for CI checks), or a CI deploy job using the platform CLI with a token from the CI secret store. Pick one per component and record it in `CLAUDE.md`.
- In the monorepo each component deploys from its own directory (root directory / build context per service). Path filters keep a web change from redeploying the backend. A change to `contract/**` redeploys the backend first, then the clients.
- Pull-request previews (Vercel preview deployments, Railway PR environments, Neon branches) are welcome for the web SPA and database, but a preview must never point at the production database or production secrets.

## 4. Adapters (load one)

| Target | Reference |
|--------|-----------|
| Railway (backend, nginx image, Keycloak, Postgres) | `references/railway.md` |
| Vercel (web SPA) | `references/vercel.md` |
| Neon or any managed/serverless PostgreSQL | `references/neon.md` |
| Kubernetes / OpenShift with Skaffold + Kustomize | `spring-boot` skill, `references/cloud.md` (section "Kubernetes and OpenShift with Skaffold and Kustomize Overlays") and `references/ui-contract.md` section 11; agent `kubernetes-specialist` |
| Anything else (Fly.io, Render, Cloud Run, VM with Compose) | follow section 2; add `references/<platform>.md` with only the differences |

## 5. Switching platform: checklist

1. Run the contract in section 2 against the new host; every "no" is a task.
2. Add the new platform files; do not edit application code (if you must, the portability contract was broken before: fix the cause).
3. Move variables: list every env var the backend and web read, map each to the new host's secret/variable store, and diff against the old one.
4. Migrate data with `pg_dump` / `pg_restore`, then run the app with Flyway `validate` against the new database before cutting traffic over.
5. Update `CLAUDE.md` "Deployment target", the README deploy section, redirect URIs and web origins of the OIDC clients, and the mobile base URLs.
6. Remove the old platform's files in the same change.

## 6. Defaults when the owner has not decided

| Component | Default | Alternative |
|-----------|---------|-------------|
| Backend | Railway, Dockerfile build (portable; the buildpack route is optional) | Kubernetes/OpenShift, any container host |
| Database | Neon (managed PostgreSQL) or the host's own Postgres | any PostgreSQL 15+ |
| Web SPA | Vercel static build with rewrites for `/api` | nginx image on the backend's host |
| Auth | Keycloak container (template default) | managed OIDC provider |
| CI | GitHub Actions | CircleCI, GitLab CI |

Report these as assumptions, never as facts about the project.

## 7. Verification (a deployment task is not done without it)

- The deployed backend answers `/actuator/health/readiness` with `UP` and a contract-defined request (or the smoke test in `ui-contract.md`) through the *public* web host's `/api/`.
- A failed readiness probe or wrong DB credential is shown to fail (the platform marks the deploy unhealthy), not assumed.
- No secret, host or project id appears in `git grep` of the change.
- Say plainly what could not be verified (for example no access to the platform account): never claim a deploy works from a config file alone.
