# order-queries Specification

## Purpose

Let a buyer read their own orders, and only their own: the detail of one order, and the list of their purchases by period and market.

## Requirements

### Requirement: Read one order
The system SHALL return an order of the identified buyer by its id, with its status, market, currency, seller, totals, creation time and lines, including the commercial conditions copied at purchase time.

#### Scenario: Order of the buyer
- **GIVEN** buyer `B-1` created an order with 2 x `I-100` and 1 x `I-200` in market `CO`
- **WHEN** buyer `B-1` asks for that order by its id
- **THEN** the system responds 200 with the order and its two lines, in the order they were requested
- **AND** each value is the same as in the response that created the order

#### Scenario: Line without warranty or exchange rate
- **GIVEN** an order of buyer `B-1` with a line that has no warranty and no exchange rate
- **WHEN** buyer `B-1` asks for that order
- **THEN** the system responds 200 and that line shows no warranty and no exchange rate

#### Scenario: Order that does not exist
- **WHEN** buyer `B-1` asks for a well-formed id that no order has
- **THEN** the system responds 404 with code `ORDER_NOT_FOUND`

#### Scenario: Malformed id
- **WHEN** buyer `B-1` asks for the order `abc`
- **THEN** the system responds 400 with code `INVALID_REQUEST`

### Requirement: Orders are visible only to their buyer
The system MUST NOT return, in any query, an order of a buyer other than the identified one, and MUST NOT reveal that such an order exists.

#### Scenario: Detail of an order of another buyer
- **GIVEN** an order of buyer `B-1`
- **WHEN** buyer `B-2` asks for it by its id
- **THEN** the system responds 404 with code `ORDER_NOT_FOUND`
- **AND** the response differs from the one for an order that does not exist only in the id that was asked for

#### Scenario: List with orders of several buyers
- **GIVEN** buyers `B-1` and `B-2` have orders in the same period
- **WHEN** buyer `B-2` lists orders
- **THEN** the list contains only orders of `B-2`

#### Scenario: Next page link used by another buyer
- **GIVEN** buyer `B-1` listed orders and received the link to the next page
- **WHEN** buyer `B-2` requests that link, identified as `B-2`
- **THEN** the response contains only orders of `B-2`, or an empty list, and no order of `B-1`

### Requirement: Queries identify the buyer
Every query MUST identify the buyer. Until authentication exists, the buyer id SHALL be taken from the `X-Buyer-Id` request header.

#### Scenario: Buyer missing in the detail
- **WHEN** an order is requested by its id with no `X-Buyer-Id` header, or with a blank one
- **THEN** the system responds 400 with code `INVALID_REQUEST`

#### Scenario: Buyer missing in the list
- **WHEN** the list is requested with no `X-Buyer-Id` header, or with a blank one
- **THEN** the system responds 400 with code `INVALID_REQUEST`

### Requirement: List the orders of the buyer
The system SHALL list the orders of the identified buyer, newest first. Each one SHALL show its id, status, market, seller id, creation time, buyer total and number of lines. Every amount SHALL be in the currency of the order's market.

#### Scenario: Several orders
- **GIVEN** buyer `B-1` created order `O-1` and later order `O-2`
- **WHEN** buyer `B-1` lists orders
- **THEN** the system responds 200 with `O-2` first and `O-1` second

#### Scenario: Content of each order
- **GIVEN** buyer `B-1` bought from seller `S-1`, in market `CO`, 2 x `I-100` at 100000.00 COP and 1 x `I-200` at 50000.00 COP
- **WHEN** buyer `B-1` lists orders
- **THEN** the order shows status `CREATED`, market `CO`, seller `S-1`, its creation time, a buyer total of 250000.00 COP and a count of 2 lines
- **AND** the order does not include the lines themselves

#### Scenario: No orders
- **GIVEN** buyer `B-3` has no orders
- **WHEN** buyer `B-3` lists orders
- **THEN** the system responds 200 with an empty list

### Requirement: Include the lines on demand
The list SHALL include the lines of each order only when the request has `include=lines`. Each line SHALL show its item id, title, quantity, unit price and total, in the currency of the order's market. Any other value of `include` MUST be rejected.

#### Scenario: List with lines
- **GIVEN** buyer `B-1` bought in market `CO` 2 x `I-100` at 100000.00 COP and 1 x `I-200` at 50000.00 COP
- **WHEN** buyer `B-1` lists orders with `include=lines`
- **THEN** the order shows the same data as without `include`, and its two lines in the order they were requested
- **AND** the line of `I-100` shows its title, quantity 2, unit price 100000.00 COP and total 200000.00 COP
- **AND** the line of `I-200` shows its title, quantity 1, unit price 50000.00 COP and total 50000.00 COP

#### Scenario: Unknown value to include
- **WHEN** buyer `B-1` lists orders with `include=seller`
- **THEN** the system responds 400 with code `INVALID_REQUEST`, naming `include`

