# Spec Delta

## ADDED Requirements

### Requirement: Private service
The running service SHALL accept requests only from authorized Google identities, over HTTPS. Anonymous requests MUST be refused before they reach the service.

#### Scenario: Anonymous request
- **GIVEN** the service is deployed
- **WHEN** a client without credentials calls any of its paths
- **THEN** the response is `403` and no instance of the service starts

#### Scenario: Authorized developer
- **GIVEN** the database is running and the developer has access to the service
- **WHEN** they send a valid `POST /orders` with their Google identity
- **THEN** the order is created

### Requirement: Limited number of instances
The service SHALL run no instances while it has no traffic, and never more than two for one version. The connections of two versions running at once, during a deployment, MUST fit within what the database accepts.

#### Scenario: No traffic
- **GIVEN** the service has received no requests for a while
- **WHEN** its instances are counted
- **THEN** there are none and no compute is charged

#### Scenario: Deployment under load
- **GIVEN** the previous version runs with its maximum of instances
- **WHEN** a new version also reaches its maximum
- **THEN** the database still accepts a developer's connection

### Requirement: Own identity for migrations
Migrations SHALL run with their own identity, the only service identity that can read the password of the migration user. It MUST NOT be able to read the password of the service's user.

#### Scenario: Migration identity reads the service password
- **GIVEN** the identity that runs the migrations
- **WHEN** it tries to read the password of the service's user
- **THEN** access is denied

### Requirement: Pipeline limited to delivering
The pipeline identity SHALL be able only to publish images, update and run the service and its migration job, and start the database through its schedule. It MUST NOT be able to change the database instance, permissions or any other resource.

#### Scenario: Pipeline changes the database instance
- **GIVEN** the pipeline identity
- **WHEN** it tries to change or delete the database instance
- **THEN** access is denied

#### Scenario: Pipeline opens the service to everyone
- **GIVEN** the pipeline identity
- **WHEN** it tries to change who can call the service
- **THEN** access is denied

### Requirement: Deliveries do not conflict with the infrastructure code
The infrastructure code SHALL define the configuration of the service, and deliveries SHALL change only its version. Applying the infrastructure code MUST NOT change the version that is running.

#### Scenario: Plan after a delivery
- **GIVEN** the infrastructure code has been applied and a new version was delivered
- **WHEN** a new plan is made
- **THEN** it reports no changes
