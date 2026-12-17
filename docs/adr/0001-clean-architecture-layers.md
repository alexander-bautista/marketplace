# ADR 0001: Clean Architecture layers in order-service, enforced by ArchUnit

- **Status:** Accepted
- **Date:** 2026-12-17
- **Change:** `openspec/changes/enforce-architecture-rules`

## Context

`order-service` (Java 21, Spring Boot 4) will hold the order domain logic of the marketplace. We want business rules that can be tested without Spring, a database or HTTP, and that survive changes of framework or persistence technology.

A convention that lives only in documentation erodes: one `@Autowired` or `@Entity` in the domain is easy to add and hard to notice in review. The rule therefore needs to be checked by the build.

## Decision

`order-service` code is organized in three layers under `com.marketplace.order`:

```
adapters (in/web, out/persistence)  ──>  application  ──>  domain
```

1. `domain` MUST NOT depend on Spring (`org.springframework..`) or JPA (`jakarta.persistence..`).
2. `application` MUST NOT depend on Spring or JPA.
3. Dependencies point inward: `domain` MUST NOT depend on `application` or `adapters`; `application` MUST NOT depend on `adapters`.
4. Adapters may depend on `application`, `domain` and any framework. JPA entities live only in adapters.

### Enforcement

- The rules are defined once in `order-service/src/test/java/com/marketplace/order/architecture/LayerRules.java`, parameterized by base package.
- `order-service/src/test/java/com/marketplace/order/architecture/ArchitectureTest.java` applies them to production classes on every `./mvnw test`, using `archunit-junit5` (test scope only).
- `order-service/src/test/java/com/marketplace/order/architecture/LayerRulesTest.java` proves each rule detects its violation against isolated fixtures under `architecture/fixture/`. Fixtures avoid Spring stereotypes and `@Entity` so `@SpringBootTest` does not pick them up.

### Temporary tolerance for empty layers

While `domain` and `application` have no classes, each rule in `ArchitectureTest` opts into `.allowEmptyShould(true)` individually, marked `TODO(create-order)`. Tolerance is never enabled globally (no `archRule.failOnEmptyShould=false` in `archunit.properties`), so a rule that matches nothing by mistake, such as a misspelled package, still fails.

**When to remove it:** in the change that introduces the `CreateOrder` use case, which creates the first `domain` and `application` classes. From then on every rule must match real code.

## Consequences

- A layer violation fails the build and names the offending class and dependency, before code review.
- Domain and application code must reach infrastructure through ports (interfaces) declared in `domain`/`application` and implemented in adapters. This adds some mapping code (for example, domain records vs. JPA entities).
- Until `CreateOrder` lands, `ArchitectureTest` passes without checking production classes; the rules themselves are exercised by `LayerRulesTest`.
- Out of scope for now: naming conventions, cycle detection and annotation rules. They can be added to `LayerRules` later with their own fixtures.

## Alternatives considered

- **Documentation and code review only.** Rejected: not enforced, erodes silently.
- **ArchUnit `layeredArchitecture()`.** More compact, but a single rule whose empty layers can only be tolerated all together (`withOptionalLayers(true)`), which conflicts with per-rule tolerance.
- **Separate Maven/Gradle modules per layer.** Stronger compile-time isolation, but too much build overhead for a service that does not yet have a domain. Can be revisited once the layers grow.
