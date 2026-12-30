# ADR 0009: Commands with Hibernate, queries with SQL

- **Status:** Accepted
- **Date:** 2026-12-29
- **Change:** `openspec/changes/read-buyer-orders`

## Context

order-service only created orders. Its first queries, one order and the list of a buyer, raise the question of how to read. Loading an `Order` checks its invariants again and computes its totals again, which a screen does not need. The screens will also show data that `Order` does not have, such as photos and delivery.

## Decision

1. Code that changes orders (commands) and code that only reads them (queries) are separate. This is CQRS (Command Query Responsibility Segregation) in its simplest form: both use the same database and the same tables.
2. Commands go through the domain and are stored with Hibernate.
3. **Every query reads with SQL**, through Spring's `JdbcClient`, into a read model made for it. There are no exceptions.
4. From the domain, a query may use only `OrderId`, `BuyerId` and `CountryCode`.
5. Every query about the orders of a buyer has the buyer in its SQL. An order of another buyer never leaves the database.

```
application/command                 application/query
adapters/out/persistence/command    adapters/out/persistence/query
```

Rules 1 and 4 are ArchUnit rules in `LayerRules`, next to those of [ADR 0001](0001-clean-architecture-layers.md). They apply to the production code from the PR (pull request) that adds the first query, because a rule that matches no class fails.

## Consequences

- An old order that does not meet a newer rule of the domain can still be read.
- A screen can change without touching `Order`.
- There are two ways to access the database, and some formatting, such as the decimals of an amount, exists on both sides. Tests compare the response of a command with that of the query.
- Hibernate does not check the column names in the SQL when the service starts. Every statement must have a test against a real PostgreSQL.
- Speed is not the reason: nobody measured it, and for small pages the difference is probably small.

## Alternatives considered

- **Hibernate for everything.** One way to access the database, but the aggregate would follow the screens, and one old order could break a whole list.
- **Hibernate for one order and SQL for the lists.** Its mapping already exists, but the detail is what will grow first.
- **jOOQ.** Checks the SQL when compiling, but adds code generation to the build for two queries. Worth another look when filters can be combined in many ways.
- **A separate database for reading.** Needed only when reading and writing must scale apart.
