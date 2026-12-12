#!/usr/bin/env bash
# Contract gate (D-12). The contract is spec-first: contract/openapi.json is hand-written and nothing in this
# repository generates it, so this gate checks that the spec is valid and that everything built from it still builds.
#
#   bash .github/scripts/contract-drift.sh            run every stage
#   bash .github/scripts/contract-drift.sh web        run one stage (spec | backend | untouched | web | kotlin)
#
# Stages, in order:
#   spec       backend `./mvnw validate`: the OpenAPI Generator plugin lints the spec (fails on an invalid spec,
#              for example a reference to a schema that does not exist)
#   backend    regenerate the Spring interfaces and DTOs from the spec, compile the controllers against them (a renamed
#              operationId or property is a compile error) and run the spec conformance and runtime drift tests
#   untouched  no build step may have modified the hand-written spec: contract/ must have no change from the build
#   web        regenerate the TypeScript client, typecheck, run the web tests
#   kotlin     regenerate and compile the Kotlin client and run the shared JVM tests
#
# Needs: JDK 21, Node (web/.nvmrc), Docker (Testcontainers PostgreSQL in the backend tests), the Android SDK for the
# Gradle build. Runs from any working directory; nothing outside this repository is touched.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"

header() {
  printf '\n==== contract-drift: %s ====\n' "$1"
}

stage_spec() {
  header "spec: validate contract/openapi.json (backend: mvnw validate)"
  (cd backend && ./mvnw -B -ntp validate)
}

stage_backend() {
  header "backend: compile against the generated interfaces, run ContractSpecTest and ContractDriftTest"
  (cd backend && ./mvnw -B -ntp -Djacoco.skip=true test -Dtest=ContractSpecTest,ContractDriftTest -Dsurefire.failIfNoSpecifiedTests=false)
}

stage_untouched() {
  header "untouched: the build must not modify contract/"
  local changed
  changed="$(git status --porcelain -- contract/)" || {
    echo "contract-drift: git status failed; cannot prove contract/ is untouched" >&2
    return 1
  }
  if [ -n "$changed" ]; then
    echo "contract-drift: the build modified the hand-written contract, which only a person may edit:" >&2
    echo "$changed" >&2
    return 1
  fi
  echo "contract/ is unchanged by the build"
}

stage_web() {
  header "web: npm ci, generate the TypeScript client, typecheck, test"
  (
    cd web
    npm ci
    npm run generate
    npx tsc --noEmit
    npm test
  )
}

stage_kotlin() {
  header "kotlin: generate and compile the Kotlin client, run :shared:jvmTest"
  ./gradlew --no-daemon :shared:jvmTest
}

run_stage() {
  case "$1" in
    spec) stage_spec ;;
    backend) stage_backend ;;
    untouched) stage_untouched ;;
    web) stage_web ;;
    kotlin) stage_kotlin ;;
    *)
      echo "contract-drift: unknown stage '$1' (use spec, backend, untouched, web or kotlin)" >&2
      return 2
      ;;
  esac
}

if [ "$#" -eq 0 ]; then
  # untouched runs twice: after the backend build (the plan's gate) and again after the client builds.
  set -- spec backend untouched web kotlin untouched
fi

for stage in "$@"; do
  run_stage "$stage"
done

header "all requested stages passed ($*)"
