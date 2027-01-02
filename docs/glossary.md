# Glossary

The terms and abbreviations used in this repository. In the other documents, the first mention of a term links here: hold the mouse over it to read the definition.

## How we work

### PR
Pull request: a proposed change that is reviewed and checked before it enters `main`.

### GitHub Actions
The machines of GitHub that run our checks and deliveries. The steps are in `.github/workflows/`.

### CI
Continuous Integration: automatic checks that say whether a change is correct. They run in every PR and after the merge.

### CD
Continuous Delivery: putting a change in production automatically once its checks pass.

### ADR
Architecture Decision Record: a short document that says what was decided and why. Ours are in `docs/adr/`.

### OpenSpec
The tool we use to write what the system must do before writing the code. The files are in `openspec/`.

### Smoke test
A quick test that something starts and does the basics, before looking at the details.

### Mermaid
A language to draw diagrams with text, so that Git shows what changed in them.

## Design of the service

### C4
A way to draw architecture in four levels of zoom: context, containers, components and code.

### Clean Architecture
Organizing the code so that the business rules do not depend on the web, the database or a framework.

### CQRS
Command Query Responsibility Segregation: the code that changes data (commands) is separate from the code that only reads it (queries).

### Read model
A class with only the data that one query shows. It has no business rules.

### Cursor
The place where the next page of a list starts, as text that the client does not need to understand.

### Port
An interface that says what the application needs, such as storing an order, without saying how.

### Adapter
The code that connects a port with something real, such as PostgreSQL or HTTP.

### Domain model
The classes that represent the business, such as an order and its lines, and the rules they follow.

### Sealed result
A closed list of possible answers of a use case. The compiler makes sure that none is forgotten.

### Idempotency key
A value sent with a request so that repeating it does not create a second order.

### Problem details
The standard format for errors in an HTTP API, defined in RFC 9457.

## Java and the database

### Spring Boot
The framework that starts the service and connects its parts.

### JPA
Java Persistence API: the standard way to store Java objects in tables.

### JDBC
Java Database Connectivity: how Java connects to a database. Its address starts with `jdbc:`.

### Flyway
The tool that applies the migrations in order and remembers which ones were already applied.

### Migration
A file with SQL that changes the structure of the database, such as adding a table or a column.

### Schema
The structure of the database: its tables, columns and rules, without the data.

### Optimistic locking
Detecting that two people changed the same row at once, with a version number, instead of blocking it.

### Testcontainers
A library that starts a real PostgreSQL in Docker for the tests, and removes it at the end.

### ArchUnit
A library that tests the architecture, for example that the domain does not use Spring.

## Containers

### Image
A package with the program and all it needs to run. A container is an image that is running.

### Dockerfile
The recipe to build an image.

### Docker Compose
A tool that starts the containers a developer needs, from the file `compose.yaml`.

### Health check
A question the platform asks the service from time to time to know whether it works.

### Liveness
The health check that asks whether the program is blocked. If it fails, the instance is replaced.

### Readiness
The health check that asks whether the service can take requests now. It includes the database.

### SIGTERM
The signal that asks a program to finish what it is doing and stop.

## Google Cloud

### Cloud Run
The service of Google that runs our image. It starts instances when requests arrive and stops them after.

### Revision
One deployed version of a service in Cloud Run. The traffic can go back to an earlier one.

### Cloud SQL
The service of Google that manages our PostgreSQL: the server, its backups and its updates.

### Artifact Registry
The private store of Google where our images are kept.

### Secret Manager
The service of Google that stores the passwords and controls who can read them.

### Cloud Scheduler
The service of Google that runs tasks at a fixed time. It stops and starts our database.

### Service account
An identity for a program instead of a person, with its own permissions.

### Workload Identity Federation
How GitHub enters Google Cloud without a password: it proves who it is and gets credentials that expire.

### VPC
Virtual Private Cloud: a private network of our own inside Google Cloud, closed to the Internet. Ours is called `marketplace`.

### Subnet
A part of a network, with its own range of addresses. Cloud Run takes its private addresses from one.

### Peering
A private connection between two networks, so they can talk without the Internet. It joins our network to the one where Google runs Cloud SQL.

## Terraform

### Terraform
The tool that creates the cloud resources from files that describe what must exist.

### Plan
The list of what Terraform would create, change or delete, before doing it.

### State
The record Terraform keeps of what it created. It is in a private bucket, not in Git.

### Provider
The plugin that lets Terraform talk to a platform, such as Google Cloud.
