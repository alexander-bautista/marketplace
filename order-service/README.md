# order-service

Creates marketplace orders (`POST /orders`). Java 21, Spring Boot 4, Postgres with Flyway.
Design and diagrams are in [docs/](docs/architecture.md).

## Local development

### Requirements

- Java 21 and Docker running.
- A `.env` file at the repository root with the two local database passwords. Copy the template and set the values, without quotes:

  ```bash
  cp .env.example .env   # from the repository root, then edit both passwords
  ```

### Run the service

```bash
cd order-service
./mvnw spring-boot:run
```

`spring-boot:run` activates the `local` profile, which starts Postgres from [compose.yaml](compose.yaml). On startup, Flyway applies the migrations as `order_migrator`, and the service connects as `order_app`. The service listens on port 8080 (set `PORT` to change it).

```bash
curl localhost:8080/actuator/health            # {"groups":["liveness","readiness"],"status":"UP"}
curl localhost:8080/actuator/health/readiness  # UP only while the database answers
```

Stopping the service (Ctrl+C) stops the Postgres container but keeps it.

### Database users

The same users as in production, with the permissions of [db/roles.sql](db/roles.sql) ([ADR 0006](../docs/adr/0006-separate-database-users.md)):

| User | Used by | Password in `.env` |
|---|---|---|
| `order_migrator` | Flyway. Owns the tables and changes them | `POSTGRES_PASSWORD` |
| `order_app` | The service. Reads and writes rows, cannot change tables | `ORDER_APP_PASSWORD` |

Postgres creates them only on an empty volume. If your volume is older than these users, startup fails with an authentication error: recreate it with `docker compose down -v`, which **deletes your local orders**. Do the same after changing a password in `.env`.

### Local data

Postgres keeps its data in the Docker volume `order-service_orders-data`, so it survives restarts and `docker compose down`.

```bash
cd order-service
docker compose down       # remove the container, keep the data
docker compose down -v    # remove the container and the data: the next run starts from an empty database
```

### Look at the database

These commands need the Postgres container running: keep the service running, or start only the database.

```bash
cd order-service
docker compose up -d postgres                               # only when the service is not running
docker compose exec postgres psql -U order_migrator -d orders   # psql inside the container, no password needed
```

A client from your machine connects to `localhost:5432`, database `orders`, with either user and its password from `.env`. If port 5432 is taken, for example by a second checkout, set another one for every command: `ORDER_DB_PORT=5433 ./mvnw spring-boot:run`.

### Tests

```bash
cd order-service
./mvnw verify
```

Integration tests start their own Postgres with Testcontainers; they do not use the local database or the `local` profile. They use the same two users, so a missing permission fails a test.

## Container image

The [Dockerfile](Dockerfile) builds the service with only Docker, no local Java needed ([ADR 0004](../docs/adr/0004-container-image-with-dockerfile.md)). The image runs as a non-root user and has no database configuration: it comes from environment variables when the container starts.

```bash
cd order-service
docker build -t order-service:dev .
scripts/smoke-test-image.sh order-service:dev
```

The smoke test needs Docker and `curl`. It starts its own Postgres, checks the image (user, contents, port, probes, migrations, migrate and exit, missing configuration and shutdown) and removes its containers at the end. It does not touch the local data.

| Variable | Required | Meaning |
|---|---|---|
| `SPRING_DATASOURCE_URL` | Yes | JDBC (Java Database Connectivity) URL, for example `jdbc:postgresql://host:5432/orders` |
| `SPRING_DATASOURCE_USERNAME` | Yes | Database user |
| `SPRING_DATASOURCE_PASSWORD` | Yes | Database password; in a deployment it must come from a secret manager |
| `PORT` | No | HTTP port, 8080 by default |
| `SPRING_FLYWAY_USER`, `SPRING_FLYWAY_PASSWORD` | No | User for the migrations on startup; without them, the datasource user |
| `SPRING_FLYWAY_ENABLED` | No | `false` turns off migrations on startup; on by default |
| `SPRING_MAIN_WEB_APPLICATION_TYPE` | No | `none` applies the migrations and exits, without opening a port. The status is 0 only if the schema is up to date |

## Production

The service runs on Cloud Run, and it is private. [infra/README.md](../infra/README.md#service) explains how to call it.

### What happens after a merge

Every merge to `main` that changes this folder, apart from its documentation, is delivered by the job "Deliver" of CI (Continuous Integration), once all the checks pass ([ADR 0008](../docs/adr/0008-continuous-delivery-to-cloud-run.md)):

1. Publish the tested image in the registry, with the commit as its tag.
2. Start the database if it is stopped. This can take 12 minutes.
3. Run the migrations.
4. Deploy. The new version gets traffic only when it is ready.

If a step fails, the version that was running keeps serving. Fix it in another PR (pull request), or run the failed job again from GitHub. Any later merge also delivers what is pending.

### Migrations

**A migration must also work with the version that is already running**, because that version uses the new schema until the deployment ends, and stays if it fails. To rename a column, for example: add the new one and write both; in a later PR, remove the old one.

To see why a migration failed:

```bash
gcloud logging read 'resource.type="cloud_run_job"' --freshness=1h --order=asc --format="value(textPayload)"
```

### Return to an earlier version

```bash
gcloud run revisions list --service=order-service --region=us-central1
gcloud run services update-traffic order-service --region=us-central1 --to-revisions=<revision>=100
```

It takes about half a minute and does not undo migrations. The next delivery sends the traffic to its new version again, so revert or fix the defect in `main`.
