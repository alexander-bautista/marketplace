# Spec Delta

## ADDED Requirements

### Requirement: Address of the created order
The response to a created order SHALL include a `Location` header with the address where its buyer can read it.

#### Scenario: Follow the address
- **WHEN** buyer `B-1` creates an order and the system responds 201
- **THEN** the response has a `Location` header with `/orders/` and the id of the order
- **AND** when buyer `B-1` requests that address, the system responds 200 with the order
