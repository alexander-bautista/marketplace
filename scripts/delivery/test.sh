#!/usr/bin/env bash
# Tests the two decisions of a delivery with a fake gcloud: no account, no calls to Google Cloud.
# Usage: scripts/delivery/test.sh
set -euo pipefail

SCRIPTS="$(cd "$(dirname "$0")" && pwd)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
FAILURES=0

# check <name> <expected> <actual>
check() {
  if [[ "$2" == "$3" ]]; then
    echo "PASS  $1"
  else
    echo "FAIL  $1: expected '$2', got '$3'" >&2
    FAILURES=$((FAILURES + 1))
  fi
}

mkdir "$WORK/bin"
cat > "$WORK/bin/gcloud" <<'FAKE'
#!/usr/bin/env bash
# "service" holds what Cloud Run answers. "database" has one line per look at the database: state,policy,operation.
echo "$*" >> "$FAKE/calls"
case "$*" in
  "run services describe"*) [[ -f "$FAKE/service" ]] && cat "$FAKE/service" ;;
  "sql instances describe"*) head -n 1 "$FAKE/database" | cut -d, -f1,2 ;;
  "sql operations list"*)
    head -n 1 "$FAKE/database" | cut -d, -f3
    # The last line stays, for a database that never changes.
    if (($(wc -l < "$FAKE/database") > 1)); then sed 1d "$FAKE/database" > "$FAKE/next" && mv "$FAKE/next" "$FAKE/database"; fi ;;
  "scheduler jobs run start-database"*) ;;
  *) echo "unexpected call: gcloud $*" >&2; exit 1 ;;
esac
FAKE
chmod +x "$WORK/bin/gcloud"
export PATH="$WORK/bin:$PATH" FAKE="$WORK"

# --- needs-delivery.sh, in a throwaway repository -----------------------------

export GIT_CONFIG_GLOBAL=/dev/null GIT_AUTHOR_NAME=test GIT_AUTHOR_EMAIL=test@example.com
export GIT_COMMITTER_NAME=test GIT_COMMITTER_EMAIL=test@example.com
git init --quiet --bare --initial-branch=main "$WORK/origin.git"
git init --quiet --initial-branch=main "$WORK/repo"
cd "$WORK/repo"
git remote add origin "$WORK/origin.git"

# commit <file>: changes that file, pushes to main and prints the commit
commit() {
  mkdir -p "$(dirname "$1")"
  echo "$RANDOM$RANDOM" >> "$1"
  git add --all
  git commit --quiet --message "change $1"
  git push --quiet origin main
  git rev-parse HEAD
}

# running <commit> [created] [ready]: the version Cloud Run has, and whether it became ready
running() { echo "${2:-v1},${3:-v1},$1" > "$WORK/service"; }

needs_delivery() { "$SCRIPTS/needs-delivery.sh" "$1" 2>/dev/null || echo "error"; }

first="$(commit order-service/src/App.java)"

running ""
check "nothing deployed yet: deliver" true "$(needs_delivery "$first")"

running "$first"
check "same commit: skip" false "$(needs_delivery "$first")"

commit README.md >/dev/null
commit openspec/specs/order/spec.md >/dev/null
commit order-service/README.md >/dev/null
commit infra/service.tf >/dev/null
docs="$(commit order-service/docs/architecture.md)"
check "only documentation, specs or infrastructure changed: skip" false "$(needs_delivery "$docs")"

running "$first" v2 v1
check "the last version never became ready: deliver" true "$(needs_delivery "$docs")"

running "$first"
commit order-service/src/App.java >/dev/null
later="$(commit README.md)"
check "service changed in an earlier merge that was not delivered: deliver" true "$(needs_delivery "$later")"

check "not the head of main: skip" false "$(needs_delivery "$first")"

running "0000000000000000000000000000000000000000"
check "running commit is not in the history: deliver" true "$(needs_delivery "$later")"

rm "$WORK/service"
check "Cloud Run does not answer: fail, do not guess" error "$(needs_delivery "$later")"

# --- start-database.sh --------------------------------------------------------

# start_database <looks at the database...>: prints ok or error, and how many times it asked to start it
start_database() {
  printf '%s\n' "$@" > "$WORK/database"
  : > "$WORK/calls"
  local result=ok
  POLL_SECONDS=0 TIMEOUT_SECONDS=2 "$SCRIPTS/start-database.sh" >/dev/null 2>"$WORK/errors" || result=error
  echo "$result, $(grep --count 'scheduler jobs run' "$WORK/calls" || true) starts"
}

check "running: continue at once" "ok, 0 starts" "$(start_database RUNNABLE,ALWAYS,)"

check "stopped: start it once and wait until the start finishes" "ok, 1 starts" \
  "$(start_database STOPPED,NEVER, STOPPED,NEVER, RUNNABLE,ALWAYS,start-1 RUNNABLE,ALWAYS,)"

check "reported as RUNNABLE but turned off: start it" "ok, 1 starts" \
  "$(start_database RUNNABLE,NEVER, RUNNABLE,ALWAYS,)"

check "already starting: only wait" "ok, 0 starts" \
  "$(start_database RUNNABLE,ALWAYS,start-1 RUNNABLE,ALWAYS,)"

check "stopping: wait for the stop, then start it" "ok, 1 starts" \
  "$(start_database RUNNABLE,NEVER,stop-1 STOPPED,NEVER, RUNNABLE,ALWAYS,)"

check "never available: fail" "error, 1 starts" "$(start_database STOPPED,NEVER,)"
check "the error names the database" 1 "$(grep --count 'database is not available' "$WORK/errors" || true)"

((FAILURES == 0)) || { echo "$FAILURES checks failed" >&2; exit 1; }
echo "All delivery checks passed"
