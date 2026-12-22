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
