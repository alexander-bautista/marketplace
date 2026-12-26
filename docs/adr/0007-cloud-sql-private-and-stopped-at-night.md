# ADR 0007: Cloud SQL, private and stopped at night

- **Status:** Accepted
- **Date:** 2026-12-25
- **Change:** `openspec/changes/archive/2026-12-26-provision-gcp-infrastructure`

## Context

order-service needs a PostgreSQL 18 database in Google Cloud. The project is for learning, has a budget of 20 USD per month, and nobody uses it at night. The free trial credit has expired, so every hour is paid.

## Decision

1. Cloud SQL, edition `ENTERPRISE`, size `db-f1-micro`, one zone, a disk that grows up to 20 GB, and 7 daily backups. The edition is the price tier, not a PostgreSQL version. It is written explicitly because the default for PostgreSQL 16 and later is `ENTERPRISE_PLUS`, which has no small sizes.
2. No public address. The service will connect through the private network, always encrypted.
3. The database stops at 00:00 and starts at 08:00, Bogotá time. Two Cloud Scheduler jobs call the Cloud SQL API directly.
4. Developers query it with `gcloud` through the Data API, with their Google account and read-only access ([ADR 0006](0006-separate-database-users.md)).

## Consequences

- About 7 to 8 USD per month. The table is in the [infrastructure README](../../infra/README.md#cost).
- The service does not work from 00:00 to 08:00, and a deployment at that time must start the database first.
- Terraform ignores whether the database is running, so an apply does not start it. An apply that changes users or roles needs it running.
- `db-f1-micro` has a shared processor and no availability agreement. It is not a size for real customers.
- A PostgreSQL client such as DBeaver cannot connect from a laptop, because there is no public address.
- The Data API can be reached from the internet, but only by a Google account with permission in the project.

## Alternatives considered

- **Public address with a list of allowed addresses.** Any client could connect, but the address costs almost as much per hour as the database, also while it is stopped, and it exposes the database.
- **Always on.** Simpler, about 2.60 USD more per month. Still within the budget, so it is the way back if the schedule causes problems.
- **`db-g1-small`.** More memory, about 27 USD per month: over the budget.
- **Neon.** Has a free plan and stops by itself, but it is outside Google Cloud, so there would be no practice with Cloud SQL and private networking.
- **A function between the scheduler and Cloud SQL**, as in Google's tutorial. More parts and more code for the same call.
