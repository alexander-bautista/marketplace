#!/usr/bin/env bash
# Checks the image-level scenarios of the service-runtime spec against a built image.
# Usage: scripts/smoke-test-image.sh <image>     Needs Docker and curl.
set -euo pipefail

IMAGE="${1:?usage: $0 <image>}"
POSTGRES_IMAGE="postgres:18"
STARTUP_TIMEOUT_SECONDS=90
SHUTDOWN_LIMIT_SECONDS=10

RUN_ID="order-smoke-$$"
NETWORK="$RUN_ID"
POSTGRES="$RUN_ID-postgres"
DB_USER="smoke"
DB_PASSWORD="smoke-$RANDOM$RANDOM" # throwaway: the database lives only during this run
CONTAINERS=("$POSTGRES")

cleanup() {
  docker rm --force --volumes "${CONTAINERS[@]}" >/dev/null 2>&1 || true
  docker network rm "$NETWORK" >/dev/null 2>&1 || true
}
trap cleanup EXIT

pass() { echo "PASS  $1"; }

# fail <message> [container whose logs explain the failure]
fail() {
  echo "FAIL  $1" >&2
  if [[ -n "${2:-}" ]]; then docker logs --tail 40 "$2" >&2 || true; fi
  exit 1
}

# start_service <name> <database> [docker run options...]
start_service() {
  local name="$RUN_ID-$1" database="$2"
  shift 2
  CONTAINERS+=("$name")
  docker run --detach --name "$name" --network "$NETWORK" \
    --env SPRING_DATASOURCE_URL="jdbc:postgresql://$POSTGRES:5432/$database" \
    --env SPRING_DATASOURCE_USERNAME="$DB_USER" \
    --env SPRING_DATASOURCE_PASSWORD="$DB_PASSWORD" \
    "$@" "$IMAGE" >/dev/null
}

is_running() { [[ "$(docker inspect --format '{{.State.Running}}' "$1")" == "true" ]]; }

# expect_up <name> <container port> <path>: waits until the endpoint answers 200 with status UP
expect_up() {
  local name="$RUN_ID-$1" port="$2" path="$3" address body
  local deadline=$((SECONDS + STARTUP_TIMEOUT_SECONDS))
  while ((SECONDS < deadline)); do
    is_running "$name" || fail "$1 exited before $path was UP" "$name"
    address="$(docker port "$name" "$port/tcp" | head -n 1)"
    if body="$(curl --silent --fail --max-time 5 "http://$address$path")" &&
      [[ "$body" == *'"status":"UP"'* ]]; then
      return
    fi
    sleep 1
  done
  fail "$1: $path was not UP on port $port after $STARTUP_TIMEOUT_SECONDS s" "$name"
}

# wait_for_exit <name>: waits until the container exits by itself
wait_for_exit() {
  local name="$RUN_ID-$1" deadline=$((SECONDS + STARTUP_TIMEOUT_SECONDS))
  while is_running "$name"; do
    ((SECONDS < deadline)) || fail "$1 is still running, but it should have exited" "$name"
    sleep 1
  done
}

# expect_startup_failure <name>: waits until the container exits by itself with a non-zero status
expect_startup_failure() {
  wait_for_exit "$1"
  [[ "$(docker inspect --format '{{.State.ExitCode}}' "$RUN_ID-$1")" != "0" ]] ||
    fail "$1 exited with status 0, but its startup should fail" "$RUN_ID-$1"
}

# expect_success <name>: waits until the container exits by itself with status 0
expect_success() {
  wait_for_exit "$1"
  [[ "$(docker inspect --format '{{.State.ExitCode}}' "$RUN_ID-$1")" == "0" ]] ||
    fail "$1 exited with an error" "$RUN_ID-$1"
}

# expect_log <name> <extended regex>
expect_log() {
  local logs
  logs="$(docker logs "$RUN_ID-$1" 2>&1)"
  grep --quiet --extended-regexp "$2" <<<"$logs" || fail "$1: no log line matches '$2'" "$RUN_ID-$1"
}

query() {
  docker exec "$POSTGRES" psql --username "$DB_USER" --dbname "$1" --tuples-only --no-align --command "$2"
}

docker image inspect "$IMAGE" >/dev/null 2>&1 || fail "image $IMAGE does not exist; build it first"

# --- Image contents ---------------------------------------------------------

user="$(docker image inspect --format '{{.Config.User}}' "$IMAGE")"
uid="$(docker run --rm --entrypoint id "$IMAGE" -u)"
[[ -n "$user" && "$user" != root* && "$uid" != "0" ]] || fail "runs as root (user '$user', uid $uid)"
pass "runs as a non-root user (uid $uid)"

CONTAINERS+=("$RUN_ID-files")
docker create --name "$RUN_ID-files" "$IMAGE" >/dev/null
files="$(docker export "$RUN_ID-files" | tar -tf -)"
grep --quiet 'OrderServiceApplication.class$' <<<"$files" || fail "the application classes are not in the image"
unwanted="$(grep -E '\.java$|(^|/)(pom\.xml|mvnw?|\.m2|\.mvn|maven|javac)(/|$)' <<<"$files" || true)"
[[ -z "$unwanted" ]] || fail "source code or build tools in the image: $unwanted"
pass "no source code or build tools"

