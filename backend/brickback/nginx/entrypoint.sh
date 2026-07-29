#!/bin/sh
set -e

NGINX_TEMPLATE="${NGINX_TEMPLATE:-/etc/nginx/templates/default.conf.template}"

envsubst '${SERVER_NAME} ${APP_HOST} ${APP_PORT} ${TLS_CERTIFICATE} ${TLS_CERTIFICATE_KEY}' \
  < "$NGINX_TEMPLATE" \
  > /etc/nginx/conf.d/default.conf

exec nginx -g 'daemon off;'
