# Design

## Context

See `proposal.md` (Why) and `specs/architecture-conformance/spec.md` (requirements).

- `order-service` runs on Spring Boot 4.2.0. Its BOM pins JUnit Jupiter/Platform 6.1.3.
- The `domain`, `application` and `adapters` packages do not exist yet. There is only `com.marketplace.order` and `playgroud/`.
- `@SpringBootTest` (in `OrderServiceApplicationTests`) scans components and JPA entities from `com.marketplace.order`, **including test classes**. Any fixture annotated with `@Component` or `@Entity` under that package would end up in the Spring context.

## Goals / Non-Goals

**Goals:**
- A single definition of each rule, reused by the production test and by the fixture tests, so what the fixtures prove is exactly what protects the real code.
- Failure messages that name the offending class and the forbidden dependency.

**Non-Goals:**
- A generic or file-configurable rule DSL.
- Checking test code. The rules apply only to production classes.

## Decisions

### D1. Rules parameterized by base package (`LayerRules`)

`LayerRules` (in test sources, `com.marketplace.order.architecture`) takes a base package and exposes one strict `ArchRule` per requirement:

| Method | Rule |
|---|---|
| `domainIndependentOfFrameworks()` | `noClasses().that().resideInAPackage(base + ".domain..")` `.should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta.persistence..")` |
| `applicationIndependentOfFrameworks()` | same as above, for `.application..` |
| `domainDependsOnNothingOutward()` | `domain` does not depend on `.application..` or `.adapters..` |
| `applicationDoesNotDependOnAdapters()` | `application` does not depend on `.adapters..` |

- Production: `new LayerRules("com.marketplace.order")`.
- Fixtures: `new LayerRules("com.marketplace.order.architecture.fixture.<case>")`.

Packages are anchored to the base (`com.marketplace.order.domain..`) rather than `..domain..`. That way a subpackage named `domain` inside an adapter is not caught by accident, and the fixtures stay outside the reach of the production rules.

*Rejected alternative:* `layeredArchitecture()`. It gives more compact rules, but it is a single rule, and with empty layers it needs `withOptionalLayers(true)` for all of them at once. That conflicts with the per-rule tolerance the spec requires.

### D2. Empty-layer tolerance: `.allowEmptyShould(true)` per rule, at the point of use

`LayerRules` returns **strict** rules. `ArchitectureTest` applies `.allowEmptyShould(true)` to each `@ArchTest` field explicitly, with `// TODO(create-order): remove allowEmptyShould`.

- No `archunit.properties` with `archRule.failOnEmptyShould=false` is created.
- A new rule added without the tolerance still fails if it ends up empty, for example because of a misspelled package. That is the "Rule that matches no code by mistake" scenario.

*Rejected alternative:* the global flag. It would hide exactly the mistake we want to catch.

### D3. Production test on the ArchUnit JUnit 5 engine

`ArchitectureTest` uses `@AnalyzeClasses(packages = "com.marketplace.order", importOptions = ImportOption.DoNotIncludeTests.class)` and `@ArchTest` fields. `DoNotIncludeTests` excludes the fixtures and is the second isolation barrier, alongside the anchoring in D1.

### D4. Fixtures isolated per case, outside Spring's scanning

Each case lives in its own base package under `com.marketplace.order.architecture.fixture`. Only `LayerRulesTest` imports them, with `new ClassFileImporter().importPackages(base)`:

| Base package (`fixture.`…) | Contents | Expected result |
|---|---|---|
| `valid` | pure `domain`, `application` using `domain`, `adapters` using both plus Spring | every rule passes |
| `springindomain` | `domain` class using `org.springframework.util.Assert` | `domainIndependentOfFrameworks` fails |
| `jpaindomain` | `domain` class with a `jakarta.persistence.EntityManager` field | `domainIndependentOfFrameworks` fails |
| `springinapplication` | `application` class using `org.springframework.util.Assert` | `applicationIndependentOfFrameworks` fails |
| `domaintoapplication` | `domain` referencing an `application` class | `domainDependsOnNothingOutward` fails |
| `applicationtoadapter` | `application` referencing an `adapters` class | `applicationDoesNotDependOnAdapters` fails |

The fixtures do **not** use stereotypes (`@Component`, `@Service`…) or `@Entity`. They depend on types or call static methods instead, so `@SpringBootTest` does not register them as beans or entities (see Context).

The "rule that matches no code by mistake" scenario is tested with a strict rule over a base package that does not exist. The expected result is an `AssertionError` containing "failed to check any classes".

### D5. Dependency

```xml
<dependency>
  <groupId>com.tngtech.archunit</groupId>
  <artifactId>archunit-junit5</artifactId>
  <version>1.5.1</version>
  <scope>test</scope>
</dependency>
```

The version is pinned in the pom, because Spring Boot does not manage ArchUnit.

## Risks / Trade-offs

- [The ArchUnit 1.5.1 engine might not be compatible with JUnit Platform 6.1.3] → Task 1 checks it with `./mvnw test`. If it fails, use a Jupiter `@Test` that calls `rule.check(classes)`, like `LayerRulesTest` does, without changing the specs.
- [Tolerant rules pass without checking anything until `CreateOrder` exists] → The strict rules are still exercised by the fixtures. The deferred task and the `TODO(create-order)` mark when to remove the tolerance.
- [Fixtures add deliberately "wrong" classes to test sources] → They are isolated by package and documented with a comment explaining why.

## Migration Plan

Not applicable. Only the test build and documentation change. Reverting the commit is enough to roll back.
