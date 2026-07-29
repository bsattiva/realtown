#!/usr/bin/env sh
set -eu

APP_DIR="${APP_DIR:-/opt/brickback}"
ENV_FILE="${ENV_FILE:-$APP_DIR/.env}"
IMAGE_ENV_FILE="${IMAGE_ENV_FILE:-$APP_DIR/.image.env}"
COMPOSE_FILE="${COMPOSE_FILE:-$APP_DIR/docker-compose.prod.yml}"

cd "$APP_DIR"

if [ ! -f "$ENV_FILE" ]; then
  echo "Missing Terraform-provisioned env file: $ENV_FILE" >&2
  exit 1
fi

if [ ! -f "$IMAGE_ENV_FILE" ]; then
  echo "Missing image env file: $IMAGE_ENV_FILE" >&2
  exit 1
fi

chmod 600 "$ENV_FILE" "$IMAGE_ENV_FILE"
export BRICKBACK_ENV_FILE="$ENV_FILE"

env_file_value() {
  name="$1"
  fallback="${2:-}"
  value="$(
    {
      grep -E "^${name}=" "$ENV_FILE" || true
      grep -E "^${name}=" "$IMAGE_ENV_FILE" || true
    } | tail -n 1 | cut -d= -f2-
  )"
  value="${value%\"}"
  value="${value#\"}"
  if [ -n "$value" ]; then
    printf '%s' "$value"
  else
    printf '%s' "$fallback"
  fi
}

sql_quote() {
  printf "%s" "$1" | sed "s/'/''/g"
}

wait_for_keycloak_admin() {
  keycloak_ready=false
  for attempt in $(seq 1 40); do
    if docker compose --env-file "$ENV_FILE" --env-file "$IMAGE_ENV_FILE" -f "$COMPOSE_FILE" exec -T keycloak sh -lc '
        /opt/keycloak/bin/kcadm.sh config credentials \
          --server http://localhost:8080 \
          --realm master \
          --user "${ADMIN_USER:-$KEYCLOAK_ADMIN}" \
          --password "${ADMIN_PASSWORD:-$KEYCLOAK_ADMIN_PASSWORD}" >/dev/null 2>&1
      '; then
      keycloak_ready=true
      break
    fi
    sleep 5
  done

  if [ "$keycloak_ready" != "true" ]; then
    echo "Keycloak admin API did not become ready in time" >&2
    exit 1
  fi
}

STOP_HOST_NGINX="$(grep -E '^STOP_HOST_NGINX=' "$ENV_FILE" | tail -n 1 | cut -d= -f2- || true)"
if [ "$STOP_HOST_NGINX" = "true" ]; then
  sudo -n /usr/bin/systemctl disable --now nginx
fi

docker compose \
  --env-file "$ENV_FILE" \
  --env-file "$IMAGE_ENV_FILE" \
  -f "$COMPOSE_FILE" \
  pull

docker compose \
  --env-file "$ENV_FILE" \
  --env-file "$IMAGE_ENV_FILE" \
  -f "$COMPOSE_FILE" \
  up -d --remove-orphans --force-recreate

echo "Waiting for Keycloak admin API..."
wait_for_keycloak_admin

echo "Synchronizing Keycloak SMTP settings..."
MAIL_HOST_VALUE="$(env_file_value MAIL_HOST "")"
MAIL_FROM_VALUE="$(env_file_value MAIL_FROM "")"
if [ -z "$MAIL_HOST_VALUE" ] || [ -z "$MAIL_FROM_VALUE" ]; then
  echo "Skipping Keycloak SMTP sync because MAIL_HOST or MAIL_FROM is not set"
