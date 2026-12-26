# Proposal

## Why

`order-service` has a tested container image but nowhere to run: there is no database, image registry or secret store in Google Cloud. The delivery pipeline (`add-continuous-delivery`) needs those resources to exist first, created in a way that can be reviewed, repeated and kept under 20 USD per month.

## What Changes

- A new `infra/` folder describes the Google Cloud resources as code with Terraform. Alexander reviews each plan and applies it from his machine; nothing is applied automatically.
- A managed PostgreSQL 18 database (Cloud SQL), in the smallest size, with no public IP address.
- The database stops every day at 00:00 and starts at 08:00, Bogotá time, to save cost.
- Database passwords are generated, kept only in Secret Manager, and never written to the repository or to Terraform's state.
- Separate database users: `order_migrator` changes the schema, `order_app` only reads and writes data, and developers read with their Google account. Local development and tests use the same two service users and the same permissions.
- Developers can run SQL from their machine with `gcloud`, although the database has no public address.
- A private registry for the container images that deletes old ones.
- Separate identities for the running service and for the pipeline. GitHub Actions gets temporary credentials, only from this repository's `main` branch; no key is stored.
- CI checks and tests the infrastructure code without access to Google Cloud.
- New ADRs (Architecture Decision Records): `docs/adr/0005-infrastructure-as-code-with-terraform.md`, `docs/adr/0006-separate-database-users.md` and `docs/adr/0007-cloud-sql-private-and-stopped-at-night.md`.

## Capabilities

### New Capabilities
- `gcp-infrastructure`: the Google Cloud resources the marketplace runs on: how they are created and changed, database availability and access, secrets, image registry, identities and cost limits.

### Modified Capabilities
- `service-runtime`: development and tests use separate database users for migrations and for the service. The packaged service does not change: it already takes its configuration from the environment.

## Impact

- `infra/`: new Terraform code, its tests, a script that creates the state bucket, and a README written for someone new to Terraform.
- `.github/workflows/ci.yml`: new job "Validate infrastructure".
- `.gitignore`: Terraform's local files and variable values.
- `order-service/`: `db/roles.sql` with the database permissions, `compose.yaml`, the `local` profile, the test configuration and the README. No production code changes.
- `.env.example`: a second local password, for `order_app`.
- Local data: the existing Postgres volume must be recreated once, which deletes the local orders.
- `docs/adr/`: ADR 0005, ADR 0006 and ADR 0007.
- `order-service/docs/architecture.md`: where the service will run.
- Google Cloud project: new resources that cost money, about 7 USD per month (see design.md).
- Developer machines: Terraform and `gcloud` are needed only to change the infrastructure.
- Delivery: four PRs (pull requests), each within the size rule.

## Out of scope

- Publishing the image, creating the Cloud Run service, running migrations and starting the database before a deployment (`add-continuous-delivery`).
- Release versioning and image tags (`adopt-release-process`).
- A staging environment, for a later change after `add-continuous-delivery`: the same Terraform code in a separate Google Cloud project, with its own state, database, users and passwords, for about 7 to 8 USD more per month. For now there is one cloud environment, production, used for learning.
- High availability: there is no availability target.
- A script that creates a large number of orders through the API (`POST /orders`), never directly in the database, to have realistic data. For a later change.
- The job that runs the migrations in the cloud and its identity (`add-continuous-delivery`). This change creates the user it will use.
- Applying Terraform from CI.
- The billing budget alert, which already exists and is managed in the console.
- Custom domain, load balancer, and monitoring.
