#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BRICKBACK_DIR="$ROOT_DIR/backend/brickback"
REALBACK_DIR="$ROOT_DIR/backend/realback"
FRONTEND_DIR="$ROOT_DIR/real"
RUN_DIR="$ROOT_DIR/.run"

FRONTEND_PORT="${FRONTEND_PORT:-5174}"
REALBACK_URL="${REALBACK_URL:-http://localhost:8090}"
FRONTEND_URL="${FRONTEND_URL:-http://127.0.0.1:$FRONTEND_PORT}"

mkdir -p "$RUN_DIR/logs" "$RUN_DIR/pids"

log() {
  printf '[newest-real] %s\n' "$*"
}

command_exists() {
  command -v "$1" >/dev/null 2>&1
}

http_ok() {
  command_exists curl && curl -fsS "$1" >/dev/null 2>&1
}

compose_service_running() {
  local dir="$1"
  local service="$2"
  local container_id

  container_id="$(cd "$dir" && docker compose ps -q "$service" 2>/dev/null || true)"
  if [[ -z "$container_id" ]]; then
    return 1
  fi

  [[ "$(docker inspect -f '{{.State.Running}}' "$container_id" 2>/dev/null || true)" == "true" ]]
}

wait_for_compose_service() {
  local dir="$1"
  local service="$2"
  local timeout_seconds="${3:-120}"
  local waited=0

  until compose_service_running "$dir" "$service"; do
    if (( waited >= timeout_seconds )); then
      log "$service did not become running after ${timeout_seconds}s."
      log "Check: cd $dir && docker compose logs $service"
      exit 1
    fi

    sleep 2
    waited=$((waited + 2))
  done

  log "OK Docker service $service"
}

start_docker_desktop() {
  if command_exists powershell.exe; then
    powershell.exe -NoProfile -Command \
      "Start-Process -FilePath 'C:\\Program Files\\Docker\\Docker\\Docker Desktop.exe' -WindowStyle Hidden" \
      >/dev/null 2>&1 || true
    return
  fi

  if command_exists powershell; then
    powershell -NoProfile -Command \
      "Start-Process -FilePath 'C:\\Program Files\\Docker\\Docker\\Docker Desktop.exe' -WindowStyle Hidden" \
      >/dev/null 2>&1 || true
    return
  fi

  if [[ -x "/mnt/c/Program Files/Docker/Docker/Docker Desktop.exe" ]]; then
    "/mnt/c/Program Files/Docker/Docker/Docker Desktop.exe" >/dev/null 2>&1 &
  fi
}

wait_for_docker() {
  local timeout_seconds="${1:-120}"
  local waited=0

  until docker info >/dev/null 2>&1; do
    if (( waited == 0 )); then
      log "Docker is not responding; trying to start Docker Desktop..."
      start_docker_desktop
    fi

    if (( waited >= timeout_seconds )); then
      log "Docker still is not responding after ${timeout_seconds}s."
      log "Start Docker Desktop manually, then rerun: bash scripts/up.sh"
      exit 1
    fi

    sleep 3
    waited=$((waited + 3))
  done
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

sql_quote() {
  printf "%s" "$1" | sed "s/'/''/g"
}

sync_keycloak_smtp() {
  local postgres_user="$1"
  local mail_host mail_port mail_from mail_user mail_password mail_auth mail_starttls mail_ssl realm_id

  mail_host="$(load_brickback_env_value MAIL_HOST mailpit)"
  mail_port="$(load_brickback_env_value MAIL_PORT 1025)"
  mail_from="$(load_brickback_env_value MAIL_FROM no-reply@brickback.test)"
  mail_user="$(load_brickback_env_value MAIL_USER "")"
  mail_password="$(load_brickback_env_value MAIL_PASSWORD "")"
  mail_auth="$(load_brickback_env_value MAIL_SMTP_AUTH false)"
  mail_starttls="$(load_brickback_env_value MAIL_STARTTLS_ENABLE false)"
  mail_ssl="$(load_brickback_env_value MAIL_SSL_ENABLE false)"

  if [[ -z "$mail_host" || -z "$mail_from" ]]; then
    log "Skipping Keycloak SMTP sync because MAIL_HOST or MAIL_FROM is empty."
    return
  fi

  log "Synchronizing Keycloak SMTP settings..."
  for _ in {1..60}; do
    realm_id="$(
      cd "$BRICKBACK_DIR"
      docker compose exec -T postgres psql -U "$postgres_user" -d user -Atc "select id from realm where name = 'dev'" 2>/dev/null || true
    )"
    if [[ -n "$realm_id" ]]; then
      break
    fi
    sleep 2
  done

  if [[ -z "$realm_id" ]]; then
    log "Could not find Keycloak dev realm; SMTP sync skipped."
    return
  fi

  (
    cd "$BRICKBACK_DIR"
    docker compose exec -T postgres psql -U "$postgres_user" -d user >/dev/null <<SQL
insert into realm_smtp_config (realm_id, name, value) values
  ('$(sql_quote "$realm_id")', 'host', '$(sql_quote "$mail_host")'),
  ('$(sql_quote "$realm_id")', 'port', '$(sql_quote "$mail_port")'),
  ('$(sql_quote "$realm_id")', 'from', '$(sql_quote "$mail_from")'),
  ('$(sql_quote "$realm_id")', 'fromDisplayName', 'Brickback'),
  ('$(sql_quote "$realm_id")', 'replyTo', '$(sql_quote "$mail_from")'),
  ('$(sql_quote "$realm_id")', 'auth', '$(sql_quote "$mail_auth")'),
  ('$(sql_quote "$realm_id")', 'user', '$(sql_quote "$mail_user")'),
  ('$(sql_quote "$realm_id")', 'password', '$(sql_quote "$mail_password")'),
  ('$(sql_quote "$realm_id")', 'starttls', '$(sql_quote "$mail_starttls")'),
  ('$(sql_quote "$realm_id")', 'ssl', '$(sql_quote "$mail_ssl")')
on conflict (realm_id, name) do update set value = excluded.value;
SQL
    docker compose restart keycloak >/dev/null
  )
}

