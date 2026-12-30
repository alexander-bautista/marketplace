# order-service

Creates marketplace orders (`POST /orders`). Java 21, [Spring Boot](../docs/glossary.md#spring-boot "The framework that starts the service and connects its parts.") 4, Postgres with [Flyway](../docs/glossary.md#flyway "The tool that applies the migrations in order and remembers which ones were already applied.").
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

`spring-boot:run` activates the `local` profile, which starts Postgres from [compose.yaml](compose.yaml). On startup, Flyway applies the [migrations](../docs/glossary.md#migration "A file with SQL that changes the structure of the database, such as adding a table or a column.") as `order_migrator`, and the service connects as `order_app`. The service listens on port 8080 (set `PORT` to change it).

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

### Sample orders

[create-orders.sh](scripts/create-orders.sh) creates 500 orders through the API, for three buyers and three markets. `sample-buyer-1` has 300 of them. Running it again does not repeat them.

```bash
scripts/create-orders.sh http://localhost:8080        # local, with the service running
scripts/create-orders.sh http://localhost:8080 1000   # up to 1000 orders
scripts/create-orders.sh http://localhost:8081        # production, through the proxy
```

For production, start [the proxy](../infra/README.md#service) first. The API cannot delete orders, so there they stay. They all get the current date.

### Tests

```bash
cd order-service
./mvnw verify
```

Integration tests start their own Postgres with [Testcontainers](../docs/glossary.md#testcontainers "A library that starts a real PostgreSQL in Docker for the tests, and removes it at the end."); they do not use the local database or the `local` profile. They use the same two users, so a missing permission fails a test.

## Container image

The [Dockerfile](Dockerfile) builds the service with only Docker, no local Java needed ([ADR 0004](../docs/adr/0004-container-image-with-dockerfile.md)). The [image](../docs/glossary.md#image "A package with the program and all it needs to run.") runs as a non-root user and has no database configuration: it comes from environment variables when the container starts.

```bash
cd order-service
docker build -t order-service:dev .
scripts/smoke-test-image.sh order-service:dev
```

The [smoke test](../docs/glossary.md#smoke-test "A quick test that something starts and does the basics, before looking at the details.") needs Docker and `curl`. It starts its own Postgres, checks the image (user, contents, port, probes, migrations, migrate and exit, missing configuration and shutdown) and removes its containers at the end. It does not touch the local data.

| Variable | Required | Meaning |
|---|---|---|
| `SPRING_DATASOURCE_URL` | Yes | [JDBC](../docs/glossary.md#jdbc "Java Database Connectivity: how Java connects to a database.") (Java Database Connectivity) URL, for example `jdbc:postgresql://host:5432/orders` |
| `SPRING_DATASOURCE_USERNAME` | Yes | Database user |
| `SPRING_DATASOURCE_PASSWORD` | Yes | Database password; in a deployment it must come from a secret manager |
| `PORT` | No | HTTP port, 8080 by default |
| `SPRING_FLYWAY_USER`, `SPRING_FLYWAY_PASSWORD` | No | User for the migrations on startup; without them, the datasource user |
| `SPRING_FLYWAY_ENABLED` | No | `false` turns off migrations on startup; on by default |
| `SPRING_MAIN_WEB_APPLICATION_TYPE` | No | `none` applies the migrations and exits, without opening a port. The status is 0 only if the [schema](../docs/glossary.md#schema "The structure of the database: its tables, columns and rules, without the data.") is up to date |

## Production

The service runs on [Cloud Run](../docs/glossary.md#cloud-run "The service of Google that runs our image."), and it is private. [infra/README.md](../infra/README.md#service) explains how to call it.

Every merge to `main` that changes this folder, apart from its documentation, is migrated and deployed automatically. If something fails, the version that was running keeps serving. The steps, and what to do when one fails: [From a pull request to production](../docs/delivery.md).

### Migrations

**A migration must also work with the version that is already running**, because that version uses the new schema until the deployment ends, and stays if it fails. To rename a column, for example: add the new one and write both; in a later [PR](../docs/glossary.md#pr "Pull request: a proposed change that is reviewed and checked before it enters main."), remove the old one.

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
