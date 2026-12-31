# Design

## Context

See `proposal.md` (Why) and `specs/` (requirements).

- Everything the two queries show is already stored in `orders` and `order_lines`.
- The service reads and writes with Hibernate, through `OrderRepository`. No document says why it was chosen.
- Loading an `Order` checks its invariants again and recomputes its totals (`Order.restore`).
- The primary key serves the detail. No index serves "orders of a buyer by date": the unique key on `(buyer_id, idempotency_key)` finds the buyer, but does not sort.

## Goals / Non-Goals

**Goals:**
- A way to read that can grow, with data the aggregate does not have, without changing the aggregate.
- An order of another buyer never leaves the database, so a later mistake in the code cannot show it.
- A list whose cost depends on the size of the page, not on the number of orders of the buyer.

**Non-Goals:**
- Another database, a copy of the tables, or events to feed the queries. Both sides use the same tables.
- Caching.

## Decisions

### D1. Commands use Hibernate, queries use SQL

Commands go through the domain and are stored with Hibernate, as today. Queries read with SQL, through Spring's `JdbcClient`, into read models made for each screen. This is CQRS (Command Query Responsibility Segregation) in its simplest form.

Why:
- **A list only shows data.** Rebuilding `Order` for each row would check today's rules on old orders: one that does not meet a rule added later would break the whole list.
- **The detail will show more than the aggregate has**, such as photos and delivery. Those fields do not belong in `Order`.
- **The SQL is visible.** The two tables have 34 columns and the list needs 7 and a count, or 12 with the lines. Each statement is written on purpose, with no hidden queries.

Hibernate stays for commands: it stores the order with its lines and manages `version`, which later changes of state will need.

The reason is not a measured gain in speed. For pages of 20 orders the difference is probably small.

*Rejected:*
- **Hibernate for both.** Two queries per page and full entities, and the aggregate would have to follow the screens.
- **Hibernate for the detail only.** Its mapping exists today, but the detail is the read model that will change first.
- **jOOQ.** It checks the SQL at compile time, but adds code generation to the build for two queries. Worth another look when filters can be combined in many ways.

### D2. Package layout

```
com.marketplace.order
  domain/                       used by commands; queries use only OrderId, BuyerId and CountryCode
  application/
    command/                    the existing classes, moved
      port/                     OrderRepository, StoredOrder, ItemCatalog, ItemConditions, MarketCatalog
    query/                      new
      GetOrderUseCase, GetOrderService, GetOrderResult, OrderDetail
      ListOrdersUseCase, ListOrdersService, ListOrdersQuery, ListOrdersResult, OrderSummary
      Period, OrderPosition
      port/                     OrderQueries
  adapters/
    in/web/                     OrderController (POST), OrderQueryController (GET)
    out/persistence/
      command/                  the existing JPA classes, moved
      query/                    JdbcOrderQueries
```

- A query keeps its use case. It does not go through the domain, but the default period is a decision of the application, not of the web or the SQL.
- `in/web` stays flat: both controllers share the error handling and the format of amounts.
- `command` and `query` go below each layer, so the current layer rules cover them without changes. New rules keep them apart.

### D3. The buyer is part of every query

`OrderQueries` has no method without a buyer:

```java
public interface OrderQueries {
    Optional<OrderDetail> findOrder(OrderId orderId, BuyerId buyerId);
    List<OrderSummary> findOrders(BuyerId buyerId, Period period, Optional<CountryCode> market,
            Optional<OrderPosition> after, int maxOrders, boolean withLines);
}
```

The SQL always has `buyer_id = :buyerId`. For the service, an order of another buyer and one that does not exist are the same, so they cannot be told apart by accident.

*Rejected:* load the order and compare its buyer in the use case. It allows a log that tells the cases apart, but the data has already left the database, and each new query would have to remember the check. A `403` would confirm that the id exists.

### D4. Results

```java
public sealed interface GetOrderResult {
    record Found(OrderDetail order) implements GetOrderResult {}
    record NotFound(OrderId orderId) implements GetOrderResult {}
}

public sealed interface ListOrdersResult {
    record Listed(List<OrderSummary> orders, Period period, Optional<OrderPosition> next) implements ListOrdersResult {}
    record InvalidPeriod(Instant from, Instant to) implements ListOrdersResult {}
}
```

- `NotFound` is `404` with code `ORDER_NOT_FOUND`. ADR 0003 has no row for `404`, so it gains one.
- `InvalidPeriod` is `400` with `INVALID_REQUEST`. The application checks it, because the end of the period can be "now", which the web does not know.

### D5. Period

- `from` is included and `to` is excluded, so two consecutive periods never share or lose an order.
- Both are ISO 8601 with a time zone. "2025" starts at a different instant in Bogotá and in São Paulo; the client knows the zone of the buyer, and the service does not.
- "Now" comes from the existing `Clock`. Three months are calendar months in UTC.

*Rejected:* `period=LAST_3_MONTHS`. Each new option in a menu would change the API.

### D6. Pages by position

Each page starts after the last order of the previous one, given by its creation time and id:

```sql
SELECT o.id, o.status, o.market, o.seller_id, o.created_at, o.buyer_total_amount, o.buyer_total_currency,
       (SELECT count(*) FROM order_lines l WHERE l.order_id = o.id) AS line_count
FROM orders o
WHERE o.buyer_id = :buyerId AND o.created_at >= :from AND o.created_at < :to
  AND o.market = :market                                 -- only with a market
  AND (o.created_at, o.id) < (:afterCreatedAt, :afterId) -- only after the first page
ORDER BY o.created_at DESC, o.id DESC
LIMIT :maxOrders
```

