# AI Harness Guide

How this project's `.claude/` coexists with the globally installed GSD framework, and how to extend it. Not loaded automatically; `CLAUDE.md` is the entry point.

## Layers and ownership

| Layer | Location | Owner | Role |
|-------|----------|-------|------|
| GSD workflow | `~/.claude/gsd-core`, `gsd-*` agents and skills (global) | GSD installer (`/gsd-update`) | planning, phases, execution, verification, state in `.planning/` |
| Project instructions | `CLAUDE.md` | this repo | routing, coordinates, cross-cutting rules |
| Stack knowledge | `.claude/skills/` | this repo | conventions, patterns, review checklists, per stack |
| Stack specialists | `.claude/agents/` | this repo | implement or review one stack; never plan, never commit, never touch `.planning/` |

Never edit the global GSD files from here, and never copy GSD agents into this repo (an update would diverge). Project agents must not use a `gsd-` name.

## Names (a registry, to keep discovery unambiguous)

| Prefix | Meaning |
|--------|---------|
| `spring-`, `jpa-`, `java-` | backend only; description starts with `BACKEND ONLY` |
| `kmp-` | Kotlin Multiplatform clients; description starts with `KOTLIN MULTIPLATFORM CLIENTS ONLY` |
| `web-` | web SPA; description starts with `WEB SPA ONLY` |
| `api-contract-sync` | cross-stack; description starts with `CROSS-STACK` |
| `deploy-portability` | cross-stack and platform-neutral; description starts with `CROSS-STACK / PLATFORM-NEUTRAL`; one adapter reference per hosting platform |
| `review-triage` | stack-neutral |
| `gsd-` | reserved for GSD |

GSD reads only the skills whose description fits the phase, so every description must state its stack in the first words and say when to use it. A new skill without a stack prefix and scope marker is a defect.

## Platform neutrality

Hosting (Railway, Vercel, Neon, Kubernetes, ...) is a per-product decision recorded in `CLAUDE.md` "Deployment target". Agents and skills hold the portability contract (`deploy-portability`) and load one adapter for the chosen target. A platform-specific agent or section must say in its first lines that it applies only to that target (`kubernetes-specialist` does). To support a new host add `deploy-portability/references/<platform>.md` with the differences only; never copy the contract into it.

## Adding a stack, skill or agent

1. Skill: `.claude/skills/<stack>-<topic>/SKILL.md` with `name` equal to the folder, a scoped description, and long material split into `references/` files loaded on demand. Do not restate rules owned by another skill; cite it.
2. Agent: `.claude/agents/<stack>-<role>.md` with only Claude Code frontmatter (`name`, `description`, optional `tools` / `disallowedTools` / `model`). Reviewers get `disallowedTools: Write, Edit`. Do not use `mode:` or `permission:` (OpenCode syntax, ignored by Claude Code).
3. Add the files to the routing table in `CLAUDE.md`.
4. If the stack consumes the API, add its rules to `api-contract-sync` and a client step to the contract-change flow.
5. Keep agents free of knowledge that belongs in a skill; the agent file holds process, boundaries, and output format.

## GSD configuration (set in `.planning/config.json` after `/gsd-new-project`)

Map the specialist skills to GSD agents so planners and executors load them without relying on description matching alone (`agent_skills` maps an agent type to skill-set paths; see `~/.claude/gsd-core/references/planning-config.md`). Suggested starting point; adjust after the first phase:

```json
{
  "agent_skills": {
    "gsd-planner": [".claude/skills/api-contract-sync", ".claude/skills/spring-conventions", ".claude/skills/kmp-conventions", ".claude/skills/web-spa-conventions"],
    "gsd-phase-researcher": [".claude/skills/api-contract-sync"],
    "gsd-plan-checker": [".claude/skills/api-contract-sync"],
    "gsd-executor": [".claude/skills/api-contract-sync"],
    "gsd-code-reviewer": [".claude/skills/spring-code-quality", ".claude/skills/kmp-code-quality", ".claude/skills/web-code-quality"],
    "gsd-security-auditor": [".claude/skills/api-contract-sync"]
  }
}
```

Loading every stack's conventions into the planner costs context; if it is too heavy, keep only `api-contract-sync` for the planner and rely on `CLAUDE.md` routing. The executor loads the stack skill that matches the files in its task, per the routing table. Verify the exact key format with `/gsd-config` before relying on it.

## Planning guidance for GSD phases in this project

- Phases are vertical slices that end in something verifiable (an endpoint plus its client screen), but tasks inside a phase are ordered: the spec edit first, then the backend regenerated from it, then clients (web and mobile can run in parallel after the spec is fixed).
- Each task names its stack, files, and verify command (`./mvnw verify`, `npm test`, `./gradlew :shared:allTests`). iOS verification is a CI task, not a local one on this machine.
- UI phases: use `/gsd-ui-phase` for the design contract; web is audited with `/gsd-ui-review`. For mobile screens the `UI-SPEC.md` is the contract the `kmp-engineer` follows.
- Use specialist reviewers (`spring-code-reviewer`, `kmp-code-reviewer`, `web-code-reviewer`) for on-demand review in chat; use `/gsd-code-review` for the recorded phase review.

## Retired

- `architect` (GitHub issue to child issues) was removed: GSD's planner and roadmapper own planning. To import an existing GitHub issue into GSD, use `/gsd-import` or `/gsd-capture`.
- `mode:` / `permission:` frontmatter was removed from all agents (not Claude Code fields).
