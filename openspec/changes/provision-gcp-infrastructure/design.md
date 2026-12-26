# Design

## Context

- The Google Cloud project exists, has billing enabled and no organization. It has no marketplace resources. The free trial credit has expired, so every resource is paid from the first day.
- A budget alert of 20 per month exists in the console. It warns; it does not stop the spending.
- `order-service` takes its database from `SPRING_DATASOURCE_*` and refuses to start when the database is unreachable (`service-runtime` spec).
- Alexander has not used Terraform before, so the code favors plain, repeated blocks over abstractions.
- See proposal.md for why, and `specs/gcp-infrastructure/spec.md` for the requirements.

## Goals / Non-Goals

**Goals:**
- Keep the fixed cost well under 20 USD per month.
- Code that a person new to Terraform can read from top to bottom.
- Make the unsafe or expensive mistakes (public IP address, larger edition, password in the state) fail a test.
- The same database users and permissions in development, tests and production, so a missing permission shows up before the cloud.

**Non-Goals:**
- Reusable modules or several environments. Staging, a later change, is the moment to extract a module.

## Decisions

1. **Terraform**, in `infra/` (ADR 0005). One root module split by topic: `versions.tf`, `variables.tf`, `apis.tf`, `network.tf`, `database.tf`, `database_users.tf`, `schedule.tf`, `registry.tf`, `identities.tf`, `outputs.tf`. Terraform and the Google provider are pinned, and `.terraform.lock.hcl` is committed.
   - *Alternatives:* `gcloud` scripts (no plan before a change, no detection of manual changes), OpenTofu (compatible, smaller community), Pulumi (a general-purpose language, more to learn at once).
2. **State in a Cloud Storage bucket**, private and versioned. The bucket must exist before Terraform runs, so `infra/scripts/create-state-bucket.sh` creates it with `gcloud`; it is the only resource outside Terraform besides the budget. The same script turns on the three Google services Terraform needs to start. The bucket name goes in a local backend file.
   - *Alternative:* a state file on one laptop, lost with the laptop.
3. **No personal or project values in the repository.** The project id and bucket name go in `terraform.tfvars` and `backend.hcl`, both ignored by Git, with committed `.example` files.
4. **Region `us-central1`**, the region of the prices below. One region for everything avoids traffic charges between regions.
5. **Cloud SQL** (ADR 0007): `POSTGRES_18`, `edition = "ENTERPRISE"`, `db-f1-micro`, one zone, 10 GB SSD that can grow to 20 GB, daily backups with 7 kept, deletion protection both in Terraform and in Cloud SQL.
   - The edition is the commercial tier of Cloud SQL, not a PostgreSQL version. It must be explicit: PostgreSQL 16 and later default to `ENTERPRISE_PLUS`, which has no shared-core sizes.
   - `db-f1-micro` has no availability agreement (SLA), which is acceptable for a learning environment.
   - *Alternatives:* `db-g1-small` (about 27 USD per month, over the budget); Neon (has a free plan and stops by itself, but it is outside Google Cloud, so there would be no practice with Cloud SQL and private networking).
6. **Private network.** A dedicated VPC (Virtual Private Cloud) with a `/26` subnet for Cloud Run (Direct VPC egress, its minimum size) and private services access for Cloud SQL. `ssl_mode = "ENCRYPTED_ONLY"`.
   - This is also a cost decision: an idle public IPv4 address costs 0.010 USD per hour and the instance 0.0105, so stopping an instance with a public address saves almost nothing.
7. **Nightly stop with Cloud Scheduler.** Two jobs in `America/Bogota`, `0 0 * * *` and `0 8 * * *`, call the Cloud SQL Admin API directly and set `activationPolicy` to `NEVER` or `ALWAYS`. Their identity has a custom role that can only read and update instances.
   - Terraform ignores changes to `activation_policy`. Otherwise an apply at night would start the database.
   - Backup and maintenance windows are set inside the running hours, because neither runs on a stopped instance: backups start at 00:00 UTC (19:00 in Bogotá) and maintenance on Sundays at 14:00 UTC (09:00).
   - *Alternative:* the official tutorial goes through Pub/Sub and a function. That is more parts and more code for the same call.
8. **Passwords that Terraform never stores.** For each service user, an ephemeral `random_password` feeds the write-only arguments of `google_sql_user` (`password_wo`) and `google_secret_manager_secret_version` (`secret_data_wo`). Both share one version variable per user. An apply sends a new password only when that version increases; otherwise the current one stays. This needs Terraform 1.11 or later.
   - After a rotation, the running service must be redeployed to read the new password.
9. **SQL from a laptop with the Data API.** `data_api_access = "ALLOW_DATA_API"` enables `gcloud sql instances execute-sql` and works with private addresses. Developers authenticate with their Google account (IAM database authentication, flag `cloudsql.iam_authentication`), so there is no password, and their database user can only read. The account goes in `terraform.tfvars`, not in the repository. Authorized project members can reach this API from the internet; the project has one member.
   - *Alternative:* a small virtual machine as a bridge, which costs more and needs maintenance.
