#!/bin/sh
set -e
nameserver=$(awk '/^nameserver/ { print $2; exit }' /etc/resolv.conf)
if [ -n "$nameserver" ]; then
  export NGINX_RESOLVER="$nameserver"
fi
if [ -n "$CORE_API_HOST" ] && [ -n "$CORE_API_PORT" ]; then
  export CORE_API_UPSTREAM="http://${CORE_API_HOST}:${CORE_API_PORT}"
  export CORE_API_HOST_HEADER="$CORE_API_HOST"
fi
if [ -n "$GATEWAY_HOST" ] && [ -n "$GATEWAY_PORT" ]; then
  export GATEWAY_UPSTREAM="http://${GATEWAY_HOST}:${GATEWAY_PORT}"
  export GATEWAY_HOST_HEADER="$GATEWAY_HOST"
fi
exec /docker-entrypoint.sh "$@"
