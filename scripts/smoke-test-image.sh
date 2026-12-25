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

# The port docker published for the server; a restarted container gets a new one.
find_base() {
  base="http://127.0.0.1:$(docker port "$app" 8080/tcp | head -n 1 | sed 's/.*://')"
}

# wait_for <seconds> <path> <expected pattern> [curl arguments...]
wait_for() {
  local seconds=$1 path=$2 pattern=$3
  shift 3
  for _ in $(seq 1 "$seconds"); do
    if curl -s "$@" "$base$path" | grep -q "$pattern"; then
      echo "ok   GET $path -> ($pattern)"
      return
    fi
    sleep 1
  done
  docker logs "$app" >&2
  fail "GET $path never matched '$pattern'"
}

docker network create "$network" >/dev/null
containers+=("$(docker run -d --network "$network" --network-alias postgres --health-cmd 'pg_isready -U cookpal' \
  --health-interval 1s -e POSTGRES_USER=cookpal -e POSTGRES_PASSWORD=smoke -e POSTGRES_DB=cookpal postgres:16-alpine)")
wait_healthy "${containers[0]}" 60

# The smallest memory limit supported, without swap to hide that it is too small.
containers+=("$(docker run -d --network "$network" -p 127.0.0.1::8080 --health-interval 2s --health-start-period 180s \
  --memory 384m --memory-swap 384m \
  -e DB_URI=jdbc:postgresql://postgres:5432/cookpal -e DB_USERNAME=cookpal -e DB_PASSWORD=smoke \
  -e INSTANCE_URL=http://localhost "$image")")
app=${containers[1]}
find_base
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
wait_for 120 '/api/v1/catalogue/search?q=Mehl' '"id"' "${auth[@]}"

echo "== backup and restore"
backups=/api/v1/admin/backups
check POST "$backups" 202 '' "${auth[@]}" -H 'Content-Type: application/json' \
  -d '{"content":"DATABASE_AND_IMAGES","password":"smoke-backup-password"}'
wait_for 60 "$backups" '"id":"cookpal-manual-' "${auth[@]}"
backup=$(curl -s "${auth[@]}" "$base$backups" | sed -n 's/.*"id":"\([^"]*\)".*/\1/p')
check POST "$backups/$backup/restore" 202 '' "${auth[@]}" -H 'Content-Type: application/json' \
  -d '{"password":"smoke-backup-password"}'
timeout 120 docker wait "$app" >/dev/null || fail "the server did not stop after the restore"
docker start "$app" >/dev/null
find_base
wait_healthy "$app" 180
check GET /api/v1/weekplan/2026-01-05/to/2026-01-11 401 '' "${auth[@]}"
check POST /api/v1/users/login 200 '"token"' "${json[@]}"
echo "all checks passed"
