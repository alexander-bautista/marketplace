# architecture-conformance Specification

## Purpose

Automatically verify, on every `order-service` test run, that the code respects the Clean Architecture layer dependencies (domain → application → adapters), so a violation breaks the build instead of reaching code review.

## Requirements

### Requirement: Domain independent of frameworks and persistence
Code in the `domain` layer MUST NOT depend on Spring or on the JPA persistence API. The check SHALL run together with the service's tests.

#### Scenario: Domain without framework dependencies
- **GIVEN** `domain` classes that use only the JDK and other `domain` classes
- **WHEN** the service's tests run
- **THEN** the architecture check passes

#### Scenario: Domain that imports Spring
- **GIVEN** a `domain` class that uses a Spring annotation or type
- **WHEN** the service's tests run
- **THEN** the check fails
- **AND** the message names the offending class and the forbidden dependency

#### Scenario: Domain that imports JPA
- **GIVEN** a `domain` class that uses a `jakarta.persistence` type
- **WHEN** the service's tests run
- **THEN** the check fails and names the offending class

### Requirement: Application independent of frameworks and persistence
Code in the `application` layer MUST NOT depend on Spring or on the JPA persistence API.

#### Scenario: Application without framework dependencies
- **GIVEN** `application` classes that use only the JDK, `domain` and other `application` classes
- **WHEN** the service's tests run
- **THEN** the architecture check passes

#### Scenario: Application that imports Spring
- **GIVEN** an `application` class that uses a Spring annotation or type
- **WHEN** the service's tests run
- **THEN** the check fails and names the offending class

### Requirement: Direction of dependencies between layers
Dependencies MUST point inward: `domain` MUST NOT depend on `application` or `adapters`, and `application` MUST NOT depend on `adapters`.

#### Scenario: Domain that depends on application
- **GIVEN** a `domain` class that references an `application` class
- **WHEN** the service's tests run
- **THEN** the check fails and names both classes

#### Scenario: Application that depends on an adapter
- **GIVEN** an `application` class that references an `adapters` class
- **WHEN** the service's tests run
- **THEN** the check fails and names both classes

#### Scenario: Adapter that depends on application and domain
- **GIVEN** an `adapters` class that references `application` and `domain` classes
- **WHEN** the service's tests run
- **THEN** the architecture check passes

### Requirement: Layer rules always check code
Every layer rule MUST check at least one class. A rule that matches no class MUST fail, whatever the reason.

#### Scenario: Layers with code
- **GIVEN** classes exist in `domain`, `application` and `adapters`
- **WHEN** the service's tests run
- **THEN** every layer rule checks at least one class and the architecture check passes

#### Scenario: Rule that matches no code by mistake
- **GIVEN** a layer rule whose target package matches no class, for example because of a misspelled name
- **WHEN** the rule is evaluated
- **THEN** the check fails, reporting that the rule checked no classes

### Requirement: Verification tooling kept out of the production artifact
Architecture verification tooling MUST be available only at test time and MUST NOT be included in the service's deployable artifact.

#### Scenario: Production classpath
- **GIVEN** the service build
- **WHEN** the artifact's runtime dependencies are inspected
- **THEN** the architecture verification library does not appear

### Requirement: Commands and queries kept separate
Code that changes orders (commands) and code that only reads them (queries) MUST NOT depend on each other, in the application layer or in persistence.

#### Scenario: Query that depends on a command
- **GIVEN** a query class that references a command class of the same layer
- **WHEN** the service's tests run
- **THEN** the check fails and names both classes

#### Scenario: Command that depends on a query
- **GIVEN** a command class that references a query class of the same layer
- **WHEN** the service's tests run
- **THEN** the check fails and names both classes

### Requirement: Queries independent of the domain model
Queries MUST NOT depend on the domain model, except for the identifiers of an order, a buyer and a country.

#### Scenario: Query that uses identifiers
- **GIVEN** a query class that uses only the identifiers of an order, a buyer and a country from `domain`
- **WHEN** the service's tests run
- **THEN** the architecture check passes

#### Scenario: Query that loads the aggregate
- **GIVEN** a query class that references the `Order` aggregate
- **WHEN** the service's tests run
- **THEN** the check fails and names the offending class