### Requirement: List by period
The list SHALL contain the orders created from `from`, included, until `to`, excluded. Without `to`, the period ends now. Without `from`, it starts three months before its end. The response SHALL state the period that was used.

#### Scenario: Default period
- **GIVEN** today is 2026-12-29 and buyer `B-1` has one order from 2026-11-01 and one from 2026-08-01
- **WHEN** buyer `B-1` lists orders without `from` or `to`
- **THEN** the list contains only the order from 2026-11-01
- **AND** the response states a period of three months that ends now

#### Scenario: A whole year in the time zone of the buyer
- **GIVEN** buyer `B-1` has orders created at `2024-12-31T23:59:59-05:00`, `2025-01-01T00:00:00-05:00` and `2026-01-01T00:00:00-05:00`
- **WHEN** buyer `B-1` lists orders from `2025-01-01T00:00:00-05:00` to `2026-01-01T00:00:00-05:00`
- **THEN** the list contains only the order created at `2025-01-01T00:00:00-05:00`

#### Scenario: Only the end of the period
- **WHEN** buyer `B-1` lists orders with `to` 2025-07-01T00:00:00Z and no `from`
- **THEN** the period used starts at 2025-04-01T00:00:00Z

#### Scenario: Only the start of the period
- **WHEN** buyer `B-1` lists orders with `from` 2025-01-01T00:00:00Z and no `to`
- **THEN** the period used starts at 2025-01-01T00:00:00Z and ends now

#### Scenario: Period that does not start before its end
- **WHEN** buyer `B-1` lists orders with a `from` equal to or later than the end of the period
- **THEN** the system responds 400 with code `INVALID_REQUEST`, naming both ends of the period

#### Scenario: Date without time zone
- **WHEN** buyer `B-1` lists orders with `from` `2025-01-01` or `2025-01-01T00:00:00`
- **THEN** the system responds 400 with code `INVALID_REQUEST`, naming `from`

### Requirement: List by market
The list SHALL contain orders of every market, each with its own market and currency, unless the request has a `market`. With one, it SHALL contain only the orders of that market.

#### Scenario: Every market
- **GIVEN** buyer `B-1` has one order in `CO` and one in `BR`
- **WHEN** buyer `B-1` lists orders without `market`
- **THEN** the list contains both, one with a total in `COP` and one with a total in `BRL`

#### Scenario: One market
- **GIVEN** buyer `B-1` has one order in `CO` and one in `BR`
- **WHEN** buyer `B-1` lists orders with `market` `CO`
- **THEN** the list contains only the order in `CO`

#### Scenario: Market without orders
- **WHEN** buyer `B-1` lists orders with `market` `JP`, where the marketplace does not operate
- **THEN** the system responds 200 with an empty list

#### Scenario: Malformed market
- **WHEN** buyer `B-1` lists orders with `market` `Colombia`
- **THEN** the system responds 400 with code `INVALID_REQUEST`, naming `market`

### Requirement: List in pages
The list SHALL return at most `limit` orders: 20 by default, from 1 to 100. When more orders match, the response SHALL include a link to the next page, which keeps the period, market, limit and `include` of the first one. Following the links MUST return each order that matched exactly once, even if new orders are created meanwhile.

#### Scenario: More orders than the limit
- **GIVEN** buyer `B-1` has 5 orders in the period
- **WHEN** buyer `B-1` lists orders with `limit` 2 and follows the link to the next page until there is none
- **THEN** the pages have 2, 2 and 1 orders, and each order appears once
- **AND** the last page has no link

#### Scenario: Next page of a list with lines
- **GIVEN** buyer `B-1` listed orders with `include=lines` and received the link to the next page
- **WHEN** buyer `B-1` follows it
- **THEN** the orders of that page also include their lines

#### Scenario: Exactly as many orders as the limit
- **GIVEN** buyer `B-1` has 2 orders in the period
- **WHEN** buyer `B-1` lists orders with `limit` 2
- **THEN** the response has both orders and no link to a next page

#### Scenario: Order created between two pages
- **GIVEN** buyer `B-1` read the first page of a list
- **WHEN** a new order of `B-1` is created and `B-1` follows the link to the next page
- **THEN** the page continues where the first one ended, with no order repeated or skipped

#### Scenario: Orders created at the same instant
- **GIVEN** buyer `B-1` has 3 orders created at the same instant
- **WHEN** buyer `B-1` lists orders with `limit` 1 and follows the links
- **THEN** each of the 3 orders appears once

#### Scenario: Limit out of range
- **WHEN** buyer `B-1` lists orders with `limit` 0, 101 or `many`
- **THEN** the system responds 400 with code `INVALID_REQUEST`, naming `limit`

#### Scenario: Altered page link
- **WHEN** buyer `B-1` follows a link to a next page whose position was altered and cannot be read
- **THEN** the system responds 400 with code `INVALID_REQUEST`
