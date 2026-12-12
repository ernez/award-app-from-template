#!/usr/bin/env bash
# Breakage drill for the contract gate (plan 01-12, D-12): proves that the gate in contract-drift.sh really fails
# when the hand-written spec is broken. The contract is spec-first, so the drill breaks the SPEC, never the source.
#
#   bash .github/scripts/contract-drift-drill.sh
#
# It works in a temporary git worktree of HEAD placed outside the repository and removes it again (also on failure
# or interrupt). The real working tree is never changed: the script compares `git status` before and after.
# Only COMMITTED state is drilled (a worktree is a checkout of HEAD), so commit the scripts before running it.
#
# Mutation A  rename operationId getMe in the worktree's contract/openapi.json (a breaking contract change)
#   (a) backend   stage `backend`: the controllers no longer match the regenerated interface  -> compile error
#   (b) web       stage `web`:     the profile page still calls the old generated function     -> TypeScript error
#   (c) kotlin    stage `kotlin`:  the repository still calls the old generated method          -> Kotlin error
# Mutation B  make the spec reference a schema that does not exist (fresh checkout of the spec)
#   (d) spec      stage `spec`:    validation fails before any compilation
#
# Exit 0 only when all four stages failed, and failed for the stated reason (the output must contain the
# expected error marker, so an infrastructure failure does not count as "failed as expected").
# Needs the same tools as contract-drift.sh (JDK, Node, Gradle and Android SDK, network for dependencies).
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT" || exit 2

SCRATCH="$(mktemp -d)"
WT="$SCRATCH/wt"
LOG_DIR="$SCRATCH/logs"
mkdir -p "$LOG_DIR"
BEFORE_STATUS="$(git status --porcelain)"

cleanup() {
  cd "$ROOT" || true
  git worktree remove --force "$WT" > /dev/null 2>&1 || true
  git worktree prune > /dev/null 2>&1 || true
  rm -rf "$SCRATCH" > /dev/null 2>&1 || true
}
trap cleanup EXIT
trap 'exit 130' INT TERM

RESULTS=()
STATUS=0

# expect_failure <label> <expected-marker-regex> <stage>: run a stage of the drift script in the worktree.
expect_failure() {
  local label="$1" marker="$2" stage="$3" log="$LOG_DIR/$3.log"
  echo
  echo "---- drill: $label (stage '$stage' must fail) ----"
  (cd "$WT" && bash .github/scripts/contract-drift.sh "$stage") > "$log" 2>&1
  local code=$?
  if [ "$code" -eq 0 ]; then
    echo "NOT FAILED: $label passed on a broken spec" >&2
    RESULTS+=("NOT FAILED  $label (exit 0)")
    STATUS=1
  elif ! grep -Eq "$marker" "$log"; then
    echo "FAILED FOR THE WRONG REASON: $label exited $code but the output has no '$marker'" >&2
    tail -n 25 "$log" >&2
    RESULTS+=("WRONG REASON $label (exit $code, marker '$marker' missing)")
    STATUS=1
  else
    echo "failed as expected: $label (exit $code; marker '$marker' found)"
    grep -Em 3 "$marker" "$log" | cut -c1-200 | sed 's/^/    /'
    RESULTS+=("failed as expected: $label")
  fi
}

echo "drill: creating a temporary worktree of HEAD at $WT"
git worktree add --detach "$WT" HEAD > /dev/null 2>&1 || {
  echo "drill: could not create the worktree (git worktree add failed)" >&2
  exit 2
}

SPEC="$WT/contract/openapi.json"

# ---- Mutation A: rename the operationId -----------------------------------------------------------------------
node -e '
  const fs = require("fs");
  const file = process.argv[1];
  const text = fs.readFileSync(file, "utf8");
  const mutated = text.replace(/"operationId":\s*"getMe"/, "\"operationId\": \"getMyself\"");
  if (mutated === text) { console.error("operationId getMe not found in the spec"); process.exit(1); }
  fs.writeFileSync(file, mutated);
' "$SPEC" || { echo "drill: mutation A could not be applied" >&2; exit 2; }
echo "drill: mutation A applied (operationId getMe renamed to getMyself in the worktree's spec)"

expect_failure "(a) backend compile against the regenerated interface" "COMPILATION ERROR" backend
expect_failure "(b) web typecheck against the regenerated TypeScript client" "error TS[0-9]+" web
expect_failure "(c) Kotlin compile against the regenerated Kotlin client" "Unresolved reference|^e: " kotlin

# ---- Mutation B: dangling schema reference, from a fresh copy of the spec ------------------------------------
git -C "$WT" checkout -- contract/openapi.json
node -e '
  const fs = require("fs");
  const file = process.argv[1];
  const text = fs.readFileSync(file, "utf8");
  let done = false;
  const mutated = text.replace(/"\$ref":\s*"#\/components\/schemas\/[A-Za-z0-9_]+"/, (m) => {
    done = true;
    return "\"$ref\": \"#/components/schemas/DoesNotExist\"";
  });
  if (!done) { console.error("no schema reference found in the spec"); process.exit(1); }
  fs.writeFileSync(file, mutated);
' "$SPEC" || { echo "drill: mutation B could not be applied" >&2; exit 2; }
echo
echo "drill: mutation B applied (a schema reference now points to DoesNotExist)"

expect_failure "(d) spec validation of a dangling reference" "Spec has [0-9]+ error|Validation has error" spec

# ---- guard rails ----------------------------------------------------------------------------------------------
AFTER_STATUS="$(git status --porcelain)"
if [ "$BEFORE_STATUS" != "$AFTER_STATUS" ]; then
  echo "drill: the real working tree changed during the drill (this must never happen)" >&2
  STATUS=1
fi

echo
echo "==== drill summary ===="
for r in "${RESULTS[@]}"; do echo "$r"; done
if [ "$STATUS" -eq 0 ] && [ "${#RESULTS[@]}" -eq 4 ]; then
  echo "drill passed: all four breakages were caught"
  exit 0
fi
echo "drill FAILED: see the lines above" >&2
exit 1