10. **Identities.** `order-service-runtime` reads only the password of `order_app`. `github-deployer` writes to the image registry and is reached through Workload Identity Federation, with a condition on the repository and `refs/heads/main`. The permissions to deploy, and the identity that reads the password of `order_migrator`, come with `add-continuous-delivery`, next to the code that uses them.
11. **Artifact Registry**: one Docker repository, `marketplace`, that keeps the 5 most recent images. The first 0.5 GB per month are free.
12. **Tests with `terraform test`** and a mocked provider, so they need no credentials. They check what is unsafe or expensive: edition, size, public address, encryption, deletion protection, schedule, identity condition and secret access. What needs the real cloud (the nightly stop, a query, the empty plan) is checked once after the apply, and the result goes in the PR.
13. **Apply by hand.** Alexander reads the plan and approves it before each apply. An agent never applies without that approval. The apply uses the PR's branch before the merge, so `main` only has code that is known to work.
14. **Separate database users** (ADR 0006):

    | User | Used by | Permissions |
    |---|---|---|
    | `order_migrator` | Flyway | Owns the tables; creates and changes them |
    | `order_app` | The running service | Role `order_writer`: read and write rows, no schema changes |
    | Google account of the developer | Manual queries, cloud only | Role `order_reader`: read rows |

    - `order-service/db/roles.sql` is the only definition of the two roles. It is safe to run twice and runs as `order_migrator`, so its default privileges cover every table that user creates later.
    - In the cloud, `google_sql_provision_script` runs that file before the other users are created. A user must get its role when it is created: Cloud SQL gives `cloudsqlsuperuser` to a password user without one.
    - That script reads the password only from a regional secret, and Cloud Run does not support regional secrets. The password of `order_migrator` is therefore written to two secrets from the same generated value: a regional one for the script and a global one for the future migration job.
    - *Alternative:* roles created by hand in the console, which nobody can review or repeat.
15. **Same users in development and tests.** Postgres starts with `order_migrator`, runs `roles.sql` and creates `order_app`, both in `compose.yaml` and in the Testcontainers configuration. Flyway connects as the first (`spring.flyway.user`) and the service as the second. Each has its own password in `.env`.
    - Spring Boot takes one user from a Compose service and gives it to the whole application. The `local` profile therefore turns off that automatic connection and sets both users itself. This needs a known host port: 5432 by default, changed with a variable when two checkouts run at once.
    - The `local` profile moves to `order-service/config/`, outside `src/`. It now has a database URL and users, and the image must not contain any (`service-runtime` spec).
    - The packaged service keeps its behavior: without `SPRING_FLYWAY_USER`, migrations on startup use the datasource user.

### Monthly cost

Published prices for `us-central1`, read on 2026-12-22, in USD:

| Resource | Calculation | Cost |
|---|---|---|
| Database instance | 16 h a day, about 487 h at 0.0105 | 5.11 |
| Database disk | 10 GB at 0.17 | 1.70 |
| Backups | about 0.08 per GB used | under 1 |
| Cloud Scheduler | 2 jobs, 3 free per billing account | 0 |
| Artifact Registry | 0.5 GB free, then about 0.10 per GB | under 0.10 |
| Secret Manager and state bucket | a few operations and kilobytes | expected to be cents; checked on the first bill |
| **Total** | | **about 7 to 8** |

## Risks / Trade-offs

- [The service does not work from 00:00 to 08:00] → Accepted for a learning environment. Data is kept and the database can be started by hand.
- [A deployment at night fails because the database is stopped] → `add-continuous-delivery` starts it before the migrations.
- [Someone starts the database at night and forgets it] → It stops the next midnight; one extra night costs less than 0.10 USD.
- [A scheduled job fails without anyone noticing] → Cloud Scheduler retries, and Cloud Logging, turned on for this, keeps the result. An always-on database costs about 9.4 USD per month, still under the budget.
- [The Data API can be reached from the internet] → It requires a Google identity with permission in the project, which has one member.
- [`order_migrator` keeps the `cloudsqlsuperuser` role, so it can do more than change tables] → It needs to create roles. Only the script and the migration job use it, never the service.
- [`order_app` can also write to Flyway's history table, because default privileges cover every table] → Accepted; it cannot change the schema.
- [The project owner can read every secret, so read-only access for developers prevents mistakes, not misuse] → Accepted with one member.
- [An apply while the database is stopped cannot create users or roles] → Apply between 08:00 and 00:00, or start the database first.
- [Recreating the local volume deletes local orders] → The README says so before the command; the data is only for development.
- [The budget alert only warns] → The fixed cost is known, the disk has a maximum and the registry deletes old images.

## Migration Plan

1. PR 1 has no cost beyond the state bucket, and PR 2 changes only development and tests. PR 3 creates the database and starts the spending.
2. Each apply happens after Alexander approves its plan.
3. To undo everything: turn off the deletion protection, then `terraform destroy`. This deletes the data, so it always needs Alexander's explicit approval.
