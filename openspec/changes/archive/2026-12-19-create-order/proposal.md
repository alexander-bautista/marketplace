# Proposal

## Why

`order-service` has no domain yet: it cannot record a purchase. Creating an order is the first use case of the marketplace and the first one to cross every Clean Architecture layer (domain, application, web and persistence adapters). It also fixes the core money and snapshot model that later changes (payment, shipping, cancellation) will build on, in a multi-country marketplace where a global buyer buys in a specific market and prices are already converted by the pricing context.

## What Changes

- New `POST /orders` endpoint. The buyer is identified by the `X-Buyer-Id` header (temporary, until authentication exists). The body carries the `market` (country where the purchase happens), its `currency`, an `idempotencyKey` and the lines `{ itemId, quantity }`. The request never carries amounts.
- New `Order` aggregate in status `CREATED`, with one seller, the market and currency of the purchase, and lines that snapshot the item's commercial conditions in that market: `userProductId`, title, price (local amount, reference amount and the exchange rate used by the pricing context) and optional warranty (type and duration).
- Totals are computed by the service: `buyerTotal` in the market currency and `sellerTotal` in the reference currency. The order never converts currencies itself.
- The seller's country is recorded on the order.
- Idempotent creation per buyer and key.
- Business outcomes of the use case are modeled as sealed results and mapped to HTTP statuses (see ADR 0002).
- Item and market data come through ports with in-memory adapters until the catalog service exists.
- First Flyway migration and JPA persistence for orders.
- `ArchitectureTest` no longer tolerates empty layers: the deferred task from `enforce-architecture-rules` is closed.

## Capabilities

### New Capabilities
- `order-creation`: creating an order for a buyer in a market from items offered there, with snapshot of commercial conditions, computed totals and idempotency.

### Modified Capabilities
- `architecture-conformance`: the temporary tolerance for empty layers is removed; every layer rule must now check real code.

## Impact

- `order-service/src/main/java/com/marketplace/order/domain/`: new aggregate and value objects.
- `order-service/src/main/java/com/marketplace/order/application/`: use case, result types and ports.
- `order-service/src/main/java/com/marketplace/order/adapters/`: web controller, JPA persistence, in-memory catalog and market adapters.
- `order-service/src/main/resources/db/migration/`: first migration.
- `order-service/src/test/java/com/marketplace/order/architecture/ArchitectureTest.java`: `allowEmptyShould` removed.
- `docs/adr/0002-business-outcomes-as-sealed-results.md`: new ADR.
- `docs/adr/0003-api-errors-as-problem-details.md`: new ADR.
- `openspec/config.yaml`: one line recording the sealed-results convention.
- New public API: `POST /orders`.

## Out of scope

- Buyer authorized markets (future result `BuyerNotAuthorizedInMarket`) and real authentication.
- Multi-seller carts split into several orders grouped by a `packId`.
- Shipping address, shipping cost, payment reference and installments, discounts.
- Ship-from location (for example, a fulfillment center in another country than the seller's): a separate use case.
- States after `CREATED` (`PAID`, `SHIPPED`, `DELIVERED`, `CANCELLED`, `REFUNDED`) and their transitions.
- Price quotes with expiry: the order takes the item's price current at creation time.
- The real catalog, pricing and user-product services.
- Reading or listing orders.

ADRs: [0001 Clean Architecture layers](../../../../docs/adr/0001-clean-architecture-layers.md), [0002 Business outcomes as sealed results](../../../../docs/adr/0002-business-outcomes-as-sealed-results.md), [0003 API errors as Problem Details](../../../../docs/adr/0003-api-errors-as-problem-details.md)
