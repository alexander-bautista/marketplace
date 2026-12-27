#!/usr/bin/env bash
# Prints true when <commit> must be delivered, false when there is nothing to do. The reason goes to stderr.
# It compares with the version in Cloud Run, not with the previous commit: a failed delivery stays pending.
# Usage: scripts/delivery/needs-delivery.sh <commit>     Needs the full Git history.
set -euo pipefail

COMMIT="${1:?usage: $0 <commit>}"
REGION="us-central1"

answer() {
  echo "$2" >&2
  echo "$1"
  exit 0
}

head="$(git ls-remote origin refs/heads/main | cut -f1)"
[[ "$COMMIT" == "$head" ]] || answer false "main has a newer commit, whose own run delivers it."

service="$(gcloud run services describe order-service --region="$REGION" \
  --format='csv[no-heading](status.latestCreatedRevisionName,status.latestReadyRevisionName,spec.template.metadata.labels.commit)')"
IFS=, read -r created ready deployed <<<"$service"

[[ -n "$deployed" ]] || answer true "The service has never been delivered."
[[ "$created" == "$ready" ]] || answer true "The last version never became ready."
git cat-file -e "$deployed^{commit}" 2>/dev/null || answer true "The running commit is not in the history of main."

# 0 = no differences, 1 = differences, anything else = Git failed.
status=0
git diff --quiet "$deployed" "$COMMIT" -- \
  order-service ':(exclude)order-service/docs' ':(exclude,glob)order-service/**/*.md' || status=$?
case "$status" in
  0) answer false "order-service is the same as the running version, $deployed." ;;
  1) answer true "order-service changed since the running version, $deployed." ;;
  *) exit "$status" ;;
esac
