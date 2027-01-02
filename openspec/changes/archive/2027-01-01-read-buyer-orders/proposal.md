# Proposal

## Why

A buyer can create an order but cannot see it again: `order-service` has only `POST /orders`. "My purchases", with its list and its detail, is the first screen a buyer needs after buying. It is also the first use case that only reads, so this is the moment to decide how the service reads, before more queries copy the way it writes.

## What Changes

- New `GET /orders/{id}`: one order of the buyer, in full.
- New `GET /orders`: the orders of the buyer, newest first.
  - By period, with `from` and `to`. Without them, the last three months.
  - Optional `market` filter. Without it, the orders of every market, each with its own currency.
  - Each order shows its status, market, seller, date, total and number of lines. With `?include=lines`, it also shows each line with its title, quantity and prices.
  - In pages: 20 orders by default, 100 at most, and a link to the next page.
- **A buyer never sees an order of another buyer.** Asking for one answers the same `404` as an order that does not exist.
- `POST /orders` answers `201` with the HTTP header `Location: /orders/{id}`: the URL that returns the new order. It has nothing to do with the country or the market. `create-order` did not include it because `GET /orders/{id}` did not exist yet.
- Commands and queries are separated in the code. Commands keep using the domain and Hibernate. Queries read with SQL and their own read models, without loading the `Order` aggregate. ADR 0009 records this decision in the first implementation PR (pull request).
- One new database index on the `orders` table, by buyer and creation date. PostgreSQL uses it to go directly to the orders of one buyer, already sorted by date, instead of reading those of every buyer. It changes no data.

## Capabilities

### New Capabilities
- `order-queries`: what a buyer can read about their own orders: the detail of one, and the list by period and market, in pages.

### Modified Capabilities
- `order-creation`: the response that creates an order includes the URL to read it, in the `Location` header.
- `architecture-conformance`: the build also checks that commands and queries stay separate.

## Impact

- `application/` and `adapters/out/persistence/`: the existing classes move to a `command` package, with no change in behavior. New `query` packages next to them.
- `adapters/in/web/`: a new controller for the two queries, and the `Location` header.
- `db/migration/`: `V2`, which only adds an index. The previous version of the service keeps working with it (ADR 0008).
- New public API: `GET /orders/{id}` and `GET /orders`. No breaking change.
- `docs/adr/`: new ADR 0009, and ADR 0003 gains the `404` case.
- `openspec/config.yaml`: one line with the commands and queries rule.
- No new runtime dependency: `JdbcClient` is already part of Spring.

## Out of scope

- **Login.** `X-Buyer-Id` is written by the caller, so whoever can call the API can name any buyer. Today only the developer's Google account can call it in production. The API MUST NOT be opened to real buyers until the buyer comes from a verified token.
- Queries for sellers: their sales by period, and one sale.
- OpenAPI: the contract of the three endpoints, in the next change.
- Search by text, and filters by status or category.
- Data the service does not have yet: photos, shipping and delivery dates, and states after `CREATED`. The detail will grow with them.
- Named periods such as "last 30 days" or "2025": the client turns them into `from` and `to`.
- The total number of orders or pages.
- Totals across markets: they are in different currencies.

ADRs: [0001 Clean Architecture layers](../../../docs/adr/0001-clean-architecture-layers.md), [0002 Business outcomes as sealed results](../../../docs/adr/0002-business-outcomes-as-sealed-results.md), [0003 API errors as Problem Details](../../../docs/adr/0003-api-errors-as-problem-details.md), [0008 Continuous delivery to Cloud Run](../../../docs/adr/0008-continuous-delivery-to-cloud-run.md)
