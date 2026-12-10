# Project Instructions

Template for a product with a Spring Boot backend, a React/TypeScript web SPA, and Kotlin Multiplatform mobile apps. Planning and execution run through GSD; this repository's `.claude/` holds the stack specialists. Read `.claude/HARNESS.md` to extend either.

## Project coordinates (fill in when creating a product from this template)

- Product name: `<product>` (also the Maven artifact name and the app display name)
- Group ID / base package: `pl.piomin.services` (template default; change it here, once)
- Realm / OIDC clients: `<realm>`, `<realm>-ui` (web), `<realm>-mobile` (mobile)
- CI system: `<GitHub Actions | CircleCI | GitLab CI>` (iOS builds need macOS runners)
- Deployment target (per component; see `deploy-portability`): backend `<Railway | Kubernetes/OpenShift | other>`, database `<Neon | Railway Postgres | other PostgreSQL>`, web SPA `<Vercel | nginx image on the backend host | other>`, auth `<Keycloak container | managed OIDC>`, deploy trigger `<host Git integration | CI deploy job>`
- Kotlin client generator: `<OpenAPI Generator kotlin multiplatform | other>`
- Backend contract generator: `OpenAPI Generator Maven plugin 7.28.0`, generator `spring`, spec-first (`interfaceOnly`)
- Coverage thresholds: backend `<n>%`, shared KMP `<n>%`, web `<n>%`

## Repository layout (monorepo)

```
backend/          Spring Boot 4.x / Java 21+ (Maven)            -> spring-* skills, spring-boot-engineer
web/              React + TypeScript SPA (Vite)                 -> web-* skills, web-spa-engineer
shared/ composeApp/ androidApp/ iosApp/   Kotlin Multiplatform  -> kmp-* skills, kmp-engineer
contract/openapi.json   OpenAPI contract: hand-written source of truth (spec-first), consumed by the backend and every client
deploy/           shared deployment files: Keycloak realm, local Compose stack, and Kubernetes/OpenShift overlays only if that is the target
                  (platform files such as backend/railway.toml, web/vercel.json sit next to the component they configure)
.claude/          agents and skills (this harness)
.planning/        GSD planning state (owned by GSD, never hand-edited by agents)
```

## Which skill and agent for which files

| Files touched | Skills to load | Implementer / reviewer agent |
|---------------|----------------|------------------------------|
| `backend/**`, `*.java`, `pom.xml`, `db/migration` | `spring-conventions` (always), `spring-boot` refs, `jpa-patterns`, `spring-testing-patterns`, `spring-logging-patterns`, `java-modern` | `spring-boot-engineer` / `spring-code-reviewer` |
| `shared/**`, `composeApp/**`, `androidApp/**`, `iosApp/**`, `*.kt`, `*.kts`, `libs.versions.toml` | `kmp-conventions` (always), `kmp-testing-patterns` | `kmp-engineer` / `kmp-code-reviewer` |
| `web/**`, `*.ts`, `*.tsx`, `package.json` | `web-spa-conventions` (always) | `web-spa-engineer` / `web-code-reviewer` |
| `contract/**`, DTOs, error codes, Keycloak realm, any client calling the API | `api-contract-sync` (+ `spring-boot` `references/ui-contract.md` on the server side) | the engineer of each side |
| `deploy/**`, Dockerfiles, CI, Compose, hosting config, env vars, managed database | `deploy-portability` (+ its adapter for the target; `spring-boot` `references/cloud.md` only for Kubernetes/OpenShift) | `devops-engineer`, `docker-expert`; `kubernetes-specialist` only for a Kubernetes/OpenShift target |
| Auth, tokens, secrets, threat model | `api-contract-sync` | `security-engineer` |
| Responding to review comments | `review-triage` | any |

A task that spans stacks is split by stack and by the contract: the spec first, then the backend regenerated from it, then the clients, in that order, each verified before the next.

## GSD is the planner and executor

- GSD owns `.planning/` (PROJECT, ROADMAP, STATE, phase plans, summaries, reviews). Do not create plans, issues-as-plans or parallel planning files outside GSD, and do not edit `.planning/` by hand.
- Planning: use `/gsd-new-project`, `/gsd-discuss-phase`, `/gsd-plan-phase`; execution: `/gsd-execute-phase`, `/gsd-quick`; checks: `/gsd-verify-work`, `/gsd-code-review`, `/gsd-secure-phase`, `/gsd-ui-phase` / `/gsd-ui-review`. The `gsd-*` agents come from the global GSD install.
- When planning, split phases and tasks along the stack boundaries above, and list, per task, the files it touches. A task never edits two stacks, except the one that regenerates a client from the contract. Put contract-changing tasks before the client tasks that consume them; a contract change starts with the spec edit task.
- GSD planners and executors discover project skills from `.claude/skills/*/SKILL.md` descriptions and read this file. The stack-specific agents in `.claude/agents/` are specialists to delegate to or to run on demand; when the GSD executor does the work itself, it follows the same skills.
- Executors commit atomically per GSD's rules; the specialist agents here never commit and never write `.planning/`.

## Cross-cutting rules

- The repo wins: this file, `docs/` and documented decisions override a skill's default.
- Both positive and negative tests for every behavior. Never report a check as passed if it was skipped or could not run. Say so explicitly (for example iOS on this Windows machine).
- Hosting is a replaceable decision: application code, Dockerfiles and the contract never name a platform; configuration comes only from environment variables (`deploy-portability`).
- Never commit secrets; no host, realm secret or credential in the realm file, the app or the bundle.
- A contract change is complete only when the spec is edited and linted and the backend (regenerated from it), web and mobile clients all build against it.
- The contract is spec-first: `contract/openapi.json` is hand-written and is the source of truth; edit the spec first, regenerate the backend (compile errors are the migration list), then the clients; nothing generates it from controllers.
- Generated code is never hand-edited. This includes the backend's generated Spring interfaces and DTOs (`target/generated-sources`, never committed).
- Windows development machine: iOS targets cannot be built or tested locally; CI on macOS is the iOS check.
- Semantic versioning from `1.0.0`; update the README for each new version.
