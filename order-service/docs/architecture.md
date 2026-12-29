# order-service architecture

How order-service is built today. Update this file in the same PR (pull request) whenever layers, ports, adapters, the domain model or the runtime contract change.

Database tables and their mapping: [data-model.md](data-model.md). Use cases: [use-cases/](use-cases/).

Related decisions: [ADR 0001](../../docs/adr/0001-clean-architecture-layers.md) (Clean Architecture layers), [ADR 0002](../../docs/adr/0002-business-outcomes-as-sealed-results.md) (business outcomes as sealed results), [ADR 0003](../../docs/adr/0003-api-errors-as-problem-details.md) (API errors as problem details), [ADR 0004](../../docs/adr/0004-container-image-with-dockerfile.md) (container image with a Dockerfile).

## Context (C4 level 1)

Who talks to order-service and which other systems it depends on. The item and market catalogs are in-memory adapters for now; they stand for the systems that will own that data.

```mermaid
flowchart LR
    buyer(["Buyer<br/>(client app, X-Buyer-Id header)"])
    subgraph marketplace["Marketplace"]
        order["order-service<br/>Java 21, Spring Boot 4<br/>Creates and stores orders"]
    end
    items["Item catalog<br/>(future service; in-memory today)"]
    markets["Market catalog<br/>(future service; in-memory today)"]

    buyer -- "POST /orders<br/>JSON over HTTP" --> order
    order -. "item conditions per market" .-> items
    order -. "market and currency" .-> markets
```

## Containers (C4 level 2)

The parts of order-service that run or store data on their own. In C4, a "container" is not a Docker container: a database is one too.

```mermaid
flowchart LR
    buyer(["Buyer<br/>(client app)"])
    subgraph system["order-service"]
        api["API<br/>Java 21, Spring Boot 4<br/>Creates orders"]
        job["Migration job<br/>same image as the API<br/>Applies the Flyway migrations and exits"]
        db[("Database orders<br/>PostgreSQL 18<br/>orders, order_lines")]
    end

    buyer -- "POST /orders<br/>JSON over HTTP" --> api
    api -- "reads and writes rows<br/>as order_app, JPA (Java Persistence API)" --> db
    job -- "changes the schema<br/>as order_migrator" --> db
```

The job runs before each new version of the API. On a developer's machine there is no job: the API applies the migrations when it starts, with the same two users. Where each part runs in production is in [Google Cloud](#google-cloud).

## Components (C4 level 3)

What is inside the API. The hexagonal layers. Arrows point in the direction of the dependency: adapters depend on the application, the application depends on the domain, and never the other way (enforced by ArchUnit in `ArchitectureTest`).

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

## Runtime

order-service runs as a container. The [Dockerfile](../Dockerfile) builds the image in two stages, and only the second one ships ([ADR 0004](../../docs/adr/0004-container-image-with-dockerfile.md)). CI builds the image and runs [smoke-test-image.sh](../scripts/smoke-test-image.sh) on every PR; it does not publish it. To build and test it locally, see the [README](../README.md#container-image).

```mermaid
flowchart LR
    source["pom.xml, src/"]
    subgraph build["Build stage (JDK 21)"]
        direction TB
        deps["Download dependencies"] --> package["Package the jar<br/>(tests run in CI, not here)"] --> extract["Extract the jar into layers"]
    end
    subgraph runtime["Runtime stage (JRE 21), the shipped image"]
        direction TB
        layers["/app: dependencies, loader,<br/>application classes"] --> jvm["JVM as PID 1<br/>user 10001"]
    end
    source --> deps
    extract -- "copy layers only" --> layers
```

### Configuration

All configuration comes from outside the image, through environment variables:

| Variable | Default | Effect |
|---|---|---|
| `PORT` | `8080` | HTTP port |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | none | Database connection. Without the URL, startup fails |
| `SPRING_FLYWAY_USER`, `SPRING_FLYWAY_PASSWORD` | the datasource user | User for the migrations on startup |
| `SPRING_FLYWAY_ENABLED` | `true` | `false` skips the migrations. Startup still fails when the schema does not match the JPA entities (`ddl-auto=validate`) |

The `local` profile ([config/application-local.properties](../config/application-local.properties)) is for development only and is not packaged. `./mvnw spring-boot:run` activates it, and it starts Postgres from [compose.yaml](../compose.yaml). It connects with the same two [database users](data-model.md#database-users) as production and reads their passwords from `.env`. The container does not use it.

### Google Cloud

[infra/](../../infra/README.md) creates everything in this diagram.

```mermaid
flowchart LR
    github["GitHub Actions<br/>(main only)"] -- "1. uploads the image" --> registry["Artifact Registry<br/>marketplace"]
    subgraph vpc["Private network: marketplace"]
        run["Cloud Run: order-service<br/>0 to 2 instances<br/>runs as order-service-runtime"]
        job["Cloud Run job: order-service-migrations<br/>runs as order-service-migrator"]
        db[("Cloud SQL: PostgreSQL 18<br/>database orders")]
    end
    developer["Developer"] -- "HTTPS, with a<br/>Google account" --> run
    github -- "2. starts it if stopped" --> scheduler
    github -- "3. migrates" --> job
    github -- "4. deploys" --> run
    registry --> run
    registry --> job
    appSecret["Secret Manager<br/>order-app-db-password"] --> run
    migratorSecret["Secret Manager<br/>order-migrator-db-password"] --> job
    run -- "user order_app,<br/>encrypted" --> db
    job -- "user order_migrator,<br/>encrypted" --> db
    scheduler["Cloud Scheduler"] -- "stops at 00:00,<br/>starts at 08:00" --> db
```

The numbers are the steps of a delivery, which GitHub Actions does as `github-deployer` after a merge to `main` ([ADR 0008](../../docs/adr/0008-continuous-delivery-to-cloud-run.md)). The service is private: Cloud Run refuses callers without permission before the request reaches it. The service never migrates; the job does, with the same image and `SPRING_MAIN_WEB_APPLICATION_TYPE=none`.

The database has no public address, and from 00:00 until about 08:12 (Bogotá) it does not answer, so readiness is `DOWN` and no new instance can start ([ADR 0007](../../docs/adr/0007-cloud-sql-private-and-stopped-at-night.md)).

### Health and shutdown

| Endpoint | Depends on the database | Use |
|---|---|---|
| `/actuator/health` | Yes | Overall status |
| `/actuator/health/liveness` | No | Restart the instance when it is `DOWN` |
| `/actuator/health/readiness` | Yes | Send traffic only while it is `UP` |

Responses never include component details. Liveness ignores the database on purpose: restarting the service does not fix a database outage.

On `SIGTERM` the service refuses new requests and gives the active ones 6 seconds to finish. Tomcat can wait up to 2 seconds more, so the process exits within the 10 seconds Cloud Run allows.