image_env="$(docker image inspect --format '{{range .Config.Env}}{{println .}}{{end}}' "$IMAGE")"
properties="$(docker run --rm --entrypoint sh "$IMAGE" -c 'cat BOOT-INF/classes/application*.properties')"
if grep --ignore-case --extended-regexp 'datasource|password|jdbc:' <<<"$image_env
$properties"; then
  fail "database configuration in the image environment or packaged properties"
fi
pass "no database credentials in the image"

# --- Runtime ----------------------------------------------------------------

docker network create "$NETWORK" >/dev/null
docker run --detach --name "$POSTGRES" --network "$NETWORK" \
  --env POSTGRES_USER="$DB_USER" --env POSTGRES_PASSWORD="$DB_PASSWORD" --env POSTGRES_DB=orders \
  "$POSTGRES_IMAGE" >/dev/null
# Over TCP: while the image initializes, its temporary server listens only on the Unix socket.
deadline=$((SECONDS + STARTUP_TIMEOUT_SECONDS))
until docker exec "$POSTGRES" pg_isready --quiet --host 127.0.0.1 --username "$DB_USER" --dbname orders; do
  ((SECONDS < deadline)) || fail "Postgres did not start" "$POSTGRES"
  sleep 1
done
query orders 'CREATE DATABASE orders_empty' >/dev/null
query orders 'CREATE DATABASE orders_job' >/dev/null

HISTORY='SELECT installed_rank, version, checksum, installed_on, success FROM flyway_schema_history ORDER BY 1'

# How the migration job runs the image: no web server, so it migrates and exits.
MIGRATE_AND_EXIT=(--env SPRING_MAIN_WEB_APPLICATION_TYPE=none)

# These do not depend on each other, so they start together to keep the run short.
start_service default orders --publish 127.0.0.1::8080
start_service flyway-off-empty orders_empty --env SPRING_FLYWAY_ENABLED=false
CONTAINERS+=("$RUN_ID-no-datasource")
docker run --detach --name "$RUN_ID-no-datasource" "$IMAGE" >/dev/null
start_service job-first orders_job "${MIGRATE_AND_EXIT[@]}"
start_service job-refused orders_job "${MIGRATE_AND_EXIT[@]}" --env SPRING_DATASOURCE_PASSWORD=wrong

expect_up default 8080 /actuator/health
pass "listens on 8080 when PORT is not set"
expect_up default 8080 /actuator/health/liveness
expect_up default 8080 /actuator/health/readiness
pass "liveness and readiness are UP"
history_before="$(query orders "$HISTORY")"
[[ -n "$history_before" ]] || fail "no migration was applied on startup" "$RUN_ID-default"
pass "Flyway migrates an empty database by default"

stop_started=$SECONDS
docker stop --timeout 30 "$RUN_ID-default" >/dev/null
stop_seconds=$((SECONDS - stop_started))
exit_code="$(docker inspect --format '{{.State.ExitCode}}' "$RUN_ID-default")"
# 143 = 128 + SIGTERM: the JVM got the signal and shut down by itself. 137 would mean it was killed.
[[ "$exit_code" == "143" ]] || fail "exit status after SIGTERM is $exit_code, expected 143" "$RUN_ID-default"
((stop_seconds < SHUTDOWN_LIMIT_SECONDS)) || fail "took $stop_seconds s to exit after SIGTERM" "$RUN_ID-default"
pass "exits within $SHUTDOWN_LIMIT_SECONDS s of SIGTERM (${stop_seconds} s)"

start_service custom-port orders --env PORT=9090 --env SPRING_FLYWAY_ENABLED=false --publish 127.0.0.1::9090
expect_up custom-port 9090 /actuator/health
pass "listens on PORT=9090"
expect_up custom-port 9090 /actuator/health/readiness
[[ "$(query orders "$HISTORY")" == "$history_before" ]] || fail "the migration history changed with Flyway off"
pass "Flyway off on a migrated database: starts, history unchanged"

expect_startup_failure flyway-off-empty
expect_log flyway-off-empty 'Schema.validation'
tables="$(query orders_empty "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'")"
[[ "$tables" == "0" ]] || fail "Flyway off on an empty database created $tables tables"
pass "Flyway off on an empty database: startup fails, no table created"

expect_startup_failure no-datasource
expect_log no-datasource "Failed to configure a DataSource"
pass "missing datasource URL: startup fails and names the datasource"

expect_success job-first
job_history="$(query orders_job "$HISTORY")"
[[ -n "$job_history" ]] || fail "the job applied no migration" "$RUN_ID-job-first"
job_log="$(docker logs "$RUN_ID-job-first" 2>&1)"
if grep --quiet 'Tomcat' <<<"$job_log"; then
  fail "the job started a web server" "$RUN_ID-job-first"
fi
pass "migrate and exit: migrates an empty database and exits with status 0"

expect_startup_failure job-refused
expect_log job-refused 'password authentication failed'
pass "migrate and exit: refused credentials exit with an error that names the cause"

start_service job-again orders_job "${MIGRATE_AND_EXIT[@]}"
expect_success job-again
[[ "$(query orders_job "$HISTORY")" == "$job_history" ]] || fail "the second job changed the migration history"
pass "migrate and exit: nothing to apply, history unchanged"

echo "All image checks passed for $IMAGE"
