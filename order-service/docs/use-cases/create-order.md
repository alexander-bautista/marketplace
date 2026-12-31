# Create order

`POST /orders` creates an order for one buyer, from items of one seller offered in one market. The item's commercial conditions (price, exchange rate, warranty) are copied into the order at purchase time.

- Spec: [openspec/specs/order-creation/spec.md](../../../openspec/specs/order-creation/spec.md)
- Change: [openspec/changes/archive/2026-12-19-create-order](../../../openspec/changes/archive/2026-12-19-create-order/proposal.md)
- Entry point: `OrderController` → `CreateOrderService`

## Sequence

```mermaid
sequenceDiagram
    autonumber
    actor Buyer
    participant C as OrderController
    participant S as CreateOrderService
    participant R as OrderRepository
    participant M as MarketCatalog
    participant I as ItemCatalog

    Buyer->>C: POST /orders (X-Buyer-Id, body)
    alt malformed body or missing header
        C-->>Buyer: 400 INVALID_REQUEST
    end
    C->>S: create(CreateOrderCommand)
    S->>S: RequestFingerprint.of(command)
    S->>R: findByIdempotencyKey(buyer, key)
    alt key already used
        alt same fingerprint (retry)
            S-->>C: AlreadyCreated(order)
            C-->>Buyer: 200 OK, stored order
        else different content
            S-->>C: IdempotencyKeyReused
            C-->>Buyer: 409 IDEMPOTENCY_KEY_REUSED
        end
    end
    S->>M: find(market)
    alt market unknown or currency differs
        S-->>C: MarketNotSupported / CurrencyDoesNotMatchMarket
        C-->>Buyer: 422
    end
    loop each line
        S->>I: find(itemId, market)
    end
    alt items missing, several sellers or several reference currencies
        S-->>C: ItemsNotAvailable / MultipleSellers / ReferenceCurrencyMismatch
        C-->>Buyer: 422
    end
    S->>S: Order.create(...) copies conditions, computes totals
    S->>R: insert(order, fingerprint)
    alt inserted
        S-->>C: Created(order)
        C-->>Buyer: 201 Created, Location: /orders/{id}
    else unique key violation (concurrent request with same key)
        S->>R: findByIdempotencyKey(buyer, key)
        S-->>C: AlreadyCreated or IdempotencyKeyReused
        C-->>Buyer: 200 or 409
    end
```

## Outcomes

Every business outcome is a case of the sealed `CreateOrderResult` ([ADR](../../../docs/glossary.md#adr "Architecture Decision Record: a short document that says what was decided and why.") 0002). Errors are RFC 9457 [problem details](../../../docs/glossary.md#problem-details "The standard format for errors in an HTTP API, defined in RFC 9457.") with a stable `code` member (ADR 0003).

| Outcome | HTTP | `code` |
|---|---|---|
| `Created` | 201 Created, with the header `Location: /orders/{id}` to [read it](get-order.md) | |
| `AlreadyCreated` (same key, same content) | 200 OK | |
| `IdempotencyKeyReused` (same key, other content) | 409 Conflict | `IDEMPOTENCY_KEY_REUSED` |
| `MarketNotSupported` | 422 Unprocessable Content | `MARKET_NOT_SUPPORTED` |
| `CurrencyDoesNotMatchMarket` | 422 Unprocessable Content | `CURRENCY_DOES_NOT_MATCH_MARKET` |
| `ItemsNotAvailable` | 422 Unprocessable Content | `ITEMS_NOT_AVAILABLE` |
| `MultipleSellers` | 422 Unprocessable Content | `MULTIPLE_SELLERS` |
| `ReferenceCurrencyMismatch` | 422 Unprocessable Content | `REFERENCE_CURRENCY_MISMATCH` |
| Malformed body, missing header | 400 Bad Request | `INVALID_REQUEST` |

## Key rules

- Idempotency is per buyer and key, backed by the unique constraint `uk_orders_buyer_idempotency_key`. A retry with the same content returns the stored order; a reused key with other content is a conflict.
- One order, one seller, one market. The order's currency is the market currency, and all lines share one reference currency.
- Prices, exchange rate and warranty are snapshots: later catalog changes do not affect existing orders.
- The order starts in `CREATED`, its only state for now, so there is no state diagram yet.
