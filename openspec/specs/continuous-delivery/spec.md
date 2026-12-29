# continuous-delivery Specification

## Purpose

Defines how a change merged to `main` reaches production: when a delivery starts, the order of its steps, what happens when one of them fails, and how to return to an earlier version.

## Requirements

### Requirement: Delivery after a merge to main
A merge to `main` SHALL deliver the service to production without manual steps, only after every CI check of that commit has passed. Nothing MUST be delivered from a PR or from another branch.

#### Scenario: Merge with green checks
- **GIVEN** a merge to `main` that changes the service
- **WHEN** all the checks of that commit pass
- **THEN** that version is running in production and no one had to do anything

#### Scenario: Failed check
- **GIVEN** a merge to `main` that changes the service
- **WHEN** any check of that commit fails
- **THEN** no image is published, no migration runs and production does not change

#### Scenario: Open PR
- **GIVEN** an open PR that changes the service
- **WHEN** its checks pass
- **THEN** nothing is published or deployed

### Requirement: Deliver only when the service changed
A delivery SHALL be skipped when `order-service` is the same as in the version running in production, not counting its documentation. The comparison MUST be against what is running, not against the previous commit.

#### Scenario: Only documentation or specs changed
- **GIVEN** a merge that changes only Markdown files or `openspec/`
- **WHEN** its checks pass
- **THEN** the delivery is skipped and the database is not started

#### Scenario: Earlier delivery failed
- **GIVEN** a change to the service whose delivery failed
- **WHEN** a later merge changes only documentation
- **THEN** the pending change to the service is delivered

#### Scenario: Nothing deployed yet
- **GIVEN** production has never received a version of the service
- **WHEN** a merge to `main` passes its checks
- **THEN** the service is delivered

### Requirement: Deploy the tested image
The image deployed to production SHALL be the same one that passed the checks, without building it again. It MUST be identified by its content, and it MUST be possible to know which commit it comes from.

#### Scenario: Same image
- **GIVEN** a finished delivery
- **WHEN** the image in production is compared with the one the checks used
- **THEN** they have the same content

#### Scenario: Commit of the running version
- **GIVEN** a version running in production
- **WHEN** a developer looks at it with `gcloud`
- **THEN** they see the commit it was built from

### Requirement: Database running before a delivery
A delivery SHALL start the database if it is stopped and wait until it is available. If it is not available within 20 minutes, the delivery MUST fail without changing production. A database started this way runs until the next scheduled stop.

#### Scenario: Merge at night
- **GIVEN** the database is stopped by its schedule
- **WHEN** a delivery starts
- **THEN** the database starts, and the migrations wait until it is available

#### Scenario: Database already running
- **GIVEN** the database is running
- **WHEN** a delivery starts
- **THEN** it continues without waiting

#### Scenario: Database does not start
- **GIVEN** the database is stopped
- **WHEN** 20 minutes pass and it is still not available
- **THEN** the delivery fails with a message that says so, and no migration runs

### Requirement: Migrations before the new version
A delivery SHALL apply the pending migrations, as the migration user, before the new version receives traffic. If a migration fails, the new version MUST NOT be deployed.

#### Scenario: Pending migration
- **GIVEN** a version that includes a new migration
- **WHEN** it is delivered
- **THEN** the migration is applied before the new version starts

#### Scenario: Failed migration
- **GIVEN** a version whose migration fails
- **WHEN** it is delivered
- **THEN** the delivery fails and the previous version keeps serving

#### Scenario: No pending migration
- **GIVEN** a version without new migrations
- **WHEN** it is delivered
- **THEN** the migration step finishes without changing the schema

### Requirement: Failed deployment keeps the previous version
A new version SHALL receive traffic only after it reports that it is ready, database included. If it does not become ready, the previous version MUST keep all the traffic and the delivery MUST fail.

#### Scenario: New version does not start
- **GIVEN** a version running in production
- **WHEN** a new version fails to become ready
- **THEN** the previous one keeps answering every request and the delivery is reported as failed

### Requirement: One delivery at a time
Two deliveries MUST NOT run at the same time, and a new merge MUST NOT interrupt one in progress. When several merges wait, only the most recent SHALL be delivered. An older commit MUST NOT replace a newer one.

#### Scenario: Merge during a delivery
- **GIVEN** a delivery is running its migrations
- **WHEN** another change is merged
- **THEN** the first delivery finishes before the second one starts

#### Scenario: Old run started again
- **GIVEN** a newer commit is already in `main`
- **WHEN** someone runs the delivery of an older commit again
- **THEN** it is skipped

### Requirement: No private values in public logs
The repository is public, so its logs are too. The output of a delivery MUST NOT show passwords, credentials or the Google Cloud project id.

#### Scenario: Logs of a finished delivery
- **GIVEN** a finished delivery
- **WHEN** its complete log is searched for the project id, the database passwords and access tokens
- **THEN** none of them is there

### Requirement: Return to an earlier version
A developer SHALL be able to send the traffic back to the previous version with one command, without building an image. Migrations MUST NOT be undone by this.

#### Scenario: Defect found after a delivery
- **GIVEN** a new version with a defect
- **WHEN** the developer runs the documented command
- **THEN** the previous version receives all the traffic and the data is kept
