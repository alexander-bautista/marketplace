#!/usr/bin/env bash
# Development and tests only: creates the user of the service. In the cloud, Terraform creates it.
# The Postgres image runs this once, on an empty database, after roles.sql.
set -euo pipefail

psql --set ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  --set password="${ORDER_APP_PASSWORD:?set ORDER_APP_PASSWORD in .env}" <<'SQL'
CREATE ROLE order_app LOGIN PASSWORD :'password' IN ROLE order_writer;
SQL
