# Design

## Context

- `order-service` has a single `application.properties` with no profiles. Locally, Spring Boot's Docker Compose support starts Postgres from `compose.yaml` and wires the datasource; there is no datasource URL in the properties.
- `management.endpoint.health.show-details=always` is set today.
- Tests use Testcontainers for Postgres (`TestcontainersConfiguration`, today `postgres:latest` while `compose.yaml` uses `postgres:18`). CI runs on `ubuntu-latest`, a fresh virtual machine per job that has Docker and keeps nothing between runs.
- See proposal.md for why, and `specs/service-runtime/spec.md` for the requirements.

## Goals / Non-Goals

**Goals:**
- One image that runs the same way locally, in CI and on Cloud Run, with all configuration supplied from outside the image. For now it arrives through environment variables; passwords must never be stored as plain values in the deployment configuration.
- Keep the developer workflow at one command (`./mvnw spring-boot:run`).

**Non-Goals:**
- Native image (GraalVM) or CDS (Class Data Sharing) startup tuning. Revisit if Cloud Run cold starts hurt.
- Multi-architecture images. CI builds `linux/amd64`, which is what Cloud Run runs.

## Decisions

1. **Multi-stage Dockerfile** ([ADR 0004](../../../../docs/adr/0004-container-image-with-dockerfile.md)). The build stage uses `eclipse-temurin:21-jdk` and the Maven wrapper. The runtime stage uses `eclipse-temurin:21-jre` and runs a dedicated non-root user with a fixed uid. Both base images are pinned by digest, like the PR-Agent image.
   - *Alternatives:* Jib (no Dockerfile, no Docker daemon, but hides the image layout we want to learn and review) and Cloud Native Buildpacks via `spring-boot:build-image` (one command, but a larger image and less control over the user and layers). The trade-offs are in the ADR.
2. **Layer order for caching.** The build stage copies `.mvn/`, `mvnw` and `pom.xml`, runs `./mvnw dependency:go-offline`, and only then copies `src/` and runs `package`. A change that does not touch `pom.xml` reuses the dependency layer.
3. **Layered jar.** The build stage extracts the jar with `java -Djarmode=tools -jar app.jar extract --layers --launcher`, and the runtime stage copies dependencies first and application classes last. A code-only change rebuilds only the last layer.
4. **Tests are not run inside the image build.** `mvnw package -DskipTests` in the build stage, because the tests need Docker (Testcontainers) and CI already runs `verify` in its own job. The image job only builds and smoke-tests the result.
5. **Exec-form `ENTRYPOINT ["java", ...]`** so the JVM is PID 1 and receives `SIGTERM`. `-XX:MaxRAMPercentage=75` lets the heap follow the container memory limit.
6. **Configuration through Spring's relaxed binding.** `server.port=${PORT:8080}` and nothing else. `SPRING_DATASOURCE_*` and `SPRING_FLYWAY_ENABLED` work without any property, so there is no `prod` profile: what is not in the environment falls back to the safe defaults in `application.properties`. The deployment change (`add-continuous-delivery`) must supply `SPRING_DATASOURCE_PASSWORD` from a secret manager (Secret Manager on Cloud Run), never as a plain environment value. The URL and user are plain configuration.
7. **Profiles.** `application.properties` sets `spring.docker.compose.enabled=false`. `application-local.properties` sets it to `true`. `spring-boot-maven-plugin` sets `<profiles><profile>local</profile></profiles>`, so `spring-boot:run` keeps working. Tests do not use the `local` profile; they keep Testcontainers, pinned to `postgres:18` like `compose.yaml`. The local Postgres keeps its data in a named volume `orders-data`, so `docker compose down` does not lose it and `docker compose down -v` resets it.
8. **Health.** `show-details=never`, `management.endpoint.health.probes.enabled=true` (already the default in Spring Boot 4.2; stated explicitly because the probes are part of the platform contract), and the readiness group includes `readinessState` and `db`. The root health response still lists the probe group names (`groups`); Spring Boot has no property to hide them, and they are the public probe paths, not internal details. Only the `health` endpoint is exposed over HTTP, which is Spring Boot's default; the change keeps it that way. The database-down test starts its own Postgres container and stops it, so the shared test container keeps serving the other tests.
9. **Shutdown.** `server.shutdown=graceful` (stated explicitly even though it is the default) and `spring.lifecycle.timeout-per-shutdown-phase=6s`. After the grace period Tomcat still waits up to 2 seconds for requests that are still active (its servlet `unloadDelay`), so the measured worst case is about 8.3 seconds, inside Cloud Run's 10. An 8-second grace period measured 10.3 seconds. The three shutdown cases (in-flight request completes, new request refused, request longer than the grace period does not hold the exit) are a JUnit test with a test-only slow endpoint; the smoke test checks the real `SIGTERM` exit time of the image.
10. **Smoke test as a script.** `order-service/scripts/smoke-test-image.sh <image>` starts the official `postgres:18` image (no Dockerfile of ours) and the image on a Docker network and checks the image-level scenarios: user, contents, no credentials, `PORT`, probes, and Flyway on and off, and the error when the datasource URL is missing. CI and developers run the same script. The scenarios that do not need the image (health body, probes with the database down, shutdown cases) are JUnit tests with Testcontainers.
11. **CI image cache in GitHub Actions.** The CI job builds with `docker/build-push-action` (`push: false`, `load: true`) and stores the layers in the GitHub Actions cache (`cache-from: type=gha`, `cache-to: type=gha,mode=max`). `mode=max` also keeps the build-stage layers, where the dependencies are. The cache lives in the repository's Actions cache, not in a registry; nothing is published.
   - *Alternatives:* a BuildKit cache mount for `~/.m2` (helps locally, but is lost with each CI machine) and building the jar outside Docker (breaks the requirement that the image builds from the repository in two stages).
12. **Three PRs.** PR 1 changes runtime behavior with no image (health, probes, configuration, shutdown, local profile and volume); PR 2 adds the Dockerfile, smoke test and ADR 0004; PR 3 adds the CI job and the architecture doc, and archives the change. Each PR keeps `main` green and stays within the size rule.

## Risks / Trade-offs

- [A new CI job is not a required check until it is added to the `main` ruleset] → The PR description reminds Alexander to add "Build container image" to the ruleset after the first run.
- [Pinned base image digests go stale and miss security fixes] → Accept for now. Automated updates (Dependabot or Renovate) come with the release process change.
- [Docker Compose turned off by default breaks running the jar directly on a laptop] → The `local` profile is documented in the architecture doc; `spring-boot:run` turns it on.
- [The image build downloads dependencies on every CI run] → Layers are cached in the GitHub Actions cache (decision 11).
- [The Actions cache is limited to 10 GB per repository and evicts entries unused for 7 days] → On a miss the build only runs slower, as without a cache; it never fails because of the cache.

## Open Questions

- How the migration job will run Flyway (same image with a different entrypoint, or the Flyway CLI image). This is decided in `add-continuous-delivery`; this change only makes migrations on startup optional.
