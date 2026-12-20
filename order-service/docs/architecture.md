# order-service architecture

How order-service is built today. Update this file in the same PR (pull request) whenever layers, ports, adapters or the domain model change.

Database tables and their mapping: [data-model.md](data-model.md). Use cases: [use-cases/](use-cases/).

Related decisions: [ADR 0001](../../docs/adr/0001-clean-architecture-layers.md) (Clean Architecture layers), [ADR 0002](../../docs/adr/0002-business-outcomes-as-sealed-results.md) (business outcomes as sealed results), [ADR 0003](../../docs/adr/0003-api-errors-as-problem-details.md) (API errors as problem details).

## Context (C4 level 1)

Who talks to order-service and what it depends on. The item and market catalogs are in-memory adapters for now; they stand for the systems that will own that data.

```mermaid
flowchart LR
    buyer(["Buyer<br/>(client app, X-Buyer-Id header)"])
    subgraph marketplace["Marketplace"]
        order["order-service<br/>Java 21, Spring Boot 4<br/>Creates and stores orders"]
    end
    db[("PostgreSQL<br/>orders, order_lines<br/>Flyway migrations")]
    items["Item catalog<br/>(future service; in-memory today)"]
    markets["Market catalog<br/>(future service; in-memory today)"]

    buyer -- "POST /orders<br/>JSON over HTTP" --> order
    order -- "JPA (Java Persistence API)" --> db
    order -. "item conditions per market" .-> items
    order -. "market and currency" .-> markets
```

## Components (C4 level 3)

The hexagonal layers. Arrows point in the direction of the dependency: adapters depend on the application, the application depends on the domain, and never the other way (enforced by ArchUnit in `ArchitectureTest`).

```mermaid
flowchart TB
    client(["HTTP client"])

    subgraph in["adapters/in/web"]
        controller["OrderController<br/>POST /orders"]
    end

    subgraph app["application"]
        service["CreateOrderService<br/>implements CreateOrderUseCase<br/>returns sealed CreateOrderResult"]
        subgraph ports["ports out"]
            direction LR
            itemPort["ItemCatalog"]
            marketPort["MarketCatalog"]
            repoPort["OrderRepository"]
        end
    end

    subgraph domain["domain"]
        order["Order, OrderLine, value objects"]
    end

    subgraph out["adapters/out"]
        direction LR
        itemAdapter["InMemoryItemCatalog"]
        marketAdapter["InMemoryMarketCatalog"]
        persistence["OrderPersistenceAdapter<br/>JPA entities + mapper"]
    end

    db[("PostgreSQL")]

    client --> controller
    controller -- "CreateOrderUseCase" --> service
    service --> ports
    service --> order
    itemAdapter -. implements .-> itemPort
    marketAdapter -. implements .-> marketPort
    persistence -. implements .-> repoPort
    persistence --> db
```

`config/OrderServiceConfiguration` is the only place that builds `CreateOrderService` and hands it its ports, so the application layer never depends on Spring. `OrderErrorHandler`, next to the controller, turns malformed requests into 400 problem details.

## Domain model

`Order` is the aggregate root. Everything else is an immutable record. Totals are always computed from the lines: the buyer total in the market currency and the seller total in the lines' reference currency.

```mermaid
classDiagram
    direction LR
    class Order {
        OrderId id
        BuyerId buyerId
        Market market
        IdempotencyKey idempotencyKey
        SellerId sellerId
        CountryCode sellerCountry
        OrderStatus status
        long version
        Instant createdAt
        Instant updatedAt
        Money buyerTotal()
        Money sellerTotal()
        create(...)$ Order
        restore(...)$ Order
    }
    class OrderLine {
        ItemId itemId
        UserProductId userProductId
        String title
        int quantity
        Money localTotal()
        Money referenceTotal()
    }
    class PriceSnapshot {
        Money local
        Money reference
    }
    class Money {
        BigDecimal amount
        Currency currency
        plus(Money) Money
        times(int) Money
    }
    class ExchangeRate {
        Currency from
        Currency to
        BigDecimal rate
        Instant asOf
        String source
    }
    class Market {
        CountryCode code
        Currency currency
    }
    class Warranty {
        WarrantyType type
        WarrantyDuration duration
    }
    class OrderStatus {
        <<enumeration>>
        CREATED
    }
    class WarrantyType {
        <<enumeration>>
        SELLER
        FACTORY
    }

    Order "1" *-- "1..*" OrderLine : lines
    Order --> Market
    Order --> OrderStatus
    OrderLine *-- PriceSnapshot : unitPrice
    OrderLine o-- "0..1" Warranty
    PriceSnapshot *-- "2" Money
    PriceSnapshot o-- "0..1" ExchangeRate : fx
    Warranty --> WarrantyType
```

Invariants checked by `Order`: at least one line, no item repeated, every line priced in the market currency, and one reference currency for all lines. `PriceSnapshot` requires an exchange rate when the local and reference currencies differ.
