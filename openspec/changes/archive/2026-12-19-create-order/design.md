# Design

## Context

See `proposal.md` (Why) and `specs/order-creation/spec.md` (requirements).

- `order-service` has no `domain`, `application` or `adapters` code yet; `ArchitectureTest` (ADR 0001) already guards the layers and its rules tolerate empty layers until this change.
- Flyway is on the classpath with an empty `db/migration`. Tests run Postgres and Redis through Testcontainers (`TestcontainersConfiguration`).
- There is no catalog, pricing, buyer or authentication service. Item conditions per market and the list of markets must come from ports with in-memory adapters.
- Domain model agreed during exploration:
  - **User product**: global product definition (photos, technical sheet). Changing an attribute (110V vs 220V) makes another user product.
  - **Item**: what a seller publishes: a user product plus commercial conditions (price, promotion, warranty). The same `itemId` is used in every market; conditions differ per market, so an item is looked up by `(itemId, market)`.
  - **Pricing**: the seller sets a reference price (for example 10 USD). The pricing context derives the local price per market with an exchange rate and refreshes it several times a day. The order copies the result and never converts.
  - **Buyer**: global. Market and currency belong to each purchase, not to the buyer.

## Goals / Non-Goals

**Goals:**
- A domain model for orders and money that later changes (payment, shipping, cancellation, multi-seller) extend without reshaping.
- Every business outcome of `CreateOrder` visible in its signature (ADR 0002).
- Idempotency that holds under concurrent retries, enforced by the database.

**Non-Goals:**
- Reading orders (`GET /orders/{id}`); the 201 response carries the created order and no `Location` header until that endpoint exists.
- Authorization of the buyer per market, rate limiting, auditing.

## Decisions

### D1. Package layout

```
com.marketplace.order
  domain/                      pure Java (ADR 0001)
    Order, OrderId, OrderLine, OrderStatus
    BuyerId, SellerId, ItemId, UserProductId, CountryCode, IdempotencyKey
    Money, ExchangeRate, PriceSnapshot, Warranty, WarrantyType, WarrantyDuration, DurationUnit
    Market
  application/                 pure Java
    CreateOrderUseCase (inbound port), CreateOrderCommand, CreateOrderResult
    CreateOrderService (implementation)
    port/ ItemCatalog, ItemConditions, MarketCatalog, OrderRepository
  adapters/
    in/web/                    OrderController, request/response DTOs
    out/persistence/           JPA entities, Spring Data repository, OrderPersistenceAdapter
    out/catalog/               InMemoryItemCatalog (seed data)
    out/market/                InMemoryMarketCatalog (seed data)
  config/                      OrderServiceConfiguration: wires CreateOrderService as a bean
```

`application` has no Spring annotations; `config` creates the beans. `config` is outside the guarded layers, like `OrderServiceApplication`.

### D2. Money and prices

- `Money(BigDecimal amount, java.util.Currency currency)`. The constructor normalizes the amount to the currency's default fraction digits with `RoundingMode.UNNECESSARY`, so equal amounts are equal records and an amount with too many decimals fails fast. No `double` anywhere.
- Operations: `times(int quantity)`, `plus(Money)` (fails on different currencies), `zero(Currency)`. No conversion method on `Money`.
- `ExchangeRate(Currency from, Currency to, BigDecimal rate, Instant asOf, String source)`, rate > 0 with at most 8 decimals, so rates below one keep their precision (COP->USD 0.000242). A rate with more decimals is rejected, never rounded, so the stored value is the one received. Trailing zeros are dropped down to 2 decimals (4139 reads `4139.00`). Only stored, never applied by the order.
- `PriceSnapshot(Money local, Money reference, ExchangeRate fx)`. Invariants: when `fx` is present, `fx.from == reference.currency` and `fx.to == local.currency`; `fx` is required when the two currencies differ and may be absent when they are equal (for example `PA`, USD to USD).
- `Warranty(WarrantyType type, WarrantyDuration duration)` with `WarrantyType { SELLER, FACTORY }` and `WarrantyDuration(int value, DurationUnit unit)`, `value > 0`, `DurationUnit { DAYS, MONTHS, YEARS }`. Kept as declared ("12 months" is not converted to days).

*Rejected:* exchange rate inside `Money` (breaks equality and addition); amounts in `long` minor units (currencies differ in fraction digits and two currencies coexist in one order).

