# Tasks

## 1. Money and price value objects (domain)

- [x] 1.1 Write `MoneyTest` (normalization to currency fraction digits, `times`, `plus`, `plus` across currencies fails, too many decimals fails) — verify: `./mvnw test -Dtest=MoneyTest` **fails** because `Money` does not exist
- [x] 1.2 Implement `Money` — verify: `MoneyTest` passes
- [x] 1.3 `ExchangeRate` and `PriceSnapshot` with their invariants (rate > 0, fx currencies match, fx required only when currencies differ), test first — verify: their tests pass
- [x] 1.4 `Warranty`, `WarrantyType`, `WarrantyDuration` (value > 0), `DurationUnit`, test first — verify: tests pass and "12 MONTHS" is kept as declared

## 2. Order aggregate (domain)

- [x] 2.1 Identifiers (`OrderId`, `BuyerId`, `SellerId`, `ItemId`, `UserProductId`, `CountryCode`, `IdempotencyKey`) and `Market` — verify: tests for blank or malformed values pass
- [x] 2.2 `OrderLine` and `Order.create` in `CREATED` with `buyerTotal` and `sellerTotal`, test first with the spec example (2 x 41390 COP / 10.00 USD + 1 x 20600 COP / 5.00 USD) — verify: totals are 103380 COP and 25.00 USD
- [x] 2.3 Order invariants (at least one line, quantity > 0, unique item, line currency equals market currency, one reference currency), test first — verify: each violation is rejected

## 3. CreateOrder use case (application)

- [x] 3.1 Ports `ItemCatalog`/`ItemConditions`, `MarketCatalog`, `OrderRepository`, `RequestFingerprint`, plus `CreateOrderCommand` and the sealed `CreateOrderResult` — verify: compiles and `RequestFingerprint` test shows line order does not change the hash
- [x] 3.2 `CreateOrderServiceTest` with in-memory fakes for the happy path (`Created` with snapshot and seller country) — verify: **fails** first, then passes with `CreateOrderService`
- [x] 3.3 Market outcomes: `MarketNotSupported`, `CurrencyDoesNotMatchMarket`, `PA`/`EC` sharing USD — verify: tests pass and nothing is inserted on failure
- [x] 3.4 Item outcomes: `ItemsNotAvailable` (unknown item, item not offered in market, all missing items reported), and a catalog returning conditions of another market raises a technical exception — verify: tests pass
- [x] 3.5 `MultipleSellers` and `ReferenceCurrencyMismatch` — verify: tests pass
- [x] 3.6 Idempotency: `AlreadyCreated`, `IdempotencyKeyReused`, other buyer with the same key, and `insert == false` path re-reading the stored order — verify: tests pass

## 4. Persistence adapter

- [x] 4.1 `OrderPersistenceAdapterTest` (`@DataJpaTest` + Testcontainers) round-tripping an order with fx and warranty, and one without — verify: **fails** first
- [x] 4.2 `V1__create_orders.sql`, JPA entities, mapper, `OrderPersistenceAdapter`, `spring.jpa.hibernate.ddl-auto=validate` — verify: round-trip test passes and Hibernate validation accepts the schema
- [x] 4.3 Unique `(buyer_id, idempotency_key)`: second insert returns `false`; concurrent inserts from two threads leave one row — verify: tests pass

## 5. In-memory catalog and markets

- [x] 5.1 `InMemoryMarketCatalog` (CO/COP, BR/BRL, AR/ARS, PA/USD, EC/USD) and `InMemoryItemCatalog` seed data covering every spec scenario (two sellers, CN and CO; item in CO and PA; item without warranty; item with EUR reference) — verify: adapter tests pass

## 6. Web adapter and wiring

- [x] 6.1 `OrderControllerTest` (`@WebMvcTest`, stub use case) for 400 cases: missing `X-Buyer-Id`, no lines, quantity 0, repeated item, unknown currency — verify: **fails** first, then passes with `OrderController` and DTO validation
- [x] 6.2 Result mapping with an exhaustive `switch` and `ProblemDetail` bodies: 201, 200, 409, 422 per outcome — verify: one test per result passes
- [x] 6.3 `OrderServiceConfiguration` wiring `CreateOrderService`, `Clock` and id generation — verify: `OrderServiceApplicationTests.contextLoads` passes

## 7. Architecture and documentation

- [x] 7.1 Remove `.allowEmptyShould(true)` and the `TODO(create-order)` comments from `ArchitectureTest` — verify: `ArchitectureTest` passes with the real `domain`, `application` and `adapters` classes
- [x] 7.2 Add the sealed-results convention (ADR 0002) to the `context` of `openspec/config.yaml` — verify: `openspec instructions proposal --change create-order --json` shows it in `context`
- [x] 7.3 Review `docs/adr/0002-business-outcomes-as-sealed-results.md` against the implemented `CreateOrderResult` — verify: the ADR example compiles conceptually with the real type names

## 8. Integration verification

- [x] 8.1 `CreateOrderEndToEndTest` (`@SpringBootTest` + Testcontainers) covering every scenario in `specs/order-creation/spec.md` over HTTP, including two concurrent requests with the same key — verify: all pass
- [x] 8.2 Full `./mvnw clean verify` green and `openspec validate create-order --strict` with no errors

## Workflow follow-up

- Archive the change (syncing `order-creation` and the `architecture-conformance` delta) once groups 1–8 are complete.
- Open a pull request from `feat/create-order` to `main`.
