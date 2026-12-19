# Spec Delta

## ADDED Requirements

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

## REMOVED Requirements

### Requirement: Explicit tolerance for layers that do not exist yet
**Reason**: `create-order` introduces the first `domain`, `application` and `adapters` classes, so the temporary tolerance (`allowEmptyShould(true)` per rule) is no longer needed and would hide a rule that stops matching code.
**Migration**: Remove `.allowEmptyShould(true)` and the `TODO(create-order)` comments from every rule in `ArchitectureTest`. Covered by "Layer rules always check code".
