# order-service architecture

How order-service is built today. Update this file in the same [PR](../../docs/glossary.md#pr "Pull request: a proposed change that is reviewed and checked before it enters main.") (pull request) whenever layers, [ports](../../docs/glossary.md#port "An interface that says what the application needs, such as storing an order, without saying how."), [adapters](../../docs/glossary.md#adapter "The code that connects a port with something real, such as PostgreSQL or HTTP."), the [domain model](../../docs/glossary.md#domain-model "The classes that represent the business, such as an order and its lines, and the rules they follow.") or the runtime contract change.

Database tables and their mapping: [data-model.md](data-model.md). Use cases: [use-cases/](use-cases/).

Related decisions: [ADR 0001](../../docs/adr/0001-clean-architecture-layers.md) ([Clean Architecture](../../docs/glossary.md#clean-architecture "Organizing the code so that the business rules do not depend on the web, the database or a framework.") layers), [ADR 0002](../../docs/adr/0002-business-outcomes-as-sealed-results.md) (business outcomes as [sealed results](../../docs/glossary.md#sealed-result "A closed list of possible answers of a use case.")), [ADR 0003](../../docs/adr/0003-api-errors-as-problem-details.md) (API errors as [problem details](../../docs/glossary.md#problem-details "The standard format for errors in an HTTP API, defined in RFC 9457.")), [ADR 0004](../../docs/adr/0004-container-image-with-dockerfile.md) (container [image](../../docs/glossary.md#image "A package with the program and all it needs to run.") with a [Dockerfile](../../docs/glossary.md#dockerfile "The recipe to build an image.")), [ADR 0009](../../docs/adr/0009-commands-with-hibernate-queries-with-sql.md) (commands with Hibernate, queries with SQL).

## Context (C4 level 1)

Who talks to order-service and which other systems it depends on. The item and market catalogs are in-memory adapters for now; they stand for the systems that will own that data.

```mermaid
flowchart LR
    buyer(["Buyer<br/>(client app, X-Buyer-Id header)"])
    subgraph marketplace["Marketplace"]
        order["order-service<br/>Java 21, Spring Boot 4<br/>Creates, stores and reads orders"]
    end
    items["Item catalog<br/>(future service; in-memory today)"]
    markets["Market catalog<br/>(future service; in-memory today)"]

    buyer -- "POST /orders<br/>GET /orders<br/>GET /orders/{id}<br/>JSON over HTTP" --> order
    order -. "item conditions per market" .-> items
    order -. "market and currency" .-> markets
```

## Containers (C4 level 2)

The parts of order-service that run or store data on their own. In [C4](../../docs/glossary.md#c4 "A way to draw architecture in four levels of zoom: context, containers, components and code."), a "container" is not a Docker container: a database is one too.

```mermaid
flowchart LR
    buyer(["Buyer<br/>(client app)"])
    subgraph system["order-service"]
        api["API<br/>Java 21, Spring Boot 4<br/>Creates and reads orders"]
        job["Migration job<br/>same image as the API<br/>Applies the Flyway migrations and exits"]
        db[("Database orders<br/>PostgreSQL 18<br/>orders, order_lines")]
    end

    buyer -- "POST /orders<br/>GET /orders<br/>GET /orders/{id}<br/>JSON over HTTP" --> api
    api -- "reads and writes rows<br/>as order_app" --> db
    job -- "changes the schema<br/>as order_migrator" --> db
```

The job runs before each new version of the API. On a developer's machine there is no job: the API applies the [migrations](../../docs/glossary.md#migration "A file with SQL that changes the structure of the database, such as adding a table or a column.") when it starts, with the same two users. Where each part runs in production is in [Google Cloud](#google-cloud).

## Components (C4 level 3)

What is inside the API. The hexagonal layers. Arrows point in the direction of the dependency: adapters depend on the application, the application depends on the domain, and never the other way (enforced by [ArchUnit](../../docs/glossary.md#archunit "A library that tests the architecture, for example that the domain does not use Spring.") in `ArchitectureTest`).

### In and out

`in` and `out` say **who starts the call**, not whether data is read or written:

| Folder | Who calls whom | Examples |
|---|---|---|
| `adapters/in` | The outside calls the application | `OrderController`, `OrderQueryController` |
| `adapters/out` | The application calls the outside | `OrderPersistenceAdapter`, `JdbcOrderQueries`, `InMemoryItemCatalog` |

So a `GET` enters through `in` and reads the database through `out`, and a `POST` does the same to write.

Between them there are always interfaces, the ports. An adapter is the code on the other side:

| | Port | Adapter |
|---|---|---|
| What it is | An interface: what is needed | A class: how it is done |
| Where | `application` | `adapters` |
| In | `GetOrderUseCase`, implemented by `GetOrderService` | `OrderQueryController` calls it |
| Out | `OrderQueries`, called by `GetOrderService` | `JdbcOrderQueries` implements it |

### Diagrams

Creating an order, a command:

```mermaid
flowchart TB
    client(["HTTP client"])

    subgraph in["adapters/in/web"]
        controller["OrderController<br/>POST /orders"]
    end

    subgraph app["application/command"]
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
        persistence["persistence/command<br/>OrderPersistenceAdapter<br/>JPA entities + mapper"]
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

Reading orders, the queries:

```mermaid
flowchart TB
    client(["HTTP client"])

    subgraph in["adapters/in/web"]
        controller["OrderQueryController<br/>GET /orders<br/>GET /orders/{id}"]
    end

    subgraph app["application/query"]
        get["GetOrderService<br/>implements GetOrderUseCase<br/>returns sealed GetOrderResult"]
        list["ListOrdersService<br/>implements ListOrdersUseCase<br/>returns sealed ListOrdersResult"]
        port["OrderQueries<br/>port out"]
        model["OrderDetail, OrderSummary<br/>read models"]
    end

    subgraph out["adapters/out/persistence/query"]
        jdbc["JdbcOrderQueries<br/>SQL with JdbcClient"]
    end

    db[("PostgreSQL")]

    client --> controller
    controller -- "GetOrderUseCase" --> get
    controller -- "ListOrdersUseCase" --> list
    get --> port
    list --> port
    port -- "returns" --> model
    jdbc -. implements .-> port
    jdbc --> db
```

`config/OrderServiceConfiguration` is the only place that builds the services and hands them their ports, so the application layer never depends on Spring. `OrderErrorHandler`, next to the controllers, turns malformed requests into 400 problem details.

### Commands and queries

The code that changes orders is separate from the code that only reads them ([CQRS](../../docs/glossary.md#cqrs "Command Query Responsibility Segregation: the code that changes data (commands) is separate from the code that only reads it (queries).")). Both use the same database.

| | Commands | Queries |
|---|---|---|
| Packages | `application/command`, `adapters/out/persistence/command` | `application/query`, `adapters/out/persistence/query` |
| Go through the domain | Yes | No, only its identifiers. Each has its [read model](../../docs/glossary.md#read-model "A class with only the data that one query shows.") |
| Access to the database | Hibernate | SQL |
| Today | [Create an order](use-cases/create-order.md) | [Read an order](use-cases/get-order.md), [list the orders of a buyer](use-cases/list-orders.md) |

`ArchitectureTest` checks that they stay apart. Every query filters by buyer in its SQL, so an order of another buyer never leaves the database.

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

order-service runs as a container. The [Dockerfile](../Dockerfile) builds the image in two stages, and only the second one ships ([ADR 0004](../../docs/adr/0004-container-image-with-dockerfile.md)). [CI](../../docs/glossary.md#ci "Continuous Integration: automatic checks that say whether a change is correct.") builds the image and runs [smoke-test-image.sh](../scripts/smoke-test-image.sh) on every PR; it does not publish it. To build and test it locally, see the [README](../README.md#container-image).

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
| `SPRING_FLYWAY_ENABLED` | `true` | `false` skips the migrations. Startup still fails when the [schema](../../docs/glossary.md#schema "The structure of the database: its tables, columns and rules, without the data.") does not match the [JPA](../../docs/glossary.md#jpa "Java Persistence API: the standard way to store Java objects in tables.") entities (`ddl-auto=validate`) |

The `local` profile ([config/application-local.properties](../config/application-local.properties)) is for development only and is not packaged. `./mvnw spring-boot:run` activates it, and it starts Postgres from [compose.yaml](../compose.yaml). It connects with the same two [database users](data-model.md#database-users) as production and reads their passwords from `.env`. The container does not use it.

### Google Cloud

[infra/](../../infra/README.md) creates everything in this diagram. The private network is simplified here: [its own diagram](../../infra/README.md#network) shows the addresses and connections.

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

The numbers are the steps of a delivery, which [GitHub Actions](../../docs/glossary.md#github-actions "The machines of GitHub that run our checks and deliveries.") does as `github-deployer` after a merge to `main` ([ADR 0008](../../docs/adr/0008-continuous-delivery-to-cloud-run.md)). The service is private: [Cloud Run](../../docs/glossary.md#cloud-run "The service of Google that runs our image.") refuses callers without permission before the request reaches it. The service never migrates; the job does, with the same image and `SPRING_MAIN_WEB_APPLICATION_TYPE=none`.

The database has no public address, and from 00:00 until about 08:12 (Bogotá) it does not answer, so [readiness](../../docs/glossary.md#readiness "The health check that asks whether the service can take requests now.") is `DOWN` and no new instance can start ([ADR 0007](../../docs/adr/0007-cloud-sql-private-and-stopped-at-night.md)).

### Health and shutdown

| Endpoint | Depends on the database | Use |
|---|---|---|
| `/actuator/health` | Yes | Overall status |
| `/actuator/health/liveness` | No | Restart the instance when it is `DOWN` |
| `/actuator/health/readiness` | Yes | Send traffic only while it is `UP` |

Responses never include component details. [Liveness](../../docs/glossary.md#liveness "The health check that asks whether the program is blocked.") ignores the database on purpose: restarting the service does not fix a database outage.

On `SIGTERM` the service refuses new requests and gives the active ones 6 seconds to finish. Tomcat can wait up to 2 seconds more, so the process exits within the 10 seconds Cloud Run allows.
