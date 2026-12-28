# ADR 0008: Continuous delivery to Cloud Run

- **Status:** Accepted
- **Date:** 2026-12-26
- **Change:** `openspec/changes/add-continuous-delivery`

## Context

order-service has a tested image, and a database, a registry and identities in Google Cloud. Deploying by hand means repeating several steps in the right order, with a database that is stopped at night ([ADR 0007](0007-cloud-sql-private-and-stopped-at-night.md)). The repository and its logs are public, and the service has no login.

## Decision

1. Every merge to `main` that changes order-service is delivered to production by the last job of CI (Continuous Integration), after all the checks pass. The merge is the approval; there is no other button.
2. The delivery publishes the image that was tested, starts the database if it is stopped, runs the migrations and deploys. If a step fails, the version that was running keeps serving.
3. The migrations run in a Cloud Run job with the same image and the user `order_migrator`. The service runs as `order_app` and never migrates ([ADR 0006](0006-separate-database-users.md)).
4. **Every migration must also work with the previous version of the code.** A change that breaks it goes in two deliveries: first add, later remove. Migrations are never undone.
5. Terraform owns the configuration of the service and the pipeline owns its version.
6. The service is private: Cloud Run accepts only authorized Google accounts.
7. From 0 to 2 instances with 5 database connections each, because the database accepts 25 and two versions run at once during a deployment.

## Consequences

- Returning to the previous version is one command, and it is safe because of rule 4.
- Renaming or removing a column takes two deliveries.
- The first request after a quiet period waits for Java to start, between 13 and 18 seconds.
- Only a version that does not start is stopped automatically. A defect in a version that starts needs a person to notice it and go back.
- A merge at night starts the database, which then runs until the next midnight.
- Whoever can merge to `main` can change production, so `main` is protected.
- Opening the API to the public needs a login first.

## Alternatives considered

- **Migrate when the service starts.** Fewer parts, but the service would need the user that can change the schema.
- **Terraform run by the pipeline.** One tool for everything, but the pipeline would need permission over the whole project.
- **A workflow started when CI finishes (`workflow_run`).** It has the permissions of `main` even when a PR from a stranger's copy started it, so a missing condition would be a security hole.
- **A public service.** Easier to call, but anyone could create orders, and two instances busy all month would cost about 140 USD.
