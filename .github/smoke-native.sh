#!/usr/bin/env bash
set -euo pipefail

# No published ports or external networking. The app shares only PostgreSQL's loopback.
image=komornik-native:test
options=()
if [[ ${1:-} == --benchmark ]]; then
  image=${2:?provide a native image tag}
  options=(-c shared_preload_libraries=pg_stat_statements -c pg_stat_statements.track_utility=off)
fi
db=$(docker run -d --rm --network none -e POSTGRES_HOST_AUTH_METHOD=trust postgres:17-alpine "${options[@]}")
app=
mail=
# shellcheck disable=SC2329 # Invoked by the EXIT trap.
cleanup() {
  local result=$?
  if [[ -n "$app" ]]; then
    if [[ "$result" != 0 ]]; then docker logs --tail 120 "$app" || true; fi
    docker rm -f "$app" >/dev/null
  fi
  if [[ -n "$mail" ]]; then docker rm -f "$mail" >/dev/null; fi
  docker rm -f "$db" >/dev/null
}
trap cleanup EXIT
mail=$(docker run -d --rm --network "container:$db" maildev/maildev:2.2.1)
for _ in {1..30}; do
  if docker exec "$db" pg_isready -h 127.0.0.1 -U postgres -q; then break; fi
  sleep 1
done
docker exec "$db" pg_isready -h 127.0.0.1 -U postgres

app=$(docker create --network "container:$db" --memory=945m \
  -e KOMORNIK_METRICS_REPORT_INTERVAL=1s -e KOMORNIK_METRICS_IMAGE=smoke \
  -e SPRING_PROFILES_ACTIVE=prod -e SPRING_MAIL_HOST=127.0.0.1 -e SPRING_MAIL_USERNAME=test@example.invalid -e SPRING_MAIL_PORT=1025 \
  -e SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH=false -e SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_REQUIRED=false \
  -e SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=false \
  -e SPRING_MAIL_PROPERTIES_MAIL_FROM=test@example.invalid \
  -e SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1/postgres \
  -e SPRING_DATASOURCE_USERNAME=postgres -e SPRING_JPA_HIBERNATE_DDL_AUTO=update \
  -e JWT_COOKIE_DOMAIN=localhost -e WEBAUTHN_RP_ID=localhost -e FRONTEND_URL=https://localhost \
  -e SERVER_SSL_KEY_STORE=/app/test.p12 -e SERVER_SSL_KEY_STORE_TYPE=PKCS12 \
  -e SERVER_SSL_KEY_ALIAS=tomcat -e SERVER_SSL_KEY_STORE_PASSWORD=changeit \
  "$image")
docker run --rm --network none --entrypoint sh eclipse-temurin:25-jre -ec '
  keytool -genkeypair -alias tomcat -keyalg RSA -keystore /tmp/test.p12 -storepass changeit -dname CN=localhost
  chmod 644 /tmp/test.p12
  tar -C /tmp -cf - test.p12
' | docker cp - "$app:/app"
docker start "$app"
for _ in {1..90}; do
  if ! docker exec "$app" true; then exit 1; fi
  if docker exec "$app" curl -kfs --max-time 3 https://localhost/actuator/health/readiness >/dev/null; then
    docker exec "$app" curl -kfsS -c /tmp/cookies https://localhost/index.html | grep -i '<app-root' >/dev/null
    for resource in index.html ngsw.json ngsw-worker.js; do
      docker exec "$app" curl -kfsS -D - -o /dev/null "https://localhost/$resource" \
        | grep -i '^cache-control:.*no-transform' >/dev/null
    done
    docker exec "$app" curl -kfsS https://localhost/actuator/health
    # Check cookie serialization without following the redirect to Google.
    docker exec "$app" curl -kfsS -D - -o /dev/null https://localhost/oauth2/authorization/google \
      | grep -i '^set-cookie: oauth2_auth_request=' >/dev/null
    # Exercise Flyway, Spring Data, JWT generation and authenticated JSON responses.
    docker exec -i "$db" psql -U postgres -v ON_ERROR_STOP=1 <<'SQL'
SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1;
CREATE EXTENSION pgcrypto;
INSERT INTO users (username,email,password,name,enabled,role)
VALUES ('smoke','smoke@example.invalid',crypt('test-only',gen_salt('bf')),'Smoke',true,'USER'),
       ('other','other@example.invalid',crypt('test-only',gen_salt('bf')),'Other',true,'USER');
SQL
    token=$(docker exec "$app" awk '$6=="XSRF-TOKEN" {print $7}' /tmp/cookies)
    test -n "$token"
    docker exec "$app" curl -kfsS -b /tmp/cookies -c /tmp/cookies -H "X-XSRF-TOKEN: $token" \
      --json '{"email":"smoke@example.invalid","password":"test-only"}' https://localhost/api/auth/login >/dev/null
    docker exec "$app" curl -kfsS -b /tmp/cookies -c /tmp/cookies https://localhost/api/v1/dashboard | grep '"totals"' >/dev/null
    if [[ ${1:-} == --benchmark ]]; then
      bash .github/benchmark-native.sh "$db" "$app"
      exit 0
    fi
    node .github/smoke-passkey.cjs "$app"
    node .github/smoke-domain.cjs "$app"
    # Check another observation after the first scheduled snapshot.
    sleep 2
    latency='endpoint_latency image=smoke method=GET uri=/api/v1/dashboard status=200 .*window_requests=([2-9]|[1-9][0-9]+) p50_ms=[0-9.]+ p95_ms=[0-9.]+ p99_ms=[0-9.]+'
    previous=$(docker logs "$app" 2>&1 | grep -cE "$latency" || true)
    docker exec "$app" curl -kfsS -b /tmp/refreshed https://localhost/api/v1/dashboard >/dev/null
    for _ in {1..10}; do
      sleep 1
      if [[ $(docker logs "$app" 2>&1 | grep -cE "$latency" || true) -gt "$previous" ]]; then
        break
      fi
    done
    [[ $(docker logs "$app" 2>&1 | grep -cE "$latency" || true) -gt "$previous" ]]
    docker logs "$app" 2>&1 | grep -E "$latency" | tail -1 | awk '
      { split($(NF-2),a,"="); split($(NF-1),b,"="); split($NF,c,"="); print
        if (!(a[2]+0 > 0 && b[2]+0 >= a[2]+0 && c[2]+0 >= b[2]+0)) exit 1 }'
    docker logs "$app" 2>&1 | grep 'process_counters image=smoke' | tail -1
    docker logs "$app" 2>&1 | grep 'Started KomornikApp in'
    docker exec "$app" grep -E 'VmRSS|VmHWM|VmSwap' /proc/1/status
    exit 0
  fi
  sleep 1
done
exit 1