- It asks for one order more than the page: if it arrives, there is a next page.
- The id breaks the tie between orders created at the same instant.
- The service returns `next` as a relative link, `/orders?from=...&to=...&market=...&limit=...&include=...&cursor=...`, or `null`. The client only follows it. The link carries the period already resolved, so a default period does not move between pages.
- `cursor` is the position as opaque text. It is not a secret and gives no access: the buyer still comes from the request.

*Rejected:* page numbers (`OFFSET`). A new order moves the rest, so one is repeated, and the database reads and discards every earlier row.

### D7. Lines on demand

The list answers without lines, and `include=lines` adds them. A second statement, which runs only then, reads the lines of the whole page at once:

```sql
SELECT l.order_id, l.item_id, l.title, l.quantity, l.local_unit_amount, l.local_currency
FROM order_lines l
JOIN orders o ON o.id = l.order_id
WHERE o.buyer_id = :buyerId AND l.order_id IN (:orderIds)
ORDER BY l.order_id, l.line_number
```

- It is one statement per page, not one per order. It repeats the buyer, so D3 has no exception.
- Lines never change after the order is created, so the two statements cannot disagree.
- `include` accepts only `lines`. Another value is a `400`, so a typing mistake is not mistaken for an order without lines.
- The detail always has its lines.

*Rejected:* always sending the lines. A page of 100 orders would carry every line for clients that show only the summary.

### D8. Index

`V2` creates `ix_orders_buyer_created_at` on `orders (buyer_id, created_at, id)`. PostgreSQL reads it backwards for "newest first". `market` stays out: it only filters among the orders of one buyer, which are few.

The migration only adds an index, so the previous version of the service works with it, and returning to it needs no change in the database. Creating it blocks writes to `orders` while it runs, which is an instant with the few orders there are today. With a large table it would need `CREATE INDEX CONCURRENTLY`.

### D9. Web

- `GET /orders/{id}` answers the same shape as `POST /orders`.
- `GET /orders` answers `{ orders: [...], period: { from, to }, next }`. Each order is:

  ```json
  {
    "orderId": "7f3a...",
    "status": "CREATED",
    "market": "CO",
    "sellerId": "S-1",
    "createdAt": "2026-12-29T15:00:00Z",
    "buyerTotal": { "amount": "250000.00", "currency": "COP" },
    "lineCount": 2
  }
  ```

  With `include=lines`, each order also has `lines`. Without it, the field is absent:

  ```json
  "lines": [
    {
      "itemId": "I-100",
      "title": "T-shirt",
      "quantity": 2,
      "buyerUnitPrice": { "amount": "100000.00", "currency": "COP" },
      "buyerTotal": { "amount": "200000.00", "currency": "COP" }
    },
    {
      "itemId": "I-200",
      "title": "Cap",
      "quantity": 1,
      "buyerUnitPrice": { "amount": "50000.00", "currency": "COP" },
      "buyerTotal": { "amount": "50000.00", "currency": "COP" }
    }
  ]
  ```

  - `lineCount` counts lines, not units. It and the total of each line are computed when reading, not stored.
  - The price is not called `unitPrice` because in the detail that name holds the local price, the reference price and the exchange rate. Those, and the warranty, are only in the detail.
- `Location` is relative (`/orders/{id}`), so it does not depend on the proxy in front of the service. It goes only with `201`: a retry that answers `200` creates nothing.
- `OrderErrorHandler` also covers the new controller, and maps parameters of the wrong type to `INVALID_REQUEST`.

### D10. Tests

| Level | Covers |
|---|---|
| Application, with a fake `OrderQueries` and a fixed clock | default and partial periods, invalid period, when there is a next page |
| Persistence, with PostgreSQL in Testcontainers | the SQL: buyer, limits of the period, market, ties, lines on demand, lines without warranty or rate |
| Web, with a stub use case | every `400`, `404`, the `next` link, an altered cursor |
| End to end | the scenarios of the specs, and that the detail equals the response that created the order |
| Architecture, with fixtures | the separation of commands and queries |

## Risks / Trade-offs

- [`X-Buyer-Id` can name any buyer] → The rule in D3 is only as good as the identity it receives. Production accepts only the developer's Google account; login is required before opening it.
- [Two ways to access the database] → One rule with no exceptions, in ADR 0009, checked by ArchUnit.
- [Column names in SQL are not checked at startup, as Hibernate does] → Every statement runs against PostgreSQL in the tests, with the real migrations.
- [`POST` and `GET` build the same response from different models] → An end-to-end test compares both responses. When the detail grows, it compares the fields they share.
- [Amounts are stored with 4 decimals and shown with those of their currency] → The read models apply the same format as `Money` and `ExchangeRate`; the same test covers it.
- [In a URL, `+` means a space, so `+01:00` arrives broken] → It fails with a `400` that names the parameter, never with a wrong period. The documentation says to send `%2B` or `Z`.

## Migration Plan

Four PRs, each delivered on its own: the move to `command`, the detail, the list with `V2`, and its pages with the lines on demand. Between the last two, the list answers only the first page, with no sign that there are more orders, and ignores `include`; only the developer can call the API, so nobody depends on it yet. To undo one, return to the previous revision; the index can stay.