else
  POSTGRES_USER_VALUE="$(env_file_value POSTGRES_USER "")"
  DATABASE_VALUE="$(env_file_value DATABASE user)"
  MAIL_PORT_VALUE="$(env_file_value MAIL_PORT 587)"
  MAIL_USER_VALUE="$(env_file_value MAIL_USER "")"
  MAIL_PASSWORD_VALUE="$(env_file_value MAIL_PASSWORD "")"
  MAIL_STARTTLS_VALUE="$(env_file_value MAIL_STARTTLS_ENABLE true)"
  MAIL_SSL_VALUE="$(env_file_value MAIL_SSL_ENABLE false)"
  MAIL_AUTH_VALUE="$(env_file_value MAIL_SMTP_AUTH "")"
  if [ -z "$MAIL_AUTH_VALUE" ]; then
    MAIL_AUTH_VALUE=false
    if [ -n "$MAIL_USER_VALUE" ]; then
      MAIL_AUTH_VALUE=true
    fi
  fi

  realm_id="$(
    docker compose --env-file "$ENV_FILE" --env-file "$IMAGE_ENV_FILE" -f "$COMPOSE_FILE" exec -T postgres \
      psql -U "$POSTGRES_USER_VALUE" -d "$DATABASE_VALUE" -Atc "select id from realm where name = 'dev'"
  )"
  if [ -z "$realm_id" ]; then
    echo "Could not find Keycloak dev realm for SMTP sync" >&2
    exit 1
  fi

  docker compose --env-file "$ENV_FILE" --env-file "$IMAGE_ENV_FILE" -f "$COMPOSE_FILE" exec -T postgres \
    psql -U "$POSTGRES_USER_VALUE" -d "$DATABASE_VALUE" >/dev/null <<SQL
insert into realm_smtp_config (realm_id, name, value) values
  ('$(sql_quote "$realm_id")', 'host', '$(sql_quote "$MAIL_HOST_VALUE")'),
  ('$(sql_quote "$realm_id")', 'port', '$(sql_quote "$MAIL_PORT_VALUE")'),
  ('$(sql_quote "$realm_id")', 'from', '$(sql_quote "$MAIL_FROM_VALUE")'),
  ('$(sql_quote "$realm_id")', 'fromDisplayName', 'Brickback'),
  ('$(sql_quote "$realm_id")', 'replyTo', '$(sql_quote "$MAIL_FROM_VALUE")'),
  ('$(sql_quote "$realm_id")', 'auth', '$(sql_quote "$MAIL_AUTH_VALUE")'),
  ('$(sql_quote "$realm_id")', 'user', '$(sql_quote "$MAIL_USER_VALUE")'),
  ('$(sql_quote "$realm_id")', 'password', '$(sql_quote "$MAIL_PASSWORD_VALUE")'),
  ('$(sql_quote "$realm_id")', 'starttls', '$(sql_quote "$MAIL_STARTTLS_VALUE")'),
  ('$(sql_quote "$realm_id")', 'ssl', '$(sql_quote "$MAIL_SSL_VALUE")')
on conflict (realm_id, name) do update set value = excluded.value;
SQL

  docker compose --env-file "$ENV_FILE" --env-file "$IMAGE_ENV_FILE" -f "$COMPOSE_FILE" restart keycloak
  echo "Waiting for Keycloak admin API after SMTP sync..."
  wait_for_keycloak_admin
fi

echo "Synchronizing Keycloak spring-app client URLs..."
docker compose --env-file "$ENV_FILE" --env-file "$IMAGE_ENV_FILE" -f "$COMPOSE_FILE" exec -T keycloak sh -lc '
  client_id="$(/opt/keycloak/bin/kcadm.sh get clients -r dev -q clientId=spring-app --fields id --format csv --noquotes | tail -n 1)"
  if [ -z "$client_id" ]; then
    echo "Could not find Keycloak client spring-app in realm dev" >&2
    exit 1
  fi

  /opt/keycloak/bin/kcadm.sh update "clients/$client_id" -r dev \
    -s "redirectUris=[\"${BASE_URL}/login/oauth2/code/keycloak\",\"http://localhost:8081/login/oauth2/code/keycloak\"]" \
    -s "webOrigins=[\"${BASE_URL}\",\"http://localhost:8081\"]"
'

docker image prune -f
