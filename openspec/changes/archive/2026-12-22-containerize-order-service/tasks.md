# Tasks

The change ships in three PRs (pull requests), each within the project's size rule (400 changed lines as the target, 800 at most, tests included). Each PR leaves `main` green and working.

## PR 1: Runtime behavior (health, probes, configuration, shutdown, local profile)

### 1. Health and probes

- [x] 1.1 Write `HealthEndpointTest` (`@SpringBootTest` with a random port + Testcontainers): `/actuator/health` returns `200` with `status` `UP`, `groups` `liveness` and `readiness`, and no `components` or `details`, and `/actuator/health/liveness` and `/actuator/health/readiness` return `200` `UP` — verify: `./mvnw test -Dtest=HealthEndpointTest` **fails** because details are shown (Spring Boot 4.2 already serves the probe endpoints, so only the health body assertion fails)
- [x] 1.2 Set `show-details=never`, turn the probes on and put `db` in the readiness group — verify: `HealthEndpointTest` passes
- [x] 1.3 Pin the Testcontainers Postgres image to `postgres:18` in `TestcontainersConfiguration` (today `postgres:latest`), the same version as `compose.yaml` — verify: `./mvnw verify` passes
- [x] 1.4 Add `DatabaseDownHealthTest`, which starts its **own** Postgres container (not the shared one from `TestcontainersConfiguration`, so other tests are not affected) and stops it: `/actuator/health` and readiness return `503` `DOWN` without details, and liveness stays `200` `UP` — verify: the test passes, and `./mvnw verify` passes with it in the suite

### 2. Runtime configuration and shutdown

- [x] 2.1 `server.port=${PORT:8080}`, `server.shutdown=graceful` and `spring.lifecycle.timeout-per-shutdown-phase=6s` (6 s of grace plus up to 2 s Tomcat waits afterwards) — verify: `./mvnw verify` passes
- [x] 2.2 Add `GracefulShutdownTest` with a test-only slow endpoint (in `src/test`, never in the packaged jar), covering the three shutdown cases of the spec:
  - a request in progress when the context closes completes with its normal response;
  - a new request sent after shutdown has started is refused;
  - a request that runs longer than the grace period does not hold the shutdown: the context finishes closing within 10 seconds.
  — verify: the test passes
- [x] 2.3 Set `spring.docker.compose.enabled=false` by default, add `application-local.properties` that turns it on, and configure `spring-boot-maven-plugin` with the `local` profile — verify: `./mvnw spring-boot:run` starts Postgres from `compose.yaml` and `/actuator/health` returns `UP`; `./mvnw verify` still passes
- [x] 2.4 Check that the packaged properties contain no datasource URL, user or password — verify: `grep -i datasource order-service/src/main/resources/*.properties` finds nothing

### 3. Local data

- [x] 3.1 Give the Postgres service in `compose.yaml` a named volume `orders-data` mounted at `/var/lib/postgresql` — verify: create an order, stop the app and run `docker compose down` (without `-v`), start the app again, and the order is still in the database
- [x] 3.2 Write `order-service/README.md` for local development: how to start the service (`./mvnw spring-boot:run`), that data persists in the `orders-data` volume, how to reset it (`docker compose down -v`), how to open `psql` in the container, and how to find the random host port (`docker compose port postgres 5432`) — verify: every command in the README runs as written

### 4. PR 1 checks

- [x] 4.1 `./mvnw verify` and `openspec validate --all --strict` pass; the diff is within the size rule — verify: CI is green on the draft PR

## PR 2: Container image

### 5. Image and smoke test

- [x] 5.1 Write `order-service/scripts/smoke-test-image.sh <image>`, covering the image-level scenarios of `service-runtime`: non-root user, no source code or Maven, no credentials in the image environment, `PORT=9090`, default port 8080, probes `UP`, Flyway on by default, Flyway off on a migrated database (history unchanged), Flyway off on an empty database (startup fails), missing datasource URL (non-zero exit and an error that names the datasource), and `SIGTERM` exit within 10 seconds. Postgres is the official `postgres:18` image; there is no Dockerfile for it — verify: the script **fails** because there is no image to build
- [x] 5.2 Add `order-service/Dockerfile` (multi-stage, base images pinned by digest, layered jar, non-root user, exec-form `ENTRYPOINT`) ordered for layer caching: copy `.mvn/`, `mvnw` and `pom.xml`, download dependencies, then copy `src/` and package. Add `order-service/.dockerignore` (`target/`, `.git`, `.idea`, `.vscode`, `.env`, `docs/`) — verify: `docker build -t order-service:dev order-service` succeeds and `scripts/smoke-test-image.sh order-service:dev` passes; a second build after changing only a `.java` file reuses the dependency layer
- [x] 5.3 Write `docs/adr/0004-container-image-with-dockerfile.md` (Dockerfile vs Jib vs Cloud Native Buildpacks, with trade-offs) in the format of ADR 0001 to 0003 — verify: the proposal and design links resolve
- [x] 5.4 Add to `order-service/README.md` how to build the image and run the smoke test locally — verify: the commands run as written

### 6. PR 2 checks

- [x] 6.1 `./mvnw verify` and `openspec validate --all --strict` pass; the diff is within the size rule — verify: CI is green on the draft PR

## PR 3: CI job, docs and archive

### 7. CI

- [x] 7.1 Add a "Build container image" job to `.github/workflows/ci.yml` that builds with `docker/build-push-action` (`push: false`, `load: true`, `cache-from: type=gha`, `cache-to: type=gha,mode=max`) and runs `scripts/smoke-test-image.sh` — verify: the job is green on the PR, a second run shows the dependency layer as `CACHED`, and a deliberately broken build in a scratch commit makes it fail

### 8. Service docs

- [x] 8.1 Update `order-service/docs/architecture.md`: a "Runtime" section with the image stages, the environment variables (`PORT`, `SPRING_DATASOURCE_*`, `SPRING_FLYWAY_ENABLED`), the probes, the `local` profile and links to ADR 0004 and `order-service/README.md`. Draw it from the code in the branch — verify: every variable and endpoint in the section exists in the code, and `openspec validate --all --strict` passes

## Workflow follow-up

- Open each PR as a draft. After the first green run of PR 3, Alexander adds "Build container image" to the required checks of the `main` ruleset.
- Archive the change as the last commit of PR 3, only once that PR is green and Alexander approves; then he merges it.
