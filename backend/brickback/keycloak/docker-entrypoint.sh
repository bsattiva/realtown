#!/bin/sh
set -eu

forgot_password_url="${BRICKBACK_FORGOT_PASSWORD_URL:-http://localhost:8081/forgot-password}"
template="/opt/keycloak/themes/brickback/login/resources/js/forgot-password-link.js.template"
target="/opt/keycloak/themes/brickback/login/resources/js/forgot-password-link.js"
escaped_forgot_password_url="$(printf '%s\n' "$forgot_password_url" | sed 's/[&|\\]/\\&/g')"

sed "s|__BRICKBACK_FORGOT_PASSWORD_URL__|${escaped_forgot_password_url}|g" "$template" > "$target"

exec /opt/keycloak/bin/kc.sh "$@"
