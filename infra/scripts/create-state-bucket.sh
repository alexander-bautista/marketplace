#!/usr/bin/env bash
# Creates the private, versioned bucket that holds Terraform's state, and turns on the services
# Terraform needs before it can manage anything. Safe to run twice.
# Usage: scripts/create-state-bucket.sh <project-id> [region]     Needs gcloud, signed in.
set -euo pipefail

PROJECT_ID="${1:?usage: $0 <project-id> [region]}"
REGION="${2:-us-central1}"
BUCKET="$PROJECT_ID-terraform-state"

gcloud services enable \
  serviceusage.googleapis.com cloudresourcemanager.googleapis.com storage.googleapis.com \
  --project "$PROJECT_ID"

existing="$(gcloud storage buckets list --project "$PROJECT_ID" --filter "name=$BUCKET" --format 'value(name)')"
if [[ -z "$existing" ]]; then
  gcloud storage buckets create "gs://$BUCKET" --project "$PROJECT_ID" --location "$REGION" \
    --uniform-bucket-level-access --public-access-prevention
fi

# Also on an existing bucket, so a second run repairs a setting changed by hand.
gcloud storage buckets update "gs://$BUCKET" --project "$PROJECT_ID" \
  --versioning --uniform-bucket-level-access --public-access-prevention

echo "State bucket ready. Put this in backend.hcl:"
echo "  bucket = \"$BUCKET\""
echo "  prefix = \"marketplace\""
