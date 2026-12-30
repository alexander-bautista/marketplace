# Tasks

One group per PR (pull request). Each one leaves `main` green and is delivered on its own.

## Estimate

Changed lines of code and tests, without documents. Based on the classes of `create-order`: for example, its JPA mapper has 112 lines, its controller 101 and its web tests 299.

| PR | Code | Tests | Total |
|---|---|---|---|
| 1. Separate the commands, and the script for sample orders | 160 | 185 | 345 |
| 2. Read one order | 325 | 400 | 725 |
| 3. List the orders | 280 | 430 | 710 |
| 4. Pages, and lines on demand | 215 | 375 | 590 |

If a PR goes over 800 while it is written, stop and split it before continuing.

## 1. PR 1: Separate the commands, with no change in behavior

- [x] 1.1 Write the architecture rules that keep commands, queries and the domain model apart, each one with a fixture that breaks it. Verify: `LayerRulesTest` **fails** first because the rules do not exist, and then every fixture fails its rule. They are applied to the real code in 2.5, when there are queries
- [x] 1.2 Move the classes of `application` to `application/command` (ports to `application/command/port`) and those of `adapters/out/persistence` to `adapters/out/persistence/command`, with their tests. Verify: `./mvnw clean verify` passes, and the diff of the moved tests has only `package` and `import` lines
- [x] 1.3 Write `docs/adr/0009-commands-with-hibernate-queries-with-sql.md` from D1, and add its rule to the `context` of `openspec/config.yaml`. Verify: `openspec instructions proposal --change read-buyer-orders --json` shows it
- [x] 1.4 Update `order-service/docs/architecture.md` with the new packages, and add CQRS to `docs/glossary.md`. Verify: the diagrams render and the internal links work
- [x] 1.5 `scripts/create-orders.sh`: at least 500 orders created through the API, never with SQL, to try the queries by hand. Document it. Verify: run twice against the local service, the second run creates none; then run it in production

## 2. PR 2: Read one order

- [ ] 2.1 Write the failing end-to-end test: create an order, follow its `Location` as the same buyer and compare both responses; ask for it as another buyer and get `404`. Verify: it **fails** because the header and the endpoint do not exist
- [ ] 2.2 `GetOrderUseCase`, `GetOrderResult`, `OrderDetail` and the port `OrderQueries` with `findOrder`, test first. Verify: the application tests pass with a fake port
- [ ] 2.3 `JdbcOrderQueries.findOrder`, test first against PostgreSQL: lines in order, with and without warranty and exchange rate, order of another buyer, order that does not exist. Verify: its tests pass
- [ ] 2.4 `OrderQueryController` with `GET /orders/{id}`, the `400` cases and `ORDER_NOT_FOUND`, and `Location` in `POST /orders`, test first. Add the `404` row to ADR 0003. Verify: the web tests and the test of 2.1 pass
- [ ] 2.5 Apply the rules of 1.1 to the real code. Verify: `ArchitectureTest` passes, and each rule checks at least one class
- [ ] 2.6 Create `order-service/docs/use-cases/get-order.md`, and update `create-order.md`, `architecture.md` and the root `README.md`. Verify: the diagrams render, the links work and the documented `curl` returns the order

## 3. PR 3: List the orders

- [ ] 3.1 Write the failing end-to-end test: two buyers with orders in two markets, and each one lists only their own, newest first, by period and by market. Verify: it **fails** because the endpoint does not exist
- [ ] 3.2 `Period`, `ListOrdersUseCase` and `ListOrdersResult`, test first with a fixed clock: default period, only `from`, only `to`, invalid period. Verify: the application tests pass
- [ ] 3.3 `V2__add_orders_buyer_created_at_index.sql` and `JdbcOrderQueries.findOrders`, test first against PostgreSQL: buyer, both ends of the period, market, limit, seller, number of lines. Verify: its tests pass
- [ ] 3.4 `GET /orders` with `from`, `to`, `market` and `limit`, and every `400` case, test first. Verify: the web tests and the test of 3.1 pass
- [ ] 3.5 Create `order-service/docs/use-cases/list-orders.md`, and update `data-model.md`, `architecture.md` and the root `README.md`. Verify: the diagrams render, the links work and the documented `curl` lists the orders

## 4. PR 4: Pages, and lines on demand

- [ ] 4.1 Write the failing end-to-end test: a buyer with 5 orders reads them in pages of 2 by following `next`, with a new order created between two pages, and another buyer who follows the link sees none of them. Verify: it **fails** because there is no `next`
- [ ] 4.2 `OrderPosition` in the use case and in the SQL, test first: page with and without a next one, orders at the same instant. Verify: the application and persistence tests pass
- [ ] 4.3 The `next` link and its `cursor`, with the `400` for an altered one, test first. Verify: the web tests and the test of 4.1 pass
- [ ] 4.4 `include=lines` in the use case, the second statement and the web, with the `400` for another value, and kept by `next`, test first. Verify: the application, persistence and web tests pass, and a page of several orders runs only two statements
- [ ] 4.5 Measure the list in a throwaway local database with 100,000 orders, 1,000 of them of one buyer. Verify: `EXPLAIN ANALYZE` uses `ix_orders_buyer_created_at` for the first page and for a later one; the plan and the times go in the PR description
- [ ] 4.6 Update `list-orders.md` with the pages and `include=lines`. Verify: the diagram renders, and the documented `curl` reads the second page and the lines

## Workflow follow-up

- After each merge, check the delivery. After PR 3, check that the migration job applied `V2` in production, and list the orders there.
- Archive the change as the last commit of PR 4, once the code is approved.
