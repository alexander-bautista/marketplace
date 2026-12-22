# ADR 0004: Container image with a multi-stage Dockerfile

- **Status:** Accepted
- **Date:** 2026-12-21
- **Change:** `openspec/changes/containerize-order-service`

## Context

order-service will run on Cloud Run, which needs a container image. The image has to run as a non-root user, contain no source code, build tools or credentials, and receive `SIGTERM` directly so that shutdown is graceful. Three tools are common for Spring Boot: a Dockerfile, [Jib](https://github.com/GoogleContainerTools/jib) and [Cloud Native Buildpacks](https://buildpacks.io/) through `spring-boot:build-image`.

This is the first image in the repository, so the choice is also the starting point for the next services. Understanding and reviewing what goes into the image matters more now than writing the least configuration.

## Decision

1. Each service has a `Dockerfile` next to its code, with two stages: a build stage with the JDK (Java Development Kit) and the Maven wrapper, and a runtime stage with only a JRE (Java Runtime Environment) and the application.
2. Base images are Eclipse Temurin 21, pinned by digest. A new base image is a reviewed change, not a side effect of a build.
3. Layers go from least to most frequently changed. Dependencies are downloaded before `src/` is copied, and the jar is extracted into Spring Boot's layers.
4. The runtime user has a fixed, numeric, non-zero user id (`10001`), and the `ENTRYPOINT` uses the exec form, so the JVM (Java Virtual Machine) is process 1.
5. Tests do not run in the image build, because they need Docker (Testcontainers). `scripts/smoke-test-image.sh` checks the built image.

## Consequences

- Every instruction in the image is visible in the repository and reviewed like code.
- The image builds with only Docker: no local Java or Maven, and the same command on a laptop and in CI (Continuous Integration).
- We own what the other tools do for us: the user, the layer order, the JVM flags and the base image updates.
- Pinned digests do not receive security fixes on their own. Until updates are automated, someone has to change them by hand.
- Changing `pom.xml` downloads all the dependencies again, because the layer cache is all or nothing.

## Alternatives considered

- **Jib.** Builds good layers from Maven without a Dockerfile or a Docker daemon, and is fast. But the image layout is decided inside a plugin, and anything beyond copying files, such as creating a user, has to happen in the base image. A good candidate if build time becomes a problem.
- **Cloud Native Buildpacks (`spring-boot:build-image`).** One command, non-root by default, with memory settings calculated at startup. But the image is larger, the builder decides the base image and layers, and builds are harder to debug.
- **Single-stage Dockerfile that copies a jar built outside.** Simpler and faster in CI, but the image then depends on the Java and Maven of the machine that built the jar, and the spec requires building from the repository in two stages.
