# Proposal

## Why

`order-service` has no deployable artifact: it only runs from Maven on a developer machine, with Docker Compose starting Postgres for it. The next changes deploy it to a managed container platform (Cloud Run), which needs an image that takes its port and configuration from the environment and stops cleanly. The health endpoint also exposes internal details (`show-details=always`), which must not reach a public URL.

## What Changes

- A reproducible container image for `order-service`: multi-stage build (Maven build stage, minimal Java 21 runtime stage), running as a non-root user, with no source code in the final image.
- The HTTP port comes from the `PORT` environment variable, default `8080` (the Cloud Run contract).
- Database URL, user and password come only from the environment. No secrets in the image or in `application.properties`.
- **BREAKING (for anyone reading details):** `/actuator/health` returns only `UP` or `DOWN`, without component details. Liveness and readiness probe endpoints are added; readiness depends on the database, liveness does not.
- Flyway migrations on startup can be turned off with `SPRING_FLYWAY_ENABLED=false`, so a separate migration job can own them later. They stay on by default, so local development does not change.
- Docker Compose auto-start only runs in the `local` profile. `./mvnw spring-boot:run` activates that profile, so the local workflow stays one command.
- The local Postgres keeps its data in a named Docker volume, so stopping Docker Compose does not lose it.
- Graceful shutdown: on `SIGTERM` the service stops taking new requests and lets in-flight requests finish within a bounded time.
- CI builds the image on every PR (pull request) and smoke-tests it against Postgres, reusing cached layers between runs. The image is not pushed anywhere.
- New ADR (Architecture Decision Record): [ADR 0004](../../../../docs/adr/0004-container-image-with-dockerfile.md), a multi-stage Dockerfile rather than Jib or Cloud Native Buildpacks.

## Capabilities

### New Capabilities
- `service-runtime`: how `order-service` runs as a container: image, port, configuration from the environment, health and probe endpoints, migrations on startup, local-only service auto-start and shutdown.

### Modified Capabilities
None. `order-creation` and `architecture-conformance` keep their requirements.

## Impact

- `order-service/Dockerfile`, `order-service/.dockerignore`: new.
- `order-service/src/main/resources/application.properties`: port, health, probes, shutdown and Docker Compose settings; new `application-local.properties`.
- `order-service/pom.xml`: `spring-boot-maven-plugin` runs with the `local` profile.
- `order-service/compose.yaml`: named volume `orders-data` for the local Postgres.
- `order-service/README.md`: new local development guide (run, reset data, `psql`, build and smoke-test the image).
- `order-service/src/test/java/...`: new health, database-down and graceful shutdown tests; Testcontainers pinned to `postgres:18`.
- `order-service/scripts/smoke-test-image.sh`: new script that runs the built image against Postgres.
- `.github/workflows/ci.yml`: new job that builds and smoke-tests the image.
- `docs/adr/0004-container-image-with-dockerfile.md`: new ADR.
- `order-service/docs/architecture.md`: new "Runtime" section.
- Clients of `/actuator/health` that read `components` lose that data (none exist today).
- Delivery: three PRs, each within the size rule: runtime behavior, container image, then the CI job and docs.

## Out of scope

- GCP (Google Cloud Platform) resources, Terraform, and pushing the image to a registry (`provision-gcp-infrastructure`).
- Continuous delivery and running migrations as a separate job (`add-continuous-delivery`). This change only makes that possible.
- Release versioning and image tags (`adopt-release-process`).
- Idempotency storage and Redis.
- Authentication on the actuator endpoints, metrics and tracing (phase 4a).
