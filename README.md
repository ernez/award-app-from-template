# award-app-from-template

Template for a product made of a Spring Boot 4.x backend, a React/TypeScript web SPA and Kotlin Multiplatform mobile apps (Android, iOS), planned and executed with GSD.

- `CLAUDE.md` - project instructions, routing of skills and agents, GSD rules
- `.claude/HARNESS.md` - how the harness coexists with GSD and how to extend it
- `.claude/agents/` - stack specialists: `spring-boot-engineer`, `spring-code-reviewer`, `kmp-engineer`, `kmp-code-reviewer`, `web-spa-engineer`, `web-code-reviewer`, `security-engineer`, `devops-engineer`, `docker-expert`, `kubernetes-specialist` (Kubernetes/OpenShift target only)
- `.claude/skills/` - `spring-*`, `jpa-patterns`, `java-*` (backend); `kmp-*`; `web-*`; `api-contract-sync` (cross-stack); `deploy-portability` (hosting-neutral, with Railway, Vercel and Neon adapters); `review-triage`

## My Award

A rewards platform connecting companies, shoppers (company staff such as cashiers) and customers. A shopper records a purchase by scanning the customer's QR identity and the purchase's fiscal receipt QR; the customer earns points tied to that one verified receipt. The anti-fraud binding (one real, unique fiscal receipt per award, amount never editable by the shopper) is the core value.

| Layer | Technology |
|-------|------------|
| Backend (`backend/`) | Spring Boot 4.2, Java 21+, Maven, PostgreSQL 18, Flyway, OAuth2 resource server |
| Contract (`contract/openapi.json`) | OpenAPI 3.1, hand-written (spec-first); backend interfaces and every client are generated from it |
| Web (`web/`) | React, TypeScript, Vite, OIDC code flow with PKCE (Admin and Company) |
| Mobile (`shared/`, `composeApp-*`, `androidApp-*`, `iosApp-*`) | Kotlin Multiplatform, Compose Multiplatform; Customer app and Shopper app over one shared module |
| Identity | Keycloak 26.8.2, realm `myaward`, roles `admin`, `company`, `shopper`, `customer`, Google sign-in |
| CI | GitHub Actions (iOS on macOS runners) |

## Version 1.0.0 (Phase 1)

Phase 1 lays the foundations: the spec-first backend, the Keycloak realm and local Docker Compose stack (this section), then the web and mobile sign-in shells, CI, and the receipt discovery workstream. Pilot-readiness items that are deliberately deferred are listed in `docs/PILOT-READINESS.md`.

## Local stack

```bash
cp deploy/.env.example deploy/.env      # local-only placeholders; deploy/.env is git-ignored
docker compose --env-file deploy/.env -f deploy/docker-compose.yml up -d --wait postgres keycloak
node --env-file=deploy/.env deploy/scripts/set-backend-secret.mjs   # applies MYAWARD_BACKEND_CLIENT_SECRET to the backend client
bash deploy/scripts/dev-backend.sh      # backend on http://localhost:8081 against that stack
```

Keycloak is on http://localhost:8080 (management port 9000), PostgreSQL on 5432. The realm is imported fresh on every `up`. Checks: `node deploy/scripts/validate-realm.mjs`, `node --test "deploy/scripts/*.test.mjs"`, and with the stack running `node --env-file=deploy/.env deploy/scripts/smoke-stack.mjs`.
