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

### Requirement: Explicit tolerance for layers that do not exist yet
Each layer rule SHALL pass when its layer has no code yet, only if that rule explicitly declares the tolerance. A rule without that declaration that matches no code MUST fail.

#### Scenario: Layer not created yet
- **GIVEN** there is no code in `domain` or `application`
- **WHEN** the service's tests run
- **THEN** the layer rules pass

#### Scenario: Rule that matches no code by mistake
- **GIVEN** a rule with no declared tolerance whose target package matches no class, for example because of a misspelled name
- **WHEN** the rule is evaluated
- **THEN** the check fails, reporting that the rule checked no classes

### Requirement: Verification tooling kept out of the production artifact
Architecture verification tooling MUST be available only at test time and MUST NOT be included in the service's deployable artifact.

#### Scenario: Production classpath
- **GIVEN** the service build
- **WHEN** the artifact's runtime dependencies are inspected
- **THEN** the architecture verification library does not appear
