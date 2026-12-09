#!/usr/bin/env bash
# Starts the image against postgres as the compose deployment does and checks what it answers.
# Usage: scripts/smoke-test-image.sh <image>
set -euo pipefail

image="${1:?usage: $0 <image>}"
network="cookpal-smoke-$$"
containers=()

cleanup() {
  if [ "${#containers[@]}" -gt 0 ]; then
    docker rm -f "${containers[@]}" >/dev/null 2>&1 || true
  fi
  docker network rm "$network" >/dev/null 2>&1 || true
}
trap cleanup EXIT

fail() {
  echo "FAIL $*" >&2
  exit 1
}

# wait_healthy <container> <seconds>: the image's own HEALTHCHECK decides.
wait_healthy() {
  local id=$1 status
  for _ in $(seq 1 "$2"); do
    status=$(docker inspect -f '{{.State.Health.Status}}' "$id")
    case "$status" in
      healthy) return ;;
      unhealthy) break ;;
    esac
    sleep 1
  done
  docker logs "$id" >&2
  fail "$id did not become healthy (last status: $status)"
}

# check <method> <path> <expected status> <expected pattern in headers+body, or ''> [curl arguments...]
check() {
  local method=$1 path=$2 status=$3 pattern=$4 response
  shift 4
  response=$(curl -s -D - -X "$method" "$@" "$base$path" | tr -d '\r') || fail "$method $path: request failed"
  if ! head -n 1 <<<"$response" | grep -q " $status"; then
    fail "$method $path expected status $status, got $(head -n 1 <<<"$response")"
  fi
  if [ -n "$pattern" ] && ! grep -qiE "$pattern" <<<"$response"; then
    fail "$method $path does not match '$pattern'"
  fi
  echo "ok   $method $path -> $status ${pattern:+($pattern)}"
}

docker network create "$network" >/dev/null
containers+=("$(docker run -d --network "$network" --network-alias postgres --health-cmd 'pg_isready -U cookpal' \
  --health-interval 1s -e POSTGRES_USER=cookpal -e POSTGRES_PASSWORD=smoke -e POSTGRES_DB=cookpal postgres:16-alpine)")
wait_healthy "${containers[0]}" 60

containers+=("$(docker run -d --network "$network" -p 127.0.0.1::8080 --health-interval 2s --health-start-period 180s \
  -e DB_URI=jdbc:postgresql://postgres:5432/cookpal -e DB_USERNAME=cookpal -e DB_PASSWORD=smoke \
  -e INSTANCE_URL=http://localhost "$image")")
app=${containers[1]}
base="http://127.0.0.1:$(docker port "$app" 8080/tcp | head -n 1 | sed 's/.*://')"
wait_healthy "$app" 180
echo "ok   started: migrations applied and the schema validated against postgres"

echo "== anonymous"
check GET /actuator/health 200 '"status":"UP"'
check GET /api/v1/instance 200 '"setupRequired":true'
check GET /admin/ 200 '<title>CookPal admin</title>'
check GET /api/v1/legal/terms 200 'content-type: text/html'
check GET /api/v1/weekplan/2026-01-05/to/2026-01-11 401 ''

echo "== first administrator"
json=(-H 'Content-Type: application/json' -d '{"emailAddress":"admin@example.com","password":"smoke-test-password"}')
check POST /api/v1/setup 204 '' "${json[@]}"
token=$(curl -s "${json[@]}" "$base/api/v1/users/login" | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')
[ -n "$token" ] || fail "login returned no token"
echo "ok   POST /api/v1/users/login -> token"
auth=(-H "Authorization: Bearer $token")
check GET /api/v1/instance 200 '"setupRequired":false'
check GET /api/v1/weekplan/2026-01-05/to/2026-01-11 200 'application/json' "${auth[@]}"

# The shipped catalogue is imported in the background once the server is up.
for _ in $(seq 1 120); do
  if curl -s "${auth[@]}" "$base/api/v1/catalogue/search?q=Mehl" | grep -q '"id"'; then
    echo "ok   GET /api/v1/catalogue/search?q=Mehl -> foods"
    echo "all checks passed"
    exit 0
  fi
  sleep 1
done
fail "the catalogue search found nothing for Mehl"
