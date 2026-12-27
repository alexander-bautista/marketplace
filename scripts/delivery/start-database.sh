#!/usr/bin/env bash
# Starts the database if it is stopped, and waits until it is available.
# It runs the scheduled job that starts it every morning, because the pipeline may not change the instance itself.
# Usage: scripts/delivery/start-database.sh
set -euo pipefail

INSTANCE="marketplace"
REGION="us-central1"
POLL_SECONDS="${POLL_SECONDS:-15}"
TIMEOUT_SECONDS="${TIMEOUT_SECONDS:-1200}" # a start took 11 and a half minutes
start_requested=false

while ((SECONDS < TIMEOUT_SECONDS)); do
  IFS=, read -r state policy <<<"$(gcloud sql instances describe "$INSTANCE" \
    --format='csv[no-heading](state,settings.activationPolicy)')"
  # Google can report RUNNABLE while a start or a stop is still in progress.
  in_progress="$(gcloud sql operations list --instance="$INSTANCE" \
    --filter='status!=DONE AND operationType=UPDATE' --format='value(name)')"

  if [[ -z "$in_progress" && "$state" == "RUNNABLE" && "$policy" == "ALWAYS" ]]; then
    echo "The database is available."
    exit 0
  fi

  if [[ -z "$in_progress" && "$policy" != "ALWAYS" && "$start_requested" == "false" ]]; then
    echo "The database is stopped. Starting it takes about 12 minutes."
    gcloud scheduler jobs run start-database --location="$REGION"
    start_requested=true
  fi

  echo "Waiting for the database ($((SECONDS / 60)) min)."
  sleep "$POLL_SECONDS"
done

echo "The database is not available after $((TIMEOUT_SECONDS / 60)) minutes. Nothing was migrated or deployed." >&2
exit 1
