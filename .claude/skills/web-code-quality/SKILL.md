---
name: web-code-quality
description: WEB SPA ONLY - review checklist for TypeScript / React single-page-app code - correctness, hooks, state and data fetching, accessibility, security (XSS, token storage), performance, test quality, and smells. Use when reviewing a change in web/ or any *.ts / *.tsx, or when the user says "review the web UI". Project rules live in web-spa-conventions and are referenced, not repeated.
metadata:
  version: "1.0.0"
  domain: web
  role: guide
  scope: review
---

# Web SPA Code Quality Review

What to flag in a TypeScript / React change. Process and report format belong to the `web-code-reviewer` agent; project rules to `web-spa-conventions`; contract rules to `api-contract-sync`. Cite them, do not restate.

## What to Check (by changed files)

| Changed | Check |
|---------|-------|
| `*.tsx` components | Hooks and accessibility lists below |
| data fetching, API wrapper | Uses the generated client/hooks; token attached once; Problem Details mapped by `code`; 401/409 handled |
| forms | Validation comes from the generated schema, not duplicated rules; submit disabled while pending; server field errors shown on the field |
| auth/OIDC | PKCE; tokens not in `localStorage`/`sessionStorage`; silent renew; sign-out clears cache |
| `package.json`, lockfile | New dependency justified; lockfile changed with it; no unpinned install scripts |
| `nginx.conf`, Dockerfile, `.env*` | Security headers, proxy paths, no secret in `VITE_*` |
| generated client | Do not review; review the `contract/openapi.json` diff |
| tests | Positive and negative; async handled with `findBy*`/`waitFor`, no arbitrary sleeps |

## Correctness / Hooks Signals

- Missing or wrong dependency arrays; stale closures; state set during render; effects used to derive state that should be computed
- `useEffect` + `fetch` instead of the data layer; no cancellation/abort; race between two requests setting state out of order
- Keys from array index on reorderable lists; mutating state or props; uncontrolled/controlled input switching
- Unhandled promise rejections; `catch` that drops the error; optimistic update without rollback
- `any`, non-null `!`, or `as` casts hiding a real type mismatch with the contract

## Accessibility Signals

Clickable `div`s; inputs without labels; missing `alt`/names on icon buttons; focus lost after dialogs/route changes; color-only status; no keyboard path; unannounced async results.

## Security Signals

`dangerouslySetInnerHTML`/`innerHTML` with data; `target="_blank"` without `rel="noopener"`; tokens or PII in logs/URLs/storage; secrets or private URLs in `VITE_*`; open redirects after login; missing CSP/headers in nginx; `eval`/`new Function`.

## Performance Signals

Unmemoized expensive derivations in render; large lists without pagination/virtualization (the API paginates: use it); whole-app context that re-renders everything; unbounded bundle growth from a single heavy import; images without dimensions.

## Smells (phrase as "possible ...")

Giant components; prop drilling across 4+ levels; copy-pasted forms/tables; boolean-prop explosions; business rules in JSX; commented-out code; TODO without an issue reference.

## Severity

Same as `spring-code-quality`: **Critical**, **Important**, **Code Smell**, **Good**.

## Non-Goals

Anything Prettier/ESLint/tsc already enforce, naming taste, and choices the repo documents. `CLAUDE.md` and the UI template's docs win.
