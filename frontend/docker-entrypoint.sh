#!/bin/sh
set -e
if [ -z "$CORE_API_UPSTREAM" ] || [ "$CORE_API_UPSTREAM" = "http://core-api:8080" ]; then
  if [ -n "$CORE_API_HOST" ] && [ -n "$CORE_API_PORT" ]; then
    export CORE_API_UPSTREAM="http://${CORE_API_HOST}:${CORE_API_PORT}"
    export CORE_API_HOST_HEADER="$CORE_API_HOST"
  fi
fi
if [ -z "$GATEWAY_UPSTREAM" ] || [ "$GATEWAY_UPSTREAM" = "http://realtime-gateway:4000" ]; then
  if [ -n "$GATEWAY_HOST" ] && [ -n "$GATEWAY_PORT" ]; then
    export GATEWAY_UPSTREAM="http://${GATEWAY_HOST}:${GATEWAY_PORT}"
    export GATEWAY_HOST_HEADER="$GATEWAY_HOST"
  fi
fi
exec /docker-entrypoint.sh "$@"
