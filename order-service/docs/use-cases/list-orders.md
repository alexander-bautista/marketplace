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
| `limit` | How many orders at most, from 1 to 100 | 20 |

`from` and `to` need a time zone: `2025-01-01T00:00:00Z` or `2025-01-01T00:00:00-05:00`. In a URL, a `+` means a space, so write `%2B` for zones such as `+01:00`.

## Sequence

```mermaid
sequenceDiagram
    autonumber
    actor Buyer
    participant C as OrderQueryController
    participant S as ListOrdersService
    participant Q as OrderQueries
    participant D as PostgreSQL

    Buyer->>C: GET /orders?from&to&market&limit (X-Buyer-Id)
    alt a parameter is malformed, or the header is missing or blank
        C-->>Buyer: 400 INVALID_REQUEST
    end
    C->>S: list(query)
    S->>S: complete the period
    alt the period does not start before its end
        S-->>C: InvalidPeriod(from, to)
        C-->>Buyer: 400 INVALID_REQUEST
    else valid period
        S->>Q: findOrders(buyerId, period, market, limit)
        Q->>D: SELECT ... WHERE buyer_id = ? AND created_at >= ? AND created_at < ?
        D-->>Q: one row per order
        S-->>C: Listed(orders, period)
        C-->>Buyer: 200 OK, the orders and the period used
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
- The response does not say yet that there are more orders than `limit`. The link to the next page comes in the next change.
