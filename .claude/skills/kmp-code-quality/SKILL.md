---
name: kmp-code-quality
description: KOTLIN MULTIPLATFORM CLIENTS ONLY - review checklist for Kotlin / Compose Multiplatform code - correctness, coroutines, Compose recomposition, state handling, security, KMP source-set hygiene, and code smells. Use when reviewing a change in shared/, composeApp/, androidApp/ or iosApp/, or when the user says "review the mobile code". Project rules live in kmp-conventions and are referenced, not repeated.
metadata:
  version: "1.0.0"
  domain: mobile
  role: guide
  scope: review
---

# KMP Code Quality Review

What to flag in a Kotlin Multiplatform change. Process and report format belong to the `kmp-code-reviewer` agent; project rules to `kmp-conventions`; test rules to `kmp-testing-patterns`. Do not restate those rules here: cite them.

## What to Check (by changed files)

| Changed | Check |
|---------|-------|
| any `*.kt` | Correctness list below; `kmp-conventions` Mandatory Rules |
| `commonMain` | No platform imports (`android.*`, `platform.*`, `java.*`); no `expect/actual` where an interface would do |
| `@Composable` | Recomposition list below |
| ViewModels / state holders | One `UiState`, no leaked mutable flows, effects not lost on rotation/process death |
| Ktor/auth code | Token handling, refresh single-flight, timeouts, no body logging in release (`api-contract-sync`, `security-engineer` mobile checklist) |
| `*.gradle.kts`, `libs.versions.toml` | No inline versions, no dynamic versions, no new repository without reason, no unrelated version bump |
| manifest, `Info.plist`, entitlements | Exported components, cleartext, backup, permissions asked vs used, deep-link validation |
| generated API code | Do not review; review the `contract/openapi.json` diff instead |

## Correctness Signals

- `!!`, unchecked casts, `lateinit` that can be read before init, `first()` on a possibly empty collection
- `GlobalScope`, `runBlocking` outside tests/main, launching in a scope that outlives its owner, `catch (e: Exception)` that swallows `CancellationException`
- `StateFlow` updated with read-modify-write instead of `update { }`; `MutableStateFlow` exposed publicly
- `collect` of a Flow inside `LaunchedEffect(Unit)` with captured stale lambdas (needs `rememberUpdatedState`)
- Time/locale/number formatting with platform APIs in common code instead of `kotlinx-datetime`/resources
- Unsafe `Long`/`Int` assumptions across 32/64-bit targets; dates treated as local time when the API means instants
- Races: two refreshes at once (token), two submits (double tap) without disabling or deduplicating
- A new error path with no user-visible state, or `UiState` that cannot express an error

## Compose Signals

- Business logic, I/O, or `viewModel`/repository access inside a composable body
- Unstable parameters (`List`, lambdas recreated each recomposition) on frequently recomposed items; missing `key` in `LazyColumn` items; heavy work not wrapped in `remember`
- State read too high in the tree (whole screen recomposes for a counter); `derivedStateOf` missing for filtered/sorted lists
- Hardcoded strings, colors, dp outside the theme/resources; no content descriptions/semantics for interactive images and icons; touch targets < 48dp
- Previews or fake data compiled into release paths

## Security Signals

See the mobile checklist in the `security-engineer` agent. Flag: tokens or PII in logs, plain preferences, `Settings`, crash reports; cleartext HTTP; WebView-based login; secrets in code or resources; trust-all TLS; exported components without need.

## Smells (phrase as "possible ...")

God state holder/composable; feature package reaching into another feature's `data`; `Utils`/`Helper` dumping ground; boolean flag parameters controlling two behaviors; duplicated mapping code; copy-pasted screen scaffolding; commented-out code; TODO without an issue/plan reference.

## Severity

Same as `spring-code-quality`: **Critical** (security, data loss, crash), **Important** (correctness, performance, maintainability), **Code Smell** (heuristic), **Good**.

## Non-Goals

Formatting (ktlint/detekt/Spotless enforce it), naming taste, and rules the repo contradicts on purpose: `CLAUDE.md` and documented decisions win. State honestly that iOS behavior was not reviewed at runtime unless a macOS CI result is available.
