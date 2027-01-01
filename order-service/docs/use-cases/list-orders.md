# List the orders of a buyer

`GET /orders` returns the orders of the buyer, newest first, with a summary of each one. To see an order in full, [read it](get-order.md).

- Entry point: `OrderQueryController` → `ListOrdersService`
- Decision: [ADR 0009](../../../docs/adr/0009-commands-with-hibernate-queries-with-sql.md), queries with SQL

```bash
curl -i "localhost:8080/orders?from=2026-01-01T00:00:00Z&market=CO&limit=10" -H "X-Buyer-Id: buyer-1"
```

| Parameter | Meaning | Without it |
|---|---|---|
| `from` | Start of the period, included | Three calendar months before the end |
| `to` | End of the period, excluded | Now |
| `market` | Only the orders of one country, such as `CO` | Every market |
| `limit` | How many orders per page, from 1 to 100 | 20 |
| `include` | `lines` adds the lines of each order. No other value is accepted | Only the summary |
| `cursor` | Where the page starts. It comes in the link to the next page: do not write it by hand | The newest order |

`from` and `to` need a time zone: `2025-01-01T00:00:00Z` or `2025-01-01T00:00:00-05:00`. In a URL, a `+` means a space, so write `%2B` for zones such as `+01:00`.

## Pages

When there are more orders, `next` is the link to the next page. Otherwise it is `null`. Follow it without changing it:

```bash
curl "localhost:8080/orders?limit=2" -H "X-Buyer-Id: buyer-1"                    # "next": "/orders?from=...&cursor=..."
curl "localhost:8080<value of next>" -H "X-Buyer-Id: buyer-1"
```

The link keeps the period, market, limit and `include` of the first page. Its [cursor](../../../docs/glossary.md#cursor "The place where the next page of a list starts, as text that the client does not need to understand.") says which order was the last one, so an order created between two pages does not repeat or hide another.

## Lines

```bash
curl "localhost:8080/orders?include=lines" -H "X-Buyer-Id: buyer-1"
```

Each order then has `lines`, with the item, title, quantity, unit price and total of each line, in the currency of the market. The exchange rate and the warranty are only in the [full order](get-order.md).

## Sequence

```mermaid
sequenceDiagram
    autonumber
    actor Buyer
    participant C as OrderQueryController
    participant S as ListOrdersService
    participant Q as OrderQueries
    participant D as PostgreSQL

    Buyer->>C: GET /orders?from&to&market&limit&include&cursor (X-Buyer-Id)
    alt a parameter is malformed, or the header is missing or blank
        C-->>Buyer: 400 INVALID_REQUEST
    end
    C->>S: list(query)
    S->>S: complete the period
    alt the period does not start before its end
        S-->>C: InvalidPeriod(from, to)
        C-->>Buyer: 400 INVALID_REQUEST
    else valid period
        S->>Q: findOrders(buyerId, period, market, after, limit + 1, withLines)
        Q->>D: SELECT ... WHERE buyer_id = ? AND created_at >= ? AND created_at < ?
        D-->>Q: one row per order
        opt include=lines and there are orders
            Q->>D: SELECT the lines ... WHERE buyer_id = ? AND order_id IN (...)
            D-->>Q: one row per line
        end
        S-->>C: Listed(orders, period, next)
        C-->>Buyer: 200 OK, the orders, the period used and the link to the next page
    end
```

## Outcomes

Every outcome is a case of the [sealed](../../../docs/glossary.md#sealed-result "A closed list of possible answers of a use case.") `ListOrdersResult`. Errors are [problem details](../../../docs/glossary.md#problem-details "The standard format for errors in an HTTP API, defined in RFC 9457.") with a stable `code`.

| Outcome | HTTP | `code` |
|---|---|---|
| `Listed`, also when there are no orders | 200 OK | |
| `InvalidPeriod` | 400 Bad Request | `INVALID_REQUEST` |
| Malformed parameter, missing or blank header | 400 Bad Request | `INVALID_REQUEST` |

## Key rules

- **A buyer sees only their own orders.** The buyer comes from `X-Buyer-Id`, with the same limit as when [reading one order](get-order.md#key-rules).
- The period includes its start and excludes its end, so two consecutive periods never repeat or lose an order.
- The response says which period was used, because the default one depends on the moment of the request.
- A market where the marketplace does not operate gives an empty list, not an error.
- `lineCount` counts the lines of the order, not the units.
- The service asks for one order more than the page. If it arrives, there is a next page.
- **The cursor gives no access.** The buyer still comes from the request, so another buyer who follows the link sees only their own orders.
- The lines of the whole page are read with one statement, not one per order.
