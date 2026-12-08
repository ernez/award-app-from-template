# Phase 1: Foundations, Sign-in and Receipt Discovery - Discussion Log

> **Audit trail only.** Do not use as input to planning, research, or execution agents.
> Decisions are captured in CONTEXT.md — this log preserves the alternatives considered.

**Date:** 2026-12-08
**Phase:** 1-Foundations, Sign-in and Receipt Discovery
**Areas discussed:** Mobile app shape, Sign-in and bootstrap, Receipt collection and go/no-go, CI/hosting/coordinates, Spikes

---

## Mobile app shape

| Option | Selected |
|--------|----------|
| One role-gated app (recommended) | |
| Two apps | ✓ |
| Role from token (recommended) | ✓ (applied as in-app role check) |
| Minimal mobile scope (recommended) | ✓ |
| Shared module + two app modules (recommended) | ✓ |
| Product flavors of one app | |

**Notes:** User chose against the recommendation: two apps.

## Sign-in and bootstrap

| Option | Selected |
|--------|----------|
| Email/password + Google (recommended) | ✓ |
| Email/password only | |
| Seeded in realm import (recommended) | |
| Backend bootstrap from env vars | ✓ |
| MFA deferred (recommended) | ✓ |

**Notes:** User chose backend bootstrap from env vars over the recommended realm seed.

## Receipt collection and go/no-go

| Option | Selected |
|--------|----------|
| User via pilot company (recommended) | ✓ |
| Decoded payloads only, redacted (recommended) | ✓ |
| No-go if under ~80% parseable (recommended) | ✓ |
| KScan behind QrScanner (recommended) | ✓ |

## CI, hosting and coordinates

| Option | Selected |
|--------|----------|
| GitHub Actions (recommended) | ✓ |
| myaward / myaward / pl.piomin.services | ✓ |
| Hosting TBD, local Compose (recommended) | ✓ |
| Coverage 80/70/70 (recommended) | ✓ |

## Spikes

Fail-fast plans with pre-chosen fallbacks (recommended) selected.

## Claude's Discretion

Module/package names, CI job naming, Compose composition, profile screen layout, receipt-format document format.

## Deferred Ideas

MFA, Facebook/Apple sign-in, hosting choice.
