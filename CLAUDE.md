# Marketplace

Monorepo of marketplace services. order-service is Java 21 + Spring Boot 4 with PostgreSQL (Flyway).
Work is spec-driven with OpenSpec: project rules are in `openspec/config.yaml`, current specs in `openspec/specs/`, architecture decisions (ADRs, Architecture Decision Records) in `docs/adr/`.
Write everything in the repository in English: code, comments, specs, docs, commit messages and PR (pull request) descriptions.

## Service documentation

Each service keeps its docs next to its code, with diagrams in Mermaid:

```
<service>/docs/
  architecture.md        # context, containers and components (C4 levels 1 to 3), domain class diagram, runtime and Google Cloud
  data-model.md          # ER (entity relationship) diagram, constraints, domain-to-column mapping
  use-cases/<name>.md    # sequence diagram (including error paths), outcomes table, key rules
```

Keep them current in the same PR as the code change:

- A new or changed use case creates or updates `docs/use-cases/<name>.md`. Add a state diagram only when the use case changes the order states.
- A change to layers, ports, adapters or the domain model updates `docs/architecture.md`.
- A new Flyway migration updates `docs/data-model.md`. The migrations are the source of truth, not the JPA (Java Persistence API) entities.
- A change to the checks, the delivery steps or the GitHub settings updates `docs/delivery.md`.
- The root `README.md` is one page: it links to the documents and does not repeat them. A new service or document gets its link there.
- A new technical term or abbreviation gets an entry in `docs/glossary.md`. Its first mention in each guide links there, with the first sentence of the definition as the link title, which GitHub shows as a tooltip. ADRs and specs are not linked.
- Draw diagrams from the code in the branch, not from PR descriptions or specs.
- One service owns its tables (database per service). Cross-service views, such as a context map, go in the root `docs/` once there is more than one service.

## Way of working

One feature is one branch. Alexander approves each stage before the next one starts, and until stage 5 everything stays local:

1. **Branch**: a new one from `main`.
2. **Proposal**: `proposal.md` and the specs. Stop for review.
3. **Plan**: `design.md` and `tasks.md`, with an estimate of the lines of each PR. Stop for review.
4. **Code**, with its tests and documentation. Stop for review.
5. **PR**, when Alexander asks for it. It carries the proposal, the plan and the code together: there is no separate PR for documents.
6. **Archive** the change as the last commit of the PR, once the code is approved.
7. **Merge**, by Alexander.

A PR has at most 800 changed lines of code and tests, with 400 as the target. Documents do not count. When the estimate is larger, the feature ships in several PRs and stages 4, 5 and 7 repeat: the proposal and the plan go in the first PR, and the archive in the last one.

Agents open pull requests as drafts (`gh pr create --draft`) and never merge them.
