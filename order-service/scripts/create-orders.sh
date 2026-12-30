#!/usr/bin/env bash
# Creates sample orders through POST /orders, so they follow the same rules as real ones.
# Usage: scripts/create-orders.sh <base url> [count, 500 by default]     Needs curl.
#
# Running it again creates nothing new: order N always has the same key and content.
# A higher count adds only the missing ones.
set -euo pipefail

BASE_URL="${1:?usage: $0 <base url> [count]}"
COUNT="${2:-500}"
PARALLEL=5 # one instance has 5 database connections

[[ "$COUNT" =~ ^[1-9][0-9]*$ ]] || { echo "count must be a positive number: $COUNT" >&2; exit 2; }

# Prints the HTTP status of the request. Explains the unexpected ones on stderr.
create_order() {
  local n="$1" market currency lines buyer response status
  local quantity=$((n % 4 + 1))
  # The catalog has these items. One order cannot mix sellers or reference currencies.
  case $((n % 6)) in
    0) market=CO currency=COP lines='{"itemId":"I-100","quantity":'$quantity'},{"itemId":"I-200","quantity":1}' ;;
    1) market=CO currency=COP lines='{"itemId":"I-300","quantity":'$quantity'}' ;;
    2) market=PA currency=USD lines='{"itemId":"I-100","quantity":'$quantity'}' ;;
    3) market=CO currency=COP lines='{"itemId":"I-400","quantity":'$quantity'}' ;;
    4) market=EC currency=USD lines='{"itemId":"I-100","quantity":'$quantity'}' ;;
    5) market=CO currency=COP lines='{"itemId":"I-200","quantity":'$quantity'}' ;;
  esac
  # sample-buyer-1 has 3 of every 5 orders, enough for several pages.
  case $((n % 5)) in
    3) buyer=sample-buyer-2 ;;
    4) buyer=sample-buyer-3 ;;
    *) buyer=sample-buyer-1 ;;
  esac
  response="$(curl --silent --show-error --max-time 60 --write-out '\n%{http_code}' \
    --request POST "$BASE_URL/orders" \
    --header 'Content-Type: application/json' --header "X-Buyer-Id: $buyer" \
    --data '{"market":"'$market'","currency":"'$currency'","idempotencyKey":"sample-'"$n"'","lines":['"$lines"']}')" || true
  status="${response##*$'\n'}"
  case "$status" in
    200 | 201) ;;
    *) echo "order $n: ${response:-no answer}" >&2 ;;
  esac
  echo "${status:-000}"
}
export -f create_order
export BASE_URL

# The first request can wait for an instance to start.
curl --silent --show-error --fail --max-time 60 "$BASE_URL/actuator/health/readiness" >/dev/null ||
  { echo "The service at $BASE_URL is not ready" >&2; exit 1; }

statuses="$(seq 1 "$COUNT" | xargs -P "$PARALLEL" -n 1 bash -c 'create_order "$1"' _)"
created="$(grep -c '^201$' <<<"$statuses" || true)"
existing="$(grep -c '^200$' <<<"$statuses" || true)"
failed=$((COUNT - created - existing))

echo "Created: $created   Already existed: $existing   Failed: $failed"
((failed == 0))
