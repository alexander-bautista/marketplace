# Container image of order-service. Why a Dockerfile: docs/adr/0004-container-image-with-dockerfile.md
# Build from the repository root: docker build -t order-service:dev order-service

# --- Build stage: compile and package ---
FROM eclipse-temurin:21-jdk@sha256:a23dfdaf46f0fed2a5332565fe504fc02cfe0149ca68f6a58722ab96020cf68d AS build
WORKDIR /build

# Dependencies first: this layer is reused until pom.xml or the wrapper changes.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN ./mvnw --batch-mode --no-transfer-progress dependency:go-offline

# Tests need Docker (Testcontainers), so they run in the CI "verify" job, not here.
COPY src/ src/
RUN ./mvnw --batch-mode --no-transfer-progress package -DskipTests \
    && cp target/order-service-*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted \
    # Maven embeds a copy of pom.xml in the jar; the runtime image carries no build files.
    && rm -rf extracted/application/META-INF/maven

# --- Runtime stage: only a Java runtime and the application ---
FROM eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b
RUN groupadd --gid 10001 app \
    && useradd --uid 10001 --gid app --no-create-home --shell /usr/sbin/nologin app
WORKDIR /app

# From least to most frequently changed: a code-only change rebuilds only the last layer.
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./

# Numeric, so platforms can verify that it is not root.
USER 10001:10001
# Default port; the PORT environment variable changes it.
EXPOSE 8080
# Exec form: the JVM is PID 1 and receives SIGTERM. The heap follows the container memory limit.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
