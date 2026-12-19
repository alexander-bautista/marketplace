# ADR 0002: Business outcomes as sealed results, not exceptions

- **Status:** Accepted
- **Date:** 2026-12-17
- **Change:** `openspec/changes/create-order`

## Context

Use cases have expected business outcomes besides success: an item is not available in a market, an idempotency key was reused with different content, an order mixes sellers. Modeling these as exceptions hides them from method signatures, makes it easy for a caller to forget one, and mixes them with technical failures such as a database outage.

## Decision

1. Every use case returns a **sealed interface** of records, one record per business outcome, for example:

   ```java
   public sealed interface CreateOrderResult {
       record Created(Order order) implements CreateOrderResult {}
       record ItemsNotAvailable(List<ItemId> itemIds, CountryCode market) implements CreateOrderResult {}
       // ...
   }
   ```

2. Records carry the data the caller needs to react or report (identifiers, amounts), using domain types (`Money`, not `long` cents).
3. Inbound adapters handle results with an **exhaustive `switch`** without a `default` branch, so adding an outcome breaks compilation until every adapter decides how to handle it.
4. Three kinds of failure are kept apart:

   | Kind | Example | Where | HTTP |
   |---|---|---|---|
   | Malformed request | quantity <= 0, missing header | inbound adapter validation | 400 |
   | Business outcome | item not available in market | sealed result | 4xx chosen per outcome |
   | Technical failure | database unreachable | exception | 5xx |

5. Domain value objects may still throw on invariant violations (for example, a negative quantity). Those guard against programming errors; use cases validate before constructing, so they are not a business flow.

## Consequences

- Outcomes are visible in the signature and checked by the compiler.
- Each outcome maps to one HTTP status in one place (the controller).
- Slightly more code than throwing: one record per outcome and a `switch` in each adapter.
- Transactions are not rolled back by results. A use case that returns a non-success result must not have written anything, which is easy while outcomes are decided before persisting.

## Alternatives considered

- **Domain exceptions plus a global `@ControllerAdvice`.** Less code, but outcomes are invisible in signatures and a missing handler is only found at runtime.
- **A generic `Either<Error, T>`.** Not idiomatic in Java and loses exhaustiveness per outcome.
