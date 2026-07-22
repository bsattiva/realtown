#!/usr/bin/env bash
set -euo pipefail

export PATH="/usr/bin:/bin:/mingw64/bin:$PATH"

SCRIPT_PATH="${BASH_SOURCE[0]//\\//}"
SCRIPT_DIR="$(cd "${SCRIPT_PATH%/*}" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
BRICKBACK_DIR="$ROOT_DIR/backend/brickback"

FRONTEND_PORT="${FRONTEND_PORT:-5174}"
REALBACK_URL="${REALBACK_URL:-http://localhost:8090}"
FRONTEND_URL="${FRONTEND_URL:-http://127.0.0.1:$FRONTEND_PORT}"
SMOKE_TIMEOUT_SECONDS="${SMOKE_TIMEOUT_SECONDS:-30}"

log() {
  printf '[smoke] %s\n' "$*"
}

fail() {
  log "FAIL $*"
  exit 1
}

command_exists() {
  command -v "$1" >/dev/null 2>&1
}

load_brickback_env_value() {
  local name="$1"
  local fallback="$2"
  local env_file="$BRICKBACK_DIR/.env"

  if [[ -f "$env_file" ]]; then
    local value
    value="$(grep -E "^${name}=" "$env_file" | tail -n 1 | cut -d= -f2- || true)"
    value="${value%\"}"
    value="${value#\"}"
    if [[ -n "$value" ]]; then
      printf '%s' "$value"
      return
    fi
  fi

  printf '%s' "$fallback"
}

http_ok() {
  curl -fsS "$1" >/dev/null 2>&1
}

wait_for_http() {
  local name="$1"
  local url="$2"
  local waited=0

  until http_ok "$url"; do
    if (( waited >= SMOKE_TIMEOUT_SECONDS )); then
      fail "$name did not respond at $url"
    fi

    sleep 2
    waited=$((waited + 2))
  done

  log "OK $name $url"
}

compose_service_running() {
  local service="$1"
  local container_id

  container_id="$(cd "$BRICKBACK_DIR" && docker compose ps -q "$service" 2>/dev/null || true)"
  if [[ -z "$container_id" ]]; then
    return 1
  fi

  [[ "$(docker inspect -f '{{.State.Running}}' "$container_id" 2>/dev/null || true)" == "true" ]]
}

if ! command_exists curl; then
  fail "missing required command: curl"
fi

if ! command_exists docker; then
  fail "missing required command: docker"
fi

for required in grep tail cut sleep; do
  if ! command_exists "$required"; then
    fail "missing required command: $required"
  fi
done

APP_PORT_HOST="$(load_brickback_env_value APP_PORT_HOST 8081)"

wait_for_http "frontend" "$FRONTEND_URL/"
wait_for_http "realback" "$REALBACK_URL/real_tiles?x=0&z=0&heading=90"
wait_for_http "brickback" "http://localhost:${APP_PORT_HOST}"

if compose_service_running financeback; then
  log "OK financeback Docker service running"
else
  fail "financeback Docker service is not running"
fi

log "All smoke checks passed."
