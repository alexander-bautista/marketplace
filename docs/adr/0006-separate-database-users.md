# ADR 0006: Separate database users

- **Status:** Accepted
- **Date:** 2026-12-22
- **Change:** `openspec/changes/archive/2026-12-26-provision-gcp-infrastructure`

## Context

order-service used one database user for everything: Flyway's migrations, the running service and manual queries. A bug or an injection in the service could then drop a table. The database is about to move to Cloud SQL, which makes a password user almost an administrator unless it gets a role when it is created.

## Decision

1. `order_migrator` runs the migrations and owns the tables.
2. `order_app` is the user of the running service. Its role, `order_writer`, reads and writes rows and cannot change the schema.
3. People query the cloud database with their Google account and the role `order_reader`, which only reads.
4. `order-service/db/roles.sql` is the only definition of the roles. Docker Compose, the integration tests and Terraform all run that file.
5. Each user has its own password. None is in the repository.

## Consequences

- The service cannot damage the schema, even with a bug.
- Every integration test runs as `order_app`, so a missing permission fails in CI (Continuous Integration) and not in production.
- New tables get the right permissions by themselves, because the default privileges belong to `order_migrator`. A migration run by another user would break this.
- `order_app` can also write to Flyway's history table, because the default privileges cover every table.
- In development and tests `order_migrator` is a superuser, which Cloud SQL does not allow. A migration that needs a superuser would pass there and fail in the cloud.
- The image smoke test keeps one throwaway user: it checks the image, not the permissions.
- The local setup needs a second password and a fixed port, because Spring Boot can only take one user from a Compose service.

## Alternatives considered

- **One user.** Less to configure, but the service keeps permissions it never needs.
- **Separate users only in production.** Local development stays simpler, but a missing permission appears only after a deployment.
- **Roles created by a Flyway migration.** Keeps everything in one place, but `order_app` must exist with its role before the first migration runs in the cloud.
