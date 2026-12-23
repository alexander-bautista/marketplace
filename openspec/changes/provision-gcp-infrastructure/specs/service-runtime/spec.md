# Spec Delta

## ADDED Requirements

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
