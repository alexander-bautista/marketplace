# service-runtime Specification

## Purpose

Defines how order-service runs as a container on any platform: how its image is built, how it is configured from the environment, how the platform checks its health, and how it starts and stops.

## Requirements

### Requirement: Reproducible non-root image
The service SHALL be packaged as a container image built from the repository in two stages: a build stage that compiles and packages the service, and a runtime stage with only a Java 21 runtime and the packaged application. The image MUST run as a non-root user and MUST NOT contain source code or build tools.

#### Scenario: Image runs as a non-root user
- **GIVEN** the image built from `order-service`
- **WHEN** its configured user is inspected
- **THEN** the user is not `root` and its user id is not 0

#### Scenario: Image contains no source code or build tools
- **GIVEN** the image built from `order-service`
- **WHEN** its file system is listed
- **THEN** it contains no `.java` files, no `pom.xml` and no Maven installation

#### Scenario: Build fails when the code does not compile
- **GIVEN** a commit whose code does not compile
- **WHEN** the image is built
- **THEN** the build fails and no image is produced

### Requirement: Port from the environment
The service SHALL listen for HTTP on the port given by the `PORT` environment variable, and on port 8080 when `PORT` is not set.

#### Scenario: PORT is set
- **GIVEN** the container starts with `PORT=9090`
- **WHEN** a client calls `GET /actuator/health` on port 9090
- **THEN** the response is `200`

#### Scenario: PORT is not set
- **GIVEN** the container starts without `PORT`
- **WHEN** a client calls `GET /actuator/health` on port 8080
- **THEN** the response is `200`

### Requirement: Database configuration from the environment
The service SHALL read the database URL, user and password only from the environment (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`). Neither the image nor the packaged application properties MUST contain database credentials.

#### Scenario: Credentials supplied by the environment
- **GIVEN** a reachable Postgres and the three variables set
- **WHEN** the container starts
- **THEN** the service connects to that database and readiness reports `UP`

#### Scenario: No credentials in the image
- **GIVEN** the image built from `order-service`
- **WHEN** its environment and packaged application properties are inspected
- **THEN** no datasource URL, user or password is present

#### Scenario: Database configuration missing
- **GIVEN** the container starts without `SPRING_DATASOURCE_URL`
- **WHEN** the service starts
- **THEN** startup fails with an error naming the missing datasource configuration and the container exits with a non-zero status

### Requirement: Health without internal details
`GET /actuator/health` SHALL return only the overall status (`UP` or `DOWN`) and the names of the probe groups, with no component names, versions or connection details, in every profile.

#### Scenario: Healthy service
- **GIVEN** the service is running and its database is reachable
- **WHEN** a client calls `GET /actuator/health`
- **THEN** the response is `200` with `status` `UP`, `groups` listing only `liveness` and `readiness`, and no `components` or `details` member

#### Scenario: Database unreachable
- **GIVEN** the service is running and its database becomes unreachable
- **WHEN** a client calls `GET /actuator/health`
- **THEN** the response is `503` with `status` `DOWN` and no `components` or `details` member

### Requirement: Liveness and readiness probes
The service SHALL expose `GET /actuator/health/liveness` and `GET /actuator/health/readiness`. Liveness MUST NOT depend on the database; readiness MUST report `DOWN` while the database is unreachable.

#### Scenario: Both probes up
- **GIVEN** the service is running and its database is reachable
- **WHEN** a client calls each probe endpoint
- **THEN** both respond `200` with status `UP`

#### Scenario: Database unreachable
- **GIVEN** the service is running and its database becomes unreachable
- **WHEN** a client calls each probe endpoint
- **THEN** readiness responds `503` with status `DOWN`
- **AND** liveness responds `200` with status `UP`

### Requirement: Migrations on startup can be turned off
The service SHALL apply pending database migrations on startup by default. When `SPRING_FLYWAY_ENABLED=false`, it MUST NOT apply or attempt any migration, and it MUST still refuse to start when the schema does not match what it expects.

#### Scenario: Default startup migrates
- **GIVEN** an empty database and no `SPRING_FLYWAY_ENABLED` variable
- **WHEN** the service starts
- **THEN** all migrations are applied and readiness reports `UP`

#### Scenario: Migrations turned off on a migrated database
- **GIVEN** a database with every migration applied and `SPRING_FLYWAY_ENABLED=false`
- **WHEN** the service starts
- **THEN** it applies no migration, its migration history is unchanged and readiness reports `UP`

#### Scenario: Migrations turned off on an empty database
- **GIVEN** an empty database and `SPRING_FLYWAY_ENABLED=false`
- **WHEN** the service starts
- **THEN** it creates no table and startup fails because the schema is missing

### Requirement: Local services start only in development
Automatic start of local backing services (Docker Compose) SHALL happen only when the `local` profile is active. Without that profile, the service MUST NOT try to start or connect to Docker Compose.

#### Scenario: Developer run
- **GIVEN** a developer machine with Docker running
- **WHEN** the developer runs `./mvnw spring-boot:run`
- **THEN** the `local` profile is active and Postgres is started from `compose.yaml`

#### Scenario: Container run
- **GIVEN** the container starts without the `local` profile
- **WHEN** the service starts
- **THEN** it does not look for Docker or `compose.yaml` and uses only the configured datasource

### Requirement: Graceful shutdown
On `SIGTERM` the service SHALL stop accepting new requests, let in-flight requests finish, and exit within 10 seconds, the time Cloud Run waits before it kills the container.

#### Scenario: Request in flight at shutdown
- **GIVEN** a request that is being processed
- **WHEN** the container receives `SIGTERM`
- **THEN** that request completes with its normal response
- **AND** a new request sent after `SIGTERM` is refused

#### Scenario: Request that outlasts the grace period
- **GIVEN** a request still running when the shutdown grace period ends
- **WHEN** the grace period ends
- **THEN** the service stops anyway and exits within 10 seconds of `SIGTERM`

### Requirement: Same database users in development and tests
Local development and integration tests SHALL use the same database users and permissions as production: one user for the migrations and another for the service, which cannot change the schema. Both environments and production MUST take the permissions from the same file.

#### Scenario: Developer run
- **GIVEN** a developer machine with an empty local database
- **WHEN** the developer runs `./mvnw spring-boot:run`
- **THEN** the migrations run as the migration user, the service connects as the service user and readiness reports `UP`

#### Scenario: Service user changes the schema
- **GIVEN** the local database or the one used by the tests
- **WHEN** the service user tries to create, alter or drop a table
- **THEN** the database refuses the operation

#### Scenario: Missing permission found by a test
- **GIVEN** a change that makes the service need a permission its user does not have
- **WHEN** the integration tests run
- **THEN** they fail

### Requirement: Migrate and exit
The image SHALL be able to apply the pending migrations and exit by itself, without listening for HTTP, when the environment asks for it. The exit status MUST be 0 only when the schema is up to date and matches what the service expects.

#### Scenario: Empty database
- **GIVEN** an empty database and the image started in this mode
- **WHEN** it finishes
- **THEN** every migration is applied, the exit status is 0 and no port was opened

#### Scenario: Nothing to apply
- **GIVEN** a database with every migration applied
- **WHEN** the image runs in this mode
- **THEN** the exit status is 0 and the migration history is unchanged

#### Scenario: Migration not possible
- **GIVEN** a database that refuses the credentials
- **WHEN** the image runs in this mode
- **THEN** it exits by itself with a non-zero status and the log names the cause
