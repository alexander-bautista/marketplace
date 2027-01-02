# Spec Delta

## ADDED Requirements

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
