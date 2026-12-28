# gcp-infrastructure Specification

## Purpose

Defines the Google Cloud resources the marketplace runs on: how they are created and changed, when the database is available, who can reach it, and how secrets, images and identities are protected at a low monthly cost.

## Requirements

### Requirement: Infrastructure defined as code
Every Google Cloud resource of the marketplace SHALL be created and changed from the code in the repository, except the bucket that holds the infrastructure state and the billing budget. Applying the same code twice MUST NOT change anything the second time.

#### Scenario: Resources created from an empty project
- **GIVEN** a project with billing enabled and none of the marketplace resources
- **WHEN** the infrastructure code is applied
- **THEN** all the resources exist and no manual step in the console is needed

#### Scenario: Nothing to change
- **GIVEN** the code has been applied and has not changed
- **WHEN** a new plan is made, whether the database is running or stopped
- **THEN** the plan reports no changes

### Requirement: Infrastructure code checked in CI
Every PR SHALL check the format, validity and tests of the infrastructure code, without credentials for Google Cloud.

#### Scenario: Valid code
- **GIVEN** a PR with well-formed infrastructure code whose tests pass
- **WHEN** CI runs
- **THEN** the infrastructure check passes without contacting Google Cloud

#### Scenario: Unsafe change
- **GIVEN** a PR that gives the database a public IP address
- **WHEN** CI runs
- **THEN** the infrastructure check fails

### Requirement: Managed database at the lowest cost
The database SHALL be a managed PostgreSQL with the same major version as local development and tests, in the smallest available size, with daily backups. Its disk MUST have a maximum size, and the database MUST be protected against accidental deletion.

#### Scenario: Same version everywhere
- **GIVEN** the infrastructure code, `compose.yaml` and the Testcontainers configuration
- **WHEN** their PostgreSQL major versions are compared
- **THEN** all of them are 18

#### Scenario: Accidental deletion
- **GIVEN** the database exists
- **WHEN** someone tries to delete it without first turning off its protection
- **THEN** the deletion is refused and the data is kept

### Requirement: Database without public address
The database MUST NOT have a public IP address. It SHALL accept only encrypted connections, from the marketplace's private network.

#### Scenario: Connection from the internet
- **GIVEN** a machine outside the private network
- **WHEN** it looks for an address to open a PostgreSQL connection
- **THEN** the database has no public address to connect to

#### Scenario: Unencrypted connection
- **GIVEN** a client inside the private network
- **WHEN** it connects without encryption
- **THEN** the database refuses the connection

### Requirement: Database stopped at night
The database SHALL stop every day at 00:00 and start every day at 08:00, `America/Bogota` time. Stopping MUST keep all data. Developers MAY start or stop it by hand at any time; the next scheduled action still applies.

#### Scenario: Nightly stop
- **GIVEN** the database is running
- **WHEN** it is 00:00 in Bogotá
- **THEN** the database stops and its compute is no longer charged

#### Scenario: Morning start
- **GIVEN** the database is stopped
- **WHEN** it is 08:00 in Bogotá
- **THEN** the database starts and has the same data as before

#### Scenario: Started by hand at night
- **GIVEN** a developer starts the database at 02:00
- **WHEN** no other action is taken
- **THEN** it stays running until 00:00 of the next night

### Requirement: Database passwords only in the secret store
Database passwords SHALL be generated and stored only in the secret store, a different one for each user. They MUST NOT appear in the repository, in the infrastructure state or in the output of a plan. A password SHALL change only when a rotation is requested. The identity of the running service MUST be able to read only the password of the service's own user.

#### Scenario: Passwords absent from the state
- **GIVEN** the infrastructure has been applied
- **WHEN** the state is searched for the passwords
- **THEN** none of them is there

#### Scenario: Apply without a rotation
- **GIVEN** the infrastructure has been applied
- **WHEN** an unrelated change is applied
- **THEN** the passwords stay the same

#### Scenario: Rotation
- **GIVEN** a rotation is requested for one user
- **WHEN** the change is applied
- **THEN** that user has a new password in the database and in the secret store, and the other user keeps its own

#### Scenario: Service identity reads the migration password
- **GIVEN** the identity of the running service
- **WHEN** it tries to read the password of the migration user
- **THEN** access is denied

#### Scenario: Pipeline identity reads the secret
- **GIVEN** the identity used by the delivery pipeline
- **WHEN** it tries to read any database password
- **THEN** access is denied

### Requirement: Separate database users
Migrations and the running service SHALL use different database users. The migration user owns the tables and can change the schema. The service user MUST be able to read and write rows and MUST NOT be able to change the schema.

#### Scenario: Service user works with data
- **GIVEN** a table created by the migration user
- **WHEN** the service user reads, inserts, updates and deletes rows
- **THEN** every operation succeeds

#### Scenario: Service user changes the schema
- **GIVEN** the service user
- **WHEN** it tries to create, alter or drop a table
- **THEN** the database refuses the operation

### Requirement: SQL access for developers
An authorized developer SHALL be able to query the running database from their machine with `gcloud` and their Google account, without a database password. That access MUST be read-only. A caller without permission in the project MUST be refused.

#### Scenario: Authorized query
- **GIVEN** the database is running and the developer has access to the project
- **WHEN** they run a `SELECT` with `gcloud`
- **THEN** the rows are returned

#### Scenario: Write attempt
- **GIVEN** the database is running and the developer has access to the project
- **WHEN** they run an `UPDATE` with their Google account
- **THEN** the database refuses it

#### Scenario: Caller without permission
- **GIVEN** a Google account with no role in the project
- **WHEN** it sends the same query
- **THEN** access is denied

### Requirement: Private image registry
Container images SHALL be stored in a private registry that keeps the most recent images and deletes older ones automatically.

#### Scenario: Anonymous download
- **GIVEN** an image in the registry
- **WHEN** a client without credentials tries to download it
- **THEN** access is denied

#### Scenario: Old images
- **GIVEN** more images than the number to keep
- **WHEN** the clean-up runs
- **THEN** only the most recent images remain

### Requirement: Pipeline access without stored keys
GitHub Actions SHALL access Google Cloud with temporary credentials, issued only to workflows of this repository that run on `main`. No long-lived key MUST exist.

#### Scenario: Workflow on main
- **GIVEN** a workflow of this repository running on `main`
- **WHEN** it asks for credentials
- **THEN** it gets temporary credentials for the pipeline identity

#### Scenario: Another repository or branch
- **GIVEN** a workflow of another repository, or of another branch
- **WHEN** it asks for credentials
- **THEN** the request is denied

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
