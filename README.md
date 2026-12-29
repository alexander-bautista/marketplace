# Marketplace

The services of a marketplace, built to learn: clean architecture, tests first, infrastructure as code and continuous delivery. Today there is one service, `order-service`, and it runs in Google Cloud.

## How it fits together

```mermaid
flowchart LR
    pr["Pull request"] --> ci{"CI<br/>4 checks"}
    ci -- "green, and merged<br/>to main" --> cd["Delivery<br/>publish, migrate, deploy"]
    subgraph gcp["Google Cloud"]
        run["order-service<br/>Cloud Run, private"] --> db[("PostgreSQL<br/>Cloud SQL")]
    end
    cd --> run
    caller(["Authorized caller"]) -- "POST /orders" --> run
```

A merge to `main` is the only step a person does: the rest is automatic. [How delivery works](docs/delivery.md).

## Services

| Service | What it does | Built with | Read |
|---|---|---|---|
| `order-service` | Creates and stores orders | Java 21, Spring Boot 4, PostgreSQL 18 | [Guide](order-service/README.md), [architecture](order-service/docs/architecture.md) |

## Quick start

You need Java 21 and Docker running.

```bash
cp .env.example .env     # then set a value for both passwords
cd order-service
./mvnw spring-boot:run   # starts its own database, and listens on port 8080
```

In another terminal, create an order:

```bash
curl -i -X POST localhost:8080/orders \
  -H "Content-Type: application/json" -H "X-Buyer-Id: buyer-1" \
  -d '{"market":"CO","currency":"COP","idempotencyKey":"my-first-order","lines":[{"itemId":"I-100","quantity":1}]}'
```

## I want to...

| Task | Where |
|---|---|
| Run the tests | [order-service guide](order-service/README.md#tests) |
| Call the API in production | [Service](infra/README.md#service) |
| Query the production database | [Query it](infra/README.md#query-it) |
| Find out why a delivery failed | [When a delivery fails](docs/delivery.md#when-a-delivery-fails) |
| Return to an earlier version | [order-service guide](order-service/README.md#return-to-an-earlier-version) |
| Write a migration | [Rules for migrations](order-service/README.md#migrations) |
| Change the infrastructure | [Terraform, step by step](infra/README.md#change-the-infrastructure) |
| Know what it costs | [Cost](infra/README.md#cost) |

Production does not work from 00:00 until about 08:12, Bogotá time: the database stops at night to save money.

## Documentation

| Question | Document |
|---|---|
| How is it built? | [Architecture](order-service/docs/architecture.md): C4 diagrams from the outside to the inside, and where it runs |
| What is in the database? | [Data model](order-service/docs/data-model.md) |
| What happens when an order is created? | [Create an order](order-service/docs/use-cases/create-order.md) |
| How does a change reach production? | [Delivery](docs/delivery.md): CI, deployment and GitHub settings |
| What is in Google Cloud? | [Infrastructure](infra/README.md): Terraform, database, cost and permissions |
| Why was it done this way? | [Architecture decisions](docs/adr/) |
| What must the system do? | [Specifications](openspec/specs/) |
| What rules do AI agents follow here? | [CLAUDE.md](CLAUDE.md) |
