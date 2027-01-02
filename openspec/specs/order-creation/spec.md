# order-creation Specification

## Purpose

Let a buyer create an order in a specific market of the multi-country marketplace, from items offered there, freezing the commercial conditions in force at purchase time and computing the totals on the service side.

## Requirements

### Requirement: Create an order from items offered in a market
The system SHALL create an order in status `CREATED` for the identified buyer, in the requested market and currency, from one or more lines of item and quantity, using each item's commercial conditions in that market. An order MUST belong to exactly one market and one seller; the seller's own country MAY differ from the market. The response SHALL include the order id, status, market, currency and totals.

#### Scenario: Order created
- **GIVEN** items `I-100` and `I-200` offered in market `CO` by seller `S-1`
- **WHEN** buyer `B-1` requests an order in market `CO`, currency `COP`, with 2 x `I-100` and 1 x `I-200`
- **THEN** the system responds 201 with a new order id and status `CREATED`
- **AND** the order records buyer `B-1`, seller `S-1`, market `CO` and currency `COP`

#### Scenario: Cross-border seller
- **GIVEN** seller `S-1` is located in `CN` and offers item `I-100` in market `CO`
- **WHEN** buyer `B-1` orders `I-100` in market `CO`
- **THEN** the order is created in market `CO` with seller country `CN`

### Requirement: Buyer identification
Every order request MUST identify the buyer. Until authentication exists, the buyer id SHALL be taken from the `X-Buyer-Id` request header.

#### Scenario: Buyer header missing
- **GIVEN** a valid order body
- **WHEN** the request has no `X-Buyer-Id` header
- **THEN** the system responds 400 and no order is created

### Requirement: Request shape validation
An order request MUST contain at least one line, each item at most once, a quantity greater than zero on every line, an ISO 3166 market code, an ISO 4217 currency code and an idempotency key. A malformed request MUST be rejected before any business rule is evaluated.

#### Scenario: Empty lines
- **WHEN** a request has no lines
- **THEN** the system responds 400 and no order is created

#### Scenario: Non-positive quantity
- **WHEN** a request has a line with quantity 0
- **THEN** the system responds 400 naming the invalid line and no order is created

#### Scenario: Same item in two lines
- **WHEN** a request has two lines with item `I-100`
- **THEN** the system responds 400 naming the repeated item and no order is created

#### Scenario: Unknown currency code
- **WHEN** a request has currency `XYZ`
- **THEN** the system responds 400 and no order is created

### Requirement: Supported market and matching currency
The market MUST be one where the marketplace operates, and the currency MUST be that market's currency, even where the relation is one to one.

#### Scenario: Market not supported
- **GIVEN** the marketplace does not operate in market `JP`
- **WHEN** a request is made for market `JP`
- **THEN** the system responds 422 naming the market and no order is created

#### Scenario: Currency does not match market
- **GIVEN** market `CO` uses `COP`
- **WHEN** a request is made for market `CO` with currency `USD`
- **THEN** the system responds 422 naming the market and the currency, and no order is created

#### Scenario: Two markets sharing a currency
- **GIVEN** markets `PA` and `EC` both use `USD`
- **WHEN** a request is made for market `PA` with currency `USD`
- **THEN** the order is created with the commercial conditions of market `PA`

### Requirement: Items must be available in the market
Every line MUST refer to an item offered in the requested market. The same item id can be offered in several markets with different conditions.

#### Scenario: Item not offered in the market
- **GIVEN** item `I-100` is offered in `CO` but not in `BR`
- **WHEN** a request is made for market `BR` with item `I-100`
- **THEN** the system responds 422 naming the item and the market, and no order is created

#### Scenario: Unknown item
- **WHEN** a request contains an item id that does not exist
- **THEN** the system responds 422 naming the item and no order is created

### Requirement: One seller per order
All lines of an order MUST belong to the same seller.

#### Scenario: Items from different sellers
- **GIVEN** item `I-100` sold by `S-1` and item `I-300` sold by `S-2`, both offered in `CO`
- **WHEN** a request contains both items
- **THEN** the system responds 422 naming both sellers and no order is created

### Requirement: Commercial conditions copied at purchase time
Each order line SHALL copy, from the item's conditions in the market at creation time, the user product id, title, local unit price, reference unit price, the exchange rate used to derive the local price, and the warranty if any. The order SHALL also record the seller's country. Later changes to the item MUST NOT alter the order.

#### Scenario: Snapshot recorded
- **GIVEN** item `I-100` in `CO` costs 41390 COP, with reference price 10.00 USD derived at rate 4139.00 as of a given instant, has a seller warranty of 12 months, and belongs to user product `UP-1` of seller `S-1` from `CN`
- **WHEN** an order with item `I-100` is created in `CO`
- **THEN** its line records `UP-1`, the title, 41390 COP, 10.00 USD, the rate 4139.00 with its instant and source, and the 12-month seller warranty
- **AND** the order records seller country `CN`

#### Scenario: Item changes after purchase
- **GIVEN** an order created with item `I-100` at 41390 COP
- **WHEN** the item's price in `CO` later changes to 42000 COP
- **THEN** the order line still shows 41390 COP

#### Scenario: Item without warranty
- **GIVEN** item `I-200` has no warranty in `CO`
- **WHEN** an order with item `I-200` is created
- **THEN** its line has no warranty

### Requirement: Totals computed by the service
The buyer total MUST equal the sum of local unit price times quantity, in the order currency. The seller total MUST equal the sum of reference unit price times quantity, in the reference currency. Both MUST be computed by the service and the order MUST NOT convert currencies. All lines MUST share one reference currency.

#### Scenario: Totals for several lines
- **GIVEN** `I-100` at 41390 COP / 10.00 USD and `I-200` at 20600 COP / 5.00 USD in `CO`
- **WHEN** an order is created with 2 x `I-100` and 1 x `I-200`
- **THEN** the buyer total is 103380 COP and the seller total is 25.00 USD

#### Scenario: Lines with different reference currencies
- **GIVEN** `I-100` has reference currency USD and `I-400` has reference currency EUR, both in `CO` from the same seller
- **WHEN** a request contains both items
- **THEN** the system responds 422 naming both currencies and no order is created

### Requirement: Idempotent creation
A buyer's request with an idempotency key already used by that buyer MUST NOT create a second order. Keys are scoped per buyer.

#### Scenario: Retry with the same content
- **GIVEN** buyer `B-1` created an order with key `K-1`
- **WHEN** buyer `B-1` sends the same request again with key `K-1`
- **THEN** the system responds 200 with the existing order and no new order is created

#### Scenario: Same key with different content
- **GIVEN** buyer `B-1` created an order with key `K-1`
- **WHEN** buyer `B-1` sends a request with key `K-1` and different lines
- **THEN** the system responds 409 and no order is created

#### Scenario: Same key from another buyer
- **GIVEN** buyer `B-1` created an order with key `K-1`
- **WHEN** buyer `B-2` sends a request with key `K-1`
- **THEN** a new order is created for buyer `B-2`

#### Scenario: Concurrent retries
- **GIVEN** buyer `B-1` sends the same request with key `K-1` twice at the same time
- **WHEN** both requests are processed
- **THEN** exactly one order exists for `B-1` and `K-1`, and both responses refer to it

### Requirement: Address of the created order
The response to a created order SHALL include the HTTP header `Location` with the URL where its buyer can read it.

#### Scenario: Follow the address
- **WHEN** buyer `B-1` creates an order and the system responds 201
- **THEN** the response has a `Location` header with `/orders/` and the id of the order
- **AND** when buyer `B-1` requests that address, the system responds 200 with the order
