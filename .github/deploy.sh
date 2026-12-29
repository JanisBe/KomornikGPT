#!/bin/sh
set -eu
umask 077
cd /home/opc

work=$(mktemp -d .deploy.XXXXXXXX)
trap 'rm -f "$work/compose" "$work/env" "$work/image" "$work/previous"; rmdir "$work"' EXIT
printf '%s' "$COMPOSE_B64" | base64 -d > "$work/compose"
printf 'APP_IMAGE=%s\n' "$NEW_IMAGE" > "$work/image"

# Migrate settings embedded in the legacy Compose on the VM only.
cp .env "$work/env"
for key in SPRING_DATASOURCE_URL SPRING_DATASOURCE_USERNAME ANDROID_APP_LINKS_RELEASE_SHA256; do
  if ! grep -q "^$key=" .env && [ -f docker-compose.yml ]; then
    value=$(sed -n "s/^ *- $key=//p" docker-compose.yml)
    case "$value" in
      ''|*"'"*|*'$'*) echo "Missing or invalid $key in .env"; exit 1 ;;
    esac
    printf "\n%s='%s'\n" "$key" "$value" >> "$work/env"
  fi
done

candidate() {
  docker compose --project-directory /home/opc -f "$work/compose" \
    --env-file "$work/env" --env-file "$work/image" "$@"
}
compose() {
  docker compose -f docker-compose.yml --env-file .env --env-file .deploy.env "$@"
}
start_app() {
  compose up -d --no-deps --pull never --wait --wait-timeout 600 app
}

export APP_IMAGE="$NEW_IMAGE"
candidate config --quiet
candidate pull app
previous=""
rollback=komornik-gpt-rollback:local
if [ -f docker-compose.yml ]; then
  cp docker-compose.yml "$work/previous"
  previous=$(docker inspect --format='{{.Image}}' komornik-gpt 2>/dev/null || true)
  if [ -n "$previous" ]; then
    docker image tag "$previous" "$rollback"
  fi
fi

if ! cmp -s .env "$work/env"; then
  mv "$work/env" .env
fi
touch .deploy.env
mv "$work/compose" docker-compose.yml
start_time=$(date +%s)
if start_app && mv "$work/image" .deploy.env; then
  echo "Compose startup including health checks (seconds) $(( $(date +%s) - start_time ))"
  compose logs --no-color app 2>&1 | grep -E 'Using AOT-linked classes|\[warning\]\[aot\]|Starting (native|AOT-processed)|Started KomornikApp in' || echo "Startup metrics unavailable"
  compose exec -T app grep -E '^(Name|VmRSS|VmHWM|VmSwap):' /proc/1/status || echo "Memory metrics unavailable"
else
  echo "Deployment failed"
  if [ -f "$work/previous" ]; then
    mv "$work/previous" docker-compose.yml
  fi
  if [ -n "$previous" ]; then
    export APP_IMAGE="$rollback"
    start_app
    printf 'APP_IMAGE=%s\n' "$rollback" > "$work/image"
    mv "$work/image" .deploy.env
    echo "Restored previous Compose and image"
  fi
  exit 1
fi