### D3. Order aggregate

- `Order.create(OrderId, BuyerId, Market, IdempotencyKey, List<OrderLine>, SellerId, CountryCode sellerCountry, Instant now)` returns an order in `CREATED` with `buyerTotal` and `sellerTotal` computed from the lines.
- An order belongs to exactly one market and one seller. The seller's country is where the seller is located and may differ from the market (a seller in `CN` publishing in `CO`). The ship-from location (for example, a fulfillment center in `MX` stocked by a seller in `CN`) is a different concept, left to the shipping use case.
- Invariants checked in the domain (programming-error guards, ADR 0002): at least one line, quantity > 0, unique item per order, every line's local currency equals the market currency, one reference currency across lines.
- The use case also checks that every `ItemConditions.market` returned by `ItemCatalog` equals the order's market. A mismatch means a faulty catalog adapter, not a business outcome, so it raises a technical exception (5xx) instead of a `CreateOrderResult`.
- `OrderStatus` contains only `CREATED`. Later states are added with their transitions.
- `version` (optimistic locking) and `createdAt` / `updatedAt` live on the aggregate; `version` is managed by JPA in the adapter and mapped back.
- `OrderLine(ItemId, UserProductId, String title, int quantity, PriceSnapshot unitPrice, Optional<Warranty> warranty)`.

### D4. Ports

```java
interface ItemCatalog { Optional<ItemConditions> find(ItemId itemId, CountryCode market); }
record ItemConditions(ItemId itemId, CountryCode market, UserProductId userProductId,
                      SellerId sellerId, CountryCode sellerCountry, String title,
                      PriceSnapshot price, Optional<Warranty> warranty) {}

interface MarketCatalog { Optional<Market> find(CountryCode code); }   // Market(code, currency)

interface OrderRepository {
    Optional<StoredOrder> findByIdempotencyKey(BuyerId buyerId, IdempotencyKey key);
    boolean insert(Order order, RequestFingerprint fingerprint);  // false: key already used
}
```

- `ItemCatalog.find` returns empty both when the item does not exist and when it is not offered in the market: for the buyer it is the same outcome (`ItemNotAvailable`).
- Seed data: markets `CO/COP`, `BR/BRL`, `AR/ARS`, `PA/USD`, `EC/USD`; a few items from two sellers (one in `CN`, one in `CO`), one item offered in `CO` and `PA`, one without warranty, one with reference currency EUR, so every scenario can be exercised end to end.

### D5. CreateOrder flow and results

```
CreateOrderResult (sealed)
  Created(Order)                                   -> 201
  AlreadyCreated(Order)                            -> 200
  IdempotencyKeyReused(IdempotencyKey)             -> 409
  MarketNotSupported(CountryCode)                  -> 422
  CurrencyDoesNotMatchMarket(CountryCode, Currency expected, Currency requested) -> 422
  ItemsNotAvailable(List<ItemId>, CountryCode)     -> 422
  MultipleSellers(Set<SellerId>)                   -> 422
  ReferenceCurrencyMismatch(Set<Currency>)         -> 422
```

1. Look up `(buyerId, key)`. If found: same fingerprint -> `AlreadyCreated`; otherwise -> `IdempotencyKeyReused`. Checked first so a retry is answered even if the catalog changed since.
2. Market: unknown -> `MarketNotSupported`; currency differs -> `CurrencyDoesNotMatchMarket`.
3. Items: every `(itemId, market)` looked up; all missing ones reported together in `ItemsNotAvailable`.
4. Sellers: more than one -> `MultipleSellers`. Reference currencies: more than one -> `ReferenceCurrencyMismatch`.
5. Build `Order` and `insert`. If `insert` returns false (a concurrent request won the unique constraint), re-read and answer as in step 1.

Nothing is written before step 5, so non-success results never leave partial state.

### D6. Idempotency

- Unique constraint on `(buyer_id, idempotency_key)` in `orders`. The persistence adapter translates only that constraint violation into `insert == false`; anything else propagates as a technical failure.
- `RequestFingerprint`: SHA-256 of the canonical request (market, currency, lines sorted by item id). Stored with the order to tell a retry from a reused key.
- Keys are not expired in this change.

### D7. Persistence

