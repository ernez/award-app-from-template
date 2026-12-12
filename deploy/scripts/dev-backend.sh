#!/usr/bin/env bash
# Runs the backend against the local Compose stack. Reads deploy/.env (git-ignored), never echoes a password.
# Usage: bash deploy/scripts/dev-backend.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ENV_FILE="$ROOT/deploy/.env"

if [ ! -f "$ENV_FILE" ]; then
  echo "ERROR: $ENV_FILE not found. Copy deploy/.env.example to deploy/.env and adjust it first." >&2
  exit 1
fi

set -a
# shellcheck disable=SC1090
. "$ENV_FILE"
set +a

: "${POSTGRES_DB:?set POSTGRES_DB in deploy/.env}"
: "${POSTGRES_USER:?set POSTGRES_USER in deploy/.env}"
: "${POSTGRES_PASSWORD:?set POSTGRES_PASSWORD in deploy/.env}"
: "${MYAWARD_BACKEND_CLIENT_SECRET:?set MYAWARD_BACKEND_CLIENT_SECRET in deploy/.env}"

export DB_URL="jdbc:postgresql://localhost:5432/${POSTGRES_DB}"
export DB_USERNAME="$POSTGRES_USER"
export DB_PASSWORD="$POSTGRES_PASSWORD"
export KEYCLOAK_ADMIN_URL="http://localhost:8080"
export KEYCLOAK_ADMIN_CLIENT_SECRET="$MYAWARD_BACKEND_CLIENT_SECRET"
export OIDC_ISSUER="http://localhost:8080/realms/myaward"
export JWK_SET_URI="http://localhost:8080/realms/myaward/protocol/openid-connect/certs"
# Optional bootstrap users (plan 01-05); exported only when set. The values are passed through, never printed.
export MYAWARD_BOOTSTRAP_ENABLED="${MYAWARD_BOOTSTRAP_ENABLED:-false}"
export MYAWARD_BOOTSTRAP_ADMIN_EMAIL="${MYAWARD_BOOTSTRAP_ADMIN_EMAIL:-}"
export MYAWARD_BOOTSTRAP_ADMIN_PASSWORD="${MYAWARD_BOOTSTRAP_ADMIN_PASSWORD:-}"
export MYAWARD_BOOTSTRAP_COMPANY_EMAIL="${MYAWARD_BOOTSTRAP_COMPANY_EMAIL:-}"
export MYAWARD_BOOTSTRAP_COMPANY_PASSWORD="${MYAWARD_BOOTSTRAP_COMPANY_PASSWORD:-}"
export MYAWARD_BOOTSTRAP_SHOPPER_EMAIL="${MYAWARD_BOOTSTRAP_SHOPPER_EMAIL:-}"
export MYAWARD_BOOTSTRAP_SHOPPER_PASSWORD="${MYAWARD_BOOTSTRAP_SHOPPER_PASSWORD:-}"

cd "$ROOT/backend"
exec ./mvnw spring-boot:run