start_background() {
  local name="$1"
  local dir="$2"
  local pid_file="$RUN_DIR/pids/${name}.pid"
  shift 2

  if [[ -f "$pid_file" ]]; then
    local pid
    pid="$(cat "$pid_file")"
    if [[ -n "$pid" ]] && kill -0 "$pid" >/dev/null 2>&1; then
      log "$name is already running with pid $pid"
      return
    fi
  fi

  log "Starting $name..."
  (
    cd "$dir"
    "$@"
  ) >"$RUN_DIR/logs/${name}.log" 2>&1 &

  echo "$!" >"$pid_file"
  log "$name pid $(cat "$pid_file"), log .run/logs/${name}.log"
}

require_command() {
  if ! command_exists "$1"; then
    log "Missing required command: $1"
    exit 1
  fi
}

require_command docker
require_command npm

if command_exists mvn; then
  REALBACK_CMD=(mvn spring-boot:run)
elif [[ -x "$REALBACK_DIR/mvnw" ]]; then
  REALBACK_CMD=("$REALBACK_DIR/mvnw" spring-boot:run)
else
  log "Missing Maven: install mvn or add backend/realback/mvnw."
  exit 1
fi

wait_for_docker 150

log "Bringing up Brickback Docker stack..."
(
  cd "$BRICKBACK_DIR"
  docker compose up -d postgres mailpit
)

log "Ensuring real database exists..."
for _ in {1..60}; do
  if (
    cd "$BRICKBACK_DIR"
    docker compose exec -T postgres pg_isready -U "$(load_brickback_env_value POSTGRES_USER postgres)" >/dev/null 2>&1
  ); then
    break
  fi
  sleep 2
done

(
  cd "$BRICKBACK_DIR"
  POSTGRES_USER_VALUE="$(load_brickback_env_value POSTGRES_USER postgres)"
  docker compose exec -T postgres psql -U "$POSTGRES_USER_VALUE" -d user -tc "select 1 from pg_database where datname = 'real'" \
    | grep -q 1 || docker compose exec -T postgres psql -U "$POSTGRES_USER_VALUE" -d user -c "create database real"
)

log "Bringing up Finance Docker service..."
(
  cd "$BRICKBACK_DIR"
  docker compose up -d --build financeback
)
wait_for_compose_service "$BRICKBACK_DIR" financeback 120

(
  cd "$BRICKBACK_DIR"
  docker compose up -d --build
)
wait_for_compose_service "$BRICKBACK_DIR" financeback 120

sync_keycloak_smtp "$(load_brickback_env_value POSTGRES_USER postgres)"

APP_PORT_HOST="$(load_brickback_env_value APP_PORT_HOST 8081)"
KEYCLOAK_PORT_HOST="$(load_brickback_env_value KEYCLOAK_PORT_HOST 8083)"
MAILPIT_UI_PORT="$(load_brickback_env_value MAILPIT_UI_PORT 8025)"

if http_ok "$REALBACK_URL/real_tiles?x=0&z=0&heading=90"; then
  log "Realback already responds at $REALBACK_URL"
else
  start_background realback "$REALBACK_DIR" "${REALBACK_CMD[@]}"
fi

if http_ok "$FRONTEND_URL/"; then
  log "Frontend already responds at $FRONTEND_URL"
else
  start_background frontend "$FRONTEND_DIR" npm run dev -- --port "$FRONTEND_PORT" --strictPort
fi

log "Waiting for services..."

for url in \
  "http://localhost:${APP_PORT_HOST}" \
  "$REALBACK_URL/real_tiles?x=0&z=0&heading=90" \
  "$FRONTEND_URL/"; do
  for _ in {1..60}; do
    if http_ok "$url"; then
      log "OK $url"
      break
    fi
    sleep 2
  done
done

log "Ready:"
log "  Frontend:  $FRONTEND_URL/"
log "  Realback:  $REALBACK_URL"
log "  Brickback: http://localhost:${APP_PORT_HOST}"
log "  Finance:   internal Docker service financeback:8091"
log "  Keycloak:  http://localhost:${KEYCLOAK_PORT_HOST}"
log "  Mailpit:   http://localhost:${MAILPIT_UI_PORT}"
log "Logs: $RUN_DIR/logs"
