# Marketplace

The services of a marketplace, built to learn: [clean architecture](docs/glossary.md#clean-architecture "Organizing the code so that the business rules do not depend on the web, the database or a framework."), tests first, infrastructure as code and continuous delivery. Today there is one service, `order-service`, and it runs in Google Cloud.

## How it fits together

```mermaid
flowchart LR
    pr["Pull request"] --> ci{"CI<br/>4 checks"}
    ci -- "green, and merged<br/>to main" --> cd["Delivery<br/>publish, migrate, deploy"]
    subgraph gcp["Google Cloud"]
        run["order-service<br/>Cloud Run, private"] --> db[("PostgreSQL<br/>Cloud SQL")]
    end
    cd --> run
    caller(["Authorized caller"]) -- "POST /orders<br/>GET /orders<br/>GET /orders/{id}" --> run
```

A merge to `main` is the only step a person does: the rest is automatic. [How delivery works](docs/delivery.md).

## Services

| Service | What it does | Built with | Read |
|---|---|---|---|
| `order-service` | Creates, stores and reads orders | Java 21, [Spring Boot](docs/glossary.md#spring-boot "The framework that starts the service and connects its parts.") 4, PostgreSQL 18 | [Guide](order-service/README.md), [architecture](order-service/docs/architecture.md) |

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

The response has a `Location` header with the address of the order. Read it as the same buyer:

```bash
curl localhost:8080/orders/<order id> -H "X-Buyer-Id: buyer-1"
```

Or list all the orders of that buyer from the last three months:

```bash
curl localhost:8080/orders -H "X-Buyer-Id: buyer-1"
```

## I want to...

| Task | Where |
|---|---|
| Run the tests | [order-service guide](order-service/README.md#tests) |
| Call the API in production | [Service](infra/README.md#service) |
| Query the production database | [Query it](infra/README.md#query-it) |
| Find out why a delivery failed | [When a delivery fails](docs/delivery.md#when-a-delivery-fails) |
| Return to an earlier version | [order-service guide](order-service/README.md#return-to-an-earlier-version) |
| Write a [migration](docs/glossary.md#migration "A file with SQL that changes the structure of the database, such as adding a table or a column.") | [Rules for migrations](order-service/README.md#migrations) |
| Change the infrastructure | [Terraform, step by step](infra/README.md#change-the-infrastructure) |
| Know what it costs | [Cost](infra/README.md#cost) |

Production does not work from 00:00 until about 08:12, Bogotá time: the database stops at night to save money.

## Documentation

| Question | Document |
|---|---|
| How is it built? | [Architecture](order-service/docs/architecture.md): [C4](docs/glossary.md#c4 "A way to draw architecture in four levels of zoom: context, containers, components and code.") diagrams from the outside to the inside, and where it runs |
| What is in the database? | [Data model](order-service/docs/data-model.md) |
| What happens when an order is created? | [Create an order](order-service/docs/use-cases/create-order.md) |
| What happens when an order is read? | [Read one order](order-service/docs/use-cases/get-order.md) |
| What happens when a buyer lists their orders? | [List the orders of a buyer](order-service/docs/use-cases/list-orders.md) |
| How does a change reach production? | [Delivery](docs/delivery.md): [CI](docs/glossary.md#ci "Continuous Integration: automatic checks that say whether a change is correct."), deployment and GitHub settings |
| What does the infrastructure look like? | Diagrams of [everything in Google Cloud](order-service/docs/architecture.md#google-cloud) and of [the network](infra/README.md#network) |
| What is in Google Cloud? | [Infrastructure](infra/README.md): [Terraform](docs/glossary.md#terraform "The tool that creates the cloud resources from files that describe what must exist."), database, cost and permissions |
| Why was it done this way? | [Architecture decisions](docs/adr/), one [ADR](docs/glossary.md#adr "Architecture Decision Record: a short document that says what was decided and why.") each |
| What must the system do? | [Specifications](openspec/specs/) |
| What does this word mean? | [Glossary](docs/glossary.md) |
| What rules do AI agents follow here? | [CLAUDE.md](CLAUDE.md) |
