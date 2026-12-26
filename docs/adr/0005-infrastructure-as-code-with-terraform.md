# ADR 0005: Infrastructure as code with Terraform

- **Status:** Accepted
- **Date:** 2026-12-22
- **Change:** `openspec/changes/archive/2026-12-26-provision-gcp-infrastructure`

## Context

order-service needs a network, a database, an image registry, secrets and identities in Google Cloud. Creating them by hand in the console leaves no record of what exists or why, cannot be reviewed in a PR (pull request) and is hard to repeat. The project has one maintainer, who is new to infrastructure tools, and a budget of 20 USD per month.

## Decision

1. Terraform describes every Google Cloud resource, in `infra/`. The exceptions are the bucket with Terraform's state, which must exist first, and the billing budget.
2. One root module, split into files by topic. No modules of our own until there is a second environment.
3. The state lives in a private, versioned Cloud Storage bucket. Secrets must never reach it.
4. Terraform and the Google provider are pinned, and `.terraform.lock.hcl` is committed.
5. CI (Continuous Integration) checks format, validity and tests with a fake provider. It has no access to Google Cloud.
6. A person reads each plan and applies it from their machine, from the PR's branch, before the merge.

## Consequences

- Each infrastructure change is reviewed like code, and `terraform plan` shows its effect before it happens.
- A change made by hand in the console shows up in the next plan as a difference.
- The tests catch unsafe or expensive settings, but not what only Google can refuse, such as a missing permission. That appears at the apply.
- Nothing forces an apply after a merge. Applying before the merge keeps `main` equal to what exists.
- Whoever can read the state bucket can see how everything is configured, so access to it is restricted.

## Alternatives considered

- **`gcloud` scripts.** Nothing new to learn, but no preview of a change and no way to detect manual changes.
- **OpenTofu.** An open-source fork, mostly compatible. Smaller community and fewer learning resources; moving to it later is possible.
- **Pulumi.** Infrastructure in a general-purpose language, Java included. More concepts to learn at once.