- `V1__create_orders.sql`: `orders` (one row per order, totals and seller data denormalized, `version`, timestamps, fingerprint, unique `(buyer_id, idempotency_key)`) and `order_lines` (`order_id`, `line_number`, snapshot columns; nullable `fx_*` and `warranty_*` columns).
- Naming: tables are plural because they hold many records (`orders`, `order_lines`). A field holding one value is singular (`currency`, `seller_country`, `fx_rate`, `sellerId`). A field holding a collection is plural (`lines`, `itemIds`). The lines of an order live in their own table, `order_lines`, rather than in an array or `JSONB` column of `orders`, so each line has typed, constrained columns.
- Amount columns are `NUMERIC(19,4)`, `fx_rate` is `NUMERIC(19,8)`, currency columns `VARCHAR(3)`, country columns `VARCHAR(2)`, timestamps `TIMESTAMPTZ`. `VARCHAR` rather than `CHAR` so Hibernate's `validate` maps them to `String` without custom column definitions. Check constraints keep the optional fx and warranty column groups all-or-nothing.
- JPA entities and a mapper live only in `adapters/out/persistence`. `spring.jpa.hibernate.ddl-auto=validate` so the schema comes only from Flyway.
- Order and lines are saved in one transaction (cascade from the order entity), with `@Transactional` on the adapter.

### D8. Web adapter

- `POST /orders`, header `X-Buyer-Id` required, body `{ market, currency, idempotencyKey, lines: [{ itemId, quantity }] }`.
- Shape validation with Bean Validation plus a mapping step (ISO currency via `Currency.getInstance`, uppercase two-letter market, unique items) -> 400 before the use case is called.
- Results mapped with an exhaustive `switch`; errors returned as RFC 9457 `ProblemDetail` with a stable `code` and the outcome's data (item ids, market, currencies, sellers), as fixed by [ADR 0003](../../../../docs/adr/0003-api-errors-as-problem-details.md). Every 400, including a missing header or an unreadable body, carries `code` `INVALID_REQUEST`.
- Response for `Created` and `AlreadyCreated`: order id, status, market, currency, seller id and country, both totals and the lines with their snapshots.
- Amounts and rates are JSON strings in one format only, digits with an optional decimal part (`41390.00`, `4139.00`), written by `DecimalText`: no currency symbols (`$`, `€`), thousands separators, signs or scientific notation. The currency always travels in its own field.

### D9. Tests

| Level | Tool | Covers |
|---|---|---|
| Domain | plain JUnit | `Money`, `PriceSnapshot`, `Warranty*`, `Order` invariants and totals |
| Application | JUnit with in-memory fakes of the ports | every `CreateOrderResult`, flow order, concurrent insert path |
| Persistence | `@DataJpaTest` + Testcontainers Postgres | mapping round trip, unique constraint -> `insert == false`, Flyway + `validate` |
| Web | `@WebMvcTest` with a stub use case | 400 cases, status and body per result |
| End to end | `@SpringBootTest` + Testcontainers | the spec scenarios over HTTP, including concurrent retries |

No database mocks; the use case is stubbed only in the web slice test.

## Risks / Trade-offs

- [`X-Buyer-Id` lets any caller act as any buyer] -> Acceptable until authentication; documented in the proposal. Only the web adapter changes when a token replaces the header.
- [Rates keep at most 8 decimals] -> Covers reference-to-local rates in both directions (USD->COP 4139.00, COP->USD 0.000242). A rate with more decimals is rejected rather than rounded; the pricing context must send rates within that precision.
- [The order takes the price current at creation, which may differ from what the buyer saw] -> Accepted for now; a quote with expiry is a later change.
- [`java.util.Currency` gives COP 2 fraction digits while COP is used without cents] -> Amounts are stored as the catalog sends them; display rounding is a presentation concern.
- [Idempotency keys never expire] -> Table growth is negligible at this stage; expiry can be added with a cleanup job.
- [In-memory catalog data can drift from the real catalog contract] -> `ItemConditions` is the contract the future HTTP adapter must fill; keep it minimal.

## Migration Plan

New tables only (Flyway `V1`). No existing data. Rollback: revert the change; drop `orders` and `order_lines` if the migration was applied to a shared database.

## Open Questions

- **Login is required to remove `X-Buyer-Id`.** The header is hard-coded in the web adapter as the buyer's identity. A login (authentication) change must replace it with the buyer id taken from a verified token before the API is exposed outside development.

- When two markets share a currency the market already disambiguates; when should the buyer's authorized markets be enforced, and from which service? (Future change.)
