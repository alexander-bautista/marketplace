# Tasks

## 1. Dependency and first rule (domain free of Spring)

- [x] 1.1 Create fixture `fixture.springindomain.domain` (uses `org.springframework.util.Assert`) and the "domain with Spring fails" case in `LayerRulesTest` — verify: `./mvnw test -Dtest=LayerRulesTest` **fails** because `LayerRules` does not exist
- [x] 1.2 Replace `archunit-junit` 0.8.3 with `archunit-junit5` 1.5.1 in `<scope>test</scope>` — verify: `./mvnw dependency:tree -Dscope=runtime` shows no `archunit`, and the full tree shows `archunit-junit5:1.5.1:test`
- [x] 1.3 Implement `LayerRules(basePackage)` with `domainIndependentOfFrameworks()` — verify: `LayerRulesTest` passes and the message names the fixture class and `org.springframework.util.Assert`

## 2. Remaining layer rules (test-first, one at a time)

- [x] 2.1 Fixture `jpaindomain` (`EntityManager` field) and its test — verify: `domainIndependentOfFrameworks()` fails and names the class
- [x] 2.2 Fixture `springinapplication`, its test red, then `applicationIndependentOfFrameworks()` — verify: the test passes
- [x] 2.3 Fixture `domaintoapplication`, its test red, then `domainDependsOnNothingOutward()` (application + adapters) — verify: the test passes and the message names both classes
- [x] 2.4 Fixture `applicationtoadapter`, its test red, then `applicationDoesNotDependOnAdapters()` — verify: the test passes and names both classes
- [x] 2.5 Fixture `valid` (pure domain, application→domain, adapters→application+domain+Spring) — verify: all 4 rules pass on it

## 3. Production test and empty rule

- [x] 3.1 Test "strict rule over a non-existent package fails" — verify: `AssertionError` containing "failed to check any classes"
- [x] 3.2 Create `ArchitectureTest` with `@AnalyzeClasses(packages = "com.marketplace.order", importOptions = DoNotIncludeTests)` and the 4 rules, each with `.allowEmptyShould(true)` and `// TODO(create-order): remove allowEmptyShould` — verify: the surefire report shows `ArchitectureTest` with 4 green tests, and no `archunit.properties` exists
- [x] 3.3 Confirm fixtures do not enter the Spring context — verify: `OrderServiceApplicationTests.contextLoads` stays green (requires Docker)

## 4. ADR

- [x] 4.1 Write `docs/adr/0001-clean-architecture-layers.md` (context, layering decision, how it is enforced, temporary tolerance and when it is removed) — verify: the link from `proposal.md` resolves and the paths it cites exist

## 5. Integration verification

- [x] 5.1 Smoke test: temporarily add `com.marketplace.order.domain.Probe` importing Spring — verify: `ArchitectureTest` fails naming `Probe`; then delete the class and confirm it returns to green
- [x] 5.2 Full `./mvnw verify` green and `openspec validate enforce-architecture-rules --strict` with no errors

## Workflow follow-up

- **Deferred, closed in the `CreateOrder` change:** remove `.allowEmptyShould(true)` and the `TODO(create-order)` from each rule in `ArchitectureTest`; verify it passes with real `domain` and `application` code.
- Archive this change once groups 1–5 are complete.
