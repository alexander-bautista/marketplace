# ADR 0003: API errors as RFC 9457 Problem Details

- **Status:** Accepted
- **Date:** 2026-12-18
- **Change:** `openspec/changes/create-order`

## Context

The HTTP API returns errors for malformed requests and for business outcomes ([ADR 0002](0002-business-outcomes-as-sealed-results.md)). Without one format, each endpoint invents its own error body, and clients end up parsing free text to decide what to do. [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) (Problem Details for HTTP APIs, which replaces RFC 7807) defines a standard error body, and Spring supports it natively through `ProblemDetail`.

## Decision

1. Every error response is an RFC 9457 problem detail with media type `application/problem+json` and the standard members `type`, `title`, `status` and `detail`. `type` stays `about:blank` until problem types are documented at stable URIs.
2. Every problem detail carries a **`code`** extension member: a stable, upper snake case identifier such as `ITEMS_NOT_AVAILABLE`. Clients decide on `code`, never on `title` or `detail`, which are for humans and may change.
3. The data a client needs to react goes in further extension members named after what they hold, following the project's naming rules: singular for one value (`market`, `idempotencyKey`), plural for collections (`itemIds`, `sellerIds`).
4. Malformed requests return `400` with `code` `INVALID_REQUEST`. Bean Validation failures add `errors: [{ field, message }]`, with `field` as the path in the body (`lines[1].quantity`).
5. Status codes by kind of failure:

   | Kind | Status | Example `code` |
   |---|---|---|
   | Malformed request (shape, format, missing header) | 400 | `INVALID_REQUEST` |
   | What was asked for does not exist, or the caller may not see it | 404 | `ORDER_NOT_FOUND` |
   | Conflict with an earlier request | 409 | `IDEMPOTENCY_KEY_REUSED` |
   | Business outcome that rejects a well-formed request | 422 | `ITEMS_NOT_AVAILABLE`, `MULTIPLE_SELLERS` |
   | Technical failure | 5xx | none: no internal details are exposed |

6. Inbound adapters build problem details in one place per controller: an exhaustive `switch` over the use case result (ADR 0002) for business outcomes, and a `@RestControllerAdvice` scoped to that controller for malformed requests. `spring.mvc.problemdetails.enabled=true` makes Spring's own errors (for example `405`, `415`) use the same format.

Example:

```json
{
  "type": "about:blank",
  "title": "Order not created",
  "status": 422,
  "detail": "Items not available in market CO",
  "code": "ITEMS_NOT_AVAILABLE",
  "itemIds": ["I-999"],
  "market": "CO"
}
```

## Consequences

- One error format across services; clients parse a single shape and branch on `code`.
- Adding a business outcome means choosing its status and `code` in the controller's `switch`, which the compiler forces (ADR 0002).
- `code` values are part of the API contract: renaming one is a breaking change.
- Errors raised by Spring itself carry the standard members but not `code` unless a scoped handler maps them, as `OrderErrorHandler` does for missing headers and unreadable bodies.

## Alternatives considered

- **A custom error body (`{ error, message }`).** Simple, but non-standard; every client and tool must learn it.
- **Distinct `type` URIs instead of `code`.** The RFC's own mechanism, but it needs hosted documentation at stable URIs; `code` gives the same stability now and `type` can be added later without breaking clients.
- **Status code only.** Not enough: several outcomes share `422`.
