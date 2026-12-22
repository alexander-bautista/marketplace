# order-service

Creates marketplace orders (`POST /orders`). Java 21, Spring Boot 4, Postgres with Flyway.
Design and diagrams are in [docs/](docs/architecture.md).

## Local development

### Requirements

- Java 21 and Docker running.
- A `.env` file at the repository root with the local database password. Copy the template and set a value:

  ```bash
  cp .env.example .env   # from the repository root, then edit POSTGRES_PASSWORD
  ```

### Run the service

```bash
cd order-service
./mvnw spring-boot:run
```

`spring-boot:run` activates the `local` profile, which starts Postgres from [compose.yaml](compose.yaml) and connects the service to it. Flyway applies the migrations on startup. The service listens on port 8080 (set `PORT` to change it).

```bash
curl localhost:8080/actuator/health            # {"groups":["liveness","readiness"],"status":"UP"}
curl localhost:8080/actuator/health/readiness  # UP only while the database answers
```

Stopping the service (Ctrl+C) stops the Postgres container but keeps it.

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
docker compose exec postgres psql -U ordersuser -d orders   # psql inside the container, no password needed
docker compose port postgres 5432                           # host port, to connect a client from your machine
```

The host port is random on each start, so two checkouts do not collide. A client from your machine connects with user `ordersuser`, database `orders` and the password from `.env`.

### Tests

```bash
cd order-service
./mvnw verify
```

Integration tests start their own Postgres with Testcontainers; they do not use the local database or the `local` profile.

## Container image

The [Dockerfile](Dockerfile) builds the service with only Docker, no local Java needed ([ADR 0004](../docs/adr/0004-container-image-with-dockerfile.md)). The image runs as a non-root user and has no database configuration: it comes from environment variables when the container starts.

```bash
cd order-service
docker build -t order-service:dev .
scripts/smoke-test-image.sh order-service:dev
```

The smoke test needs Docker and `curl`. It starts its own Postgres, checks the image (user, contents, port, probes, migrations, missing configuration and shutdown) and removes its containers at the end. It does not touch the local data.

| Variable | Required | Meaning |
|---|---|---|
| `SPRING_DATASOURCE_URL` | Yes | JDBC (Java Database Connectivity) URL, for example `jdbc:postgresql://host:5432/orders` |
| `SPRING_DATASOURCE_USERNAME` | Yes | Database user |
| `SPRING_DATASOURCE_PASSWORD` | Yes | Database password; in a deployment it must come from a secret manager |
| `PORT` | No | HTTP port, 8080 by default |
| `SPRING_FLYWAY_ENABLED` | No | `false` turns off migrations on startup; on by default |
