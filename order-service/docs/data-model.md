# order-service data model

The tables order-service owns. The source of truth is the [Flyway](../../docs/glossary.md#flyway "The tool that applies the migrations in order and remembers which ones were already applied.") [migrations](../../docs/glossary.md#migration "A file with SQL that changes the structure of the database, such as adding a table or a column.") in [`src/main/resources/db/migration`](../src/main/resources/db/migration); update this file in the same [PR](../../docs/glossary.md#pr "Pull request: a proposed change that is reviewed and checked before it enters main.") (pull request) as every new migration.

order-service owns its database (database per service). No other service reads these tables: other services ask through the API (Application Programming Interface) or events. That is why `item_id`, `user_product_id` and `seller_id` are plain values copied at purchase time, not foreign keys to another service.

Built from: `V1__create_orders.sql`, `V2__add_orders_buyer_created_at_index.sql`.

## Entity relationship

```mermaid
erDiagram
    orders ||--|{ order_lines : "has 1..N"

    orders {
        UUID id PK
        VARCHAR(100) buyer_id UK "with idempotency_key"
        VARCHAR(100) idempotency_key UK "with buyer_id"
        VARCHAR(64) request_fingerprint
        VARCHAR(100) seller_id
        VARCHAR(2) seller_country
        VARCHAR(2) market
        VARCHAR(3) currency
        VARCHAR(20) status
        NUMERIC(19_4) buyer_total_amount
        VARCHAR(3) buyer_total_currency
        NUMERIC(19_4) seller_total_amount
        VARCHAR(3) seller_total_currency
        BIGINT version
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
    }

    order_lines {
        UUID order_id PK, FK
        INTEGER line_number PK
        VARCHAR(100) item_id
        VARCHAR(100) user_product_id
        VARCHAR(500) title
        INTEGER quantity "CHECK > 0"
        NUMERIC(19_4) local_unit_amount
        VARCHAR(3) local_currency
        NUMERIC(19_4) reference_unit_amount
        VARCHAR(3) reference_currency
        VARCHAR(3) fx_from "nullable"
        VARCHAR(3) fx_to "nullable"
        NUMERIC(19_8) fx_rate "nullable"
        TIMESTAMPTZ fx_as_of "nullable"
        VARCHAR(100) fx_source "nullable"
        VARCHAR(20) warranty_type "nullable"
        INTEGER warranty_value "nullable"
        VARCHAR(10) warranty_unit "nullable"
    }
```

[Mermaid](../../docs/glossary.md#mermaid "A language to draw diagrams with text, so that Git shows what changed in them.") does not allow commas inside a type, so `NUMERIC(19_4)` stands for `NUMERIC(19, 4)`. `TIMESTAMPTZ` stands for `TIMESTAMP(6) WITH TIME ZONE`.

## Constraints

| Constraint | Table | Rule |
|---|---|---|
| `uk_orders_buyer_idempotency_key` | `orders` | `(buyer_id, idempotency_key)` is unique. Backs idempotent creation: a duplicate insert is answered from the stored order. |
| Primary key | `order_lines` | `(order_id, line_number)`, keeps the line order. |
| `ck_order_lines_fx_complete` | `order_lines` | The five `fx_*` columns are all null or all set. |
| `ck_order_lines_warranty_complete` | `order_lines` | The three `warranty_*` columns are all null or all set. |
| `quantity > 0` | `order_lines` | No empty lines. |

## Indexes

Besides those that PostgreSQL creates for the primary and unique keys:

| Index | Table | Columns | Use |
|---|---|---|---|
| `ix_orders_buyer_created_at` | `orders` | `(buyer_id, created_at, id)` | [List the orders of a buyer](use-cases/list-orders.md), newest first. `id` breaks the tie between orders of the same instant. `market` is not in it: it only filters among the orders of one buyer, which are few. |

## Database users

[db/roles.sql](../db/roles.sql) defines the permissions, the same in development, tests and production ([ADR 0006](../../docs/adr/0006-separate-database-users.md)).

| User | Role | Rows | Schema |
|---|---|---|---|
| `order_migrator` (Flyway) | Owner of the tables | Read and write | Create and change |
| `order_app` (the service) | `order_writer` | Read and write | None |
| Developers, in the cloud only | `order_reader` | Read | None |

In production, the job `order-service-migrations` runs the migrations before each deployment, and the service never does ([ADR 0008](../../docs/adr/0008-continuous-delivery-to-cloud-run.md)). Each migration must also work with the previous version of the service.

A new table gets these permissions by itself when a migration run by `order_migrator` creates it. Sequences do not: a migration that adds one must also grant its use to `order_writer`.

## Domain to columns

The [domain model](../../docs/glossary.md#domain-model "The classes that represent the business, such as an order and its lines, and the rules they follow.") (see [architecture.md](architecture.md#domain-model)) and the tables are not the same shape. `OrderEntityMapper` in `adapters/out/persistence` does the mapping.

| Domain | Columns |
|---|---|
| `Order.id` (`OrderId`) | `orders.id` |
| `Order.market` (`Market`: code + currency) | `orders.market`, `orders.currency` |
| `Order.buyerTotal()`, `sellerTotal()` (`Money`) | `buyer_total_amount` + `buyer_total_currency`, `seller_total_amount` + `seller_total_currency`. Stored for queries; recomputed from the lines on load. |
| `RequestFingerprint` (application, not domain) | `orders.request_fingerprint` |
| `OrderLine.unitPrice` (`PriceSnapshot`: local, reference, fx) | `local_unit_amount` + `local_currency`, `reference_unit_amount` + `reference_currency`, and `fx_*` |
| `PriceSnapshot.fx` (`Optional<ExchangeRate>`) | `fx_from`, `fx_to`, `fx_rate`, `fx_as_of`, `fx_source`, all null when empty |
| `OrderLine.warranty` (`Optional<Warranty>`) | `warranty_type`, `warranty_value`, `warranty_unit`, all null when empty |
| `Order.version` | `orders.version` ([optimistic locking](../../docs/glossary.md#optimistic-locking "Detecting that two people changed the same row at once, with a version number, instead of blocking it.")) |
