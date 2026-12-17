# Proposal

## Why

`openspec/config.yaml` states that `domain` and `application` must not depend on Spring, JPA or adapters, and that ArchUnit enforces it. Today there are no ArchUnit rules at all, and the dependency (`archunit-junit` 0.8.3, from 2018, built for JUnit 4 and in compile scope) does not work with the project's JUnit 5 tests. This should be fixed before the first use case (`CreateOrder`) is written, so the architecture is protected from the first domain class onward.

## What Changes

- Replace `archunit-junit` 0.8.3 with `archunit-junit5` 1.5.1, in `<scope>test</scope>`.
- Add `ArchitectureTest` with the layer rules: `domain` and `application` free of Spring, JPA (`jakarta.persistence`) and `..adapters..` dependencies, and `domain` not depending on `application`.
- Each rule carries its own `.allowEmptyShould(true)` while `domain` and `application` do not exist. A global `failOnEmptyShould=false` in `archunit.properties` is **not** used, so a rule that ends up empty by mistake (for example, a misspelled package) still fails.
- Add a fixture that violates the rules, in an isolated package imported only by its own test, to prove the rules detect violations.
- Create `docs/adr/0001-clean-architecture-layers.md` recording the layering decision and how it is enforced.

## Capabilities

### New Capabilities
- `architecture-conformance`: automatic verification, as part of the test build, that `order-service` code respects the Clean Architecture layer dependencies.

### Modified Capabilities
_(none)_

## Impact

- `order-service/pom.xml`: the ArchUnit dependency changes.
- `order-service/src/test/java/com/marketplace/order/architecture/`: the new test and the isolated fixture.
- `docs/adr/0001-clean-architecture-layers.md`: the new ADR.
- No change to production code or to the API.

## Out of scope

- Creating the `domain`, `application` or `adapters` packages, or moving `playgroud/` into a layer.
- Fixing the `playgroud` package typo.
- Removing `.allowEmptyShould(true)`: kept as a deferred task in `tasks.md`, closed in the `CreateOrder` change. The code carries a `// TODO(create-order): remove allowEmptyShould` so it is not lost.
- Architecture rules beyond layer dependencies (naming, cycles, annotations).

ADR: [docs/adr/0001-clean-architecture-layers.md](../../../../docs/adr/0001-clean-architecture-layers.md)
