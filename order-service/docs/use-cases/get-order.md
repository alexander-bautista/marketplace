# Read one order

`GET /orders/{id}` returns one order of the buyer in full, as it was when it was created. The body is the same as in the response of [creating it](create-order.md).

- Entry point: `OrderQueryController` → `GetOrderService`
- Decision: [ADR 0009](../../../docs/adr/0009-commands-with-hibernate-queries-with-sql.md), queries with SQL

```bash
curl -i localhost:8080/orders/<order id> -H "X-Buyer-Id: buyer-1"
```

## Sequence

```mermaid
sequenceDiagram
    autonumber
    actor Buyer
    participant C as OrderQueryController
    participant S as GetOrderService
    participant Q as OrderQueries
    participant D as PostgreSQL

    Buyer->>C: GET /orders/{id} (X-Buyer-Id)
    alt id is not a UUID, or the header is missing or blank
        C-->>Buyer: 400 INVALID_REQUEST
    end
    C->>S: get(orderId, buyerId)
    S->>Q: findOrder(orderId, buyerId)
    Q->>D: SELECT ... WHERE id = ? AND buyer_id = ?
    alt no rows: it does not exist, or belongs to another buyer
        S-->>C: NotFound(orderId)
        C-->>Buyer: 404 ORDER_NOT_FOUND
    else one row per line
        S-->>C: Found(OrderDetail)
        C-->>Buyer: 200 OK, the order with its lines
    end
```

## Outcomes

Every outcome is a case of the [sealed](../../../docs/glossary.md#sealed-result "A closed list of possible answers of a use case.") `GetOrderResult`. Errors are [problem details](../../../docs/glossary.md#problem-details "The standard format for errors in an HTTP API, defined in RFC 9457.") with a stable `code`.

| Outcome | HTTP | `code` |
|---|---|---|
| `Found` | 200 OK | |
| `NotFound` | 404 Not Found | `ORDER_NOT_FOUND` |
| Malformed id, missing or blank header | 400 Bad Request | `INVALID_REQUEST` |

## Key rules

- **A buyer never sees an order of another buyer**, nor learns that it exists: the answer is the same `404` as for an id that no order has.
- The buyer comes from `X-Buyer-Id`, which the caller writes. This is only safe while nobody else can call the API: login is required before opening it.
- The order is shown as it was stored. The rules of the domain are not checked again, so an old order can still be read after they change.
