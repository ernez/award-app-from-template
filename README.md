# award-app-from-template

Template for a product made of a Spring Boot 4.x backend, a React/TypeScript web SPA and Kotlin Multiplatform mobile apps (Android, iOS), planned and executed with GSD.

- `CLAUDE.md` - project instructions, routing of skills and agents, GSD rules
- `.claude/HARNESS.md` - how the harness coexists with GSD and how to extend it
- `.claude/agents/` - stack specialists: `spring-boot-engineer`, `spring-code-reviewer`, `kmp-engineer`, `kmp-code-reviewer`, `web-spa-engineer`, `web-code-reviewer`, `security-engineer`, `devops-engineer`, `docker-expert`, `kubernetes-specialist` (Kubernetes/OpenShift target only)
- `.claude/skills/` - `spring-*`, `jpa-patterns`, `java-*` (backend); `kmp-*`; `web-*`; `api-contract-sync` (cross-stack); `deploy-portability` (hosting-neutral, with Railway, Vercel and Neon adapters); `review-triage`
