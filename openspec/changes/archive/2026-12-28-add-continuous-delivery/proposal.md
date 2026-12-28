# Proposal

## Why

The database, the image registry and the identities exist in Google Cloud, but `order-service` is not deployed: no image has been published and the database has no tables. Deploying by hand would be slow and easy to get wrong, above all the order of the steps: database, migrations, service.

## What Changes

- Every merge to `main` that changes `order-service` delivers it to production by itself, once all the CI (Continuous Integration) checks pass: publish the image, start the database if it is stopped, run the migrations, deploy.
- The image that is deployed is the same file that passed the checks. It is not built again.
- Migrations run as a separate job, with the `order_migrator` user, before the new version starts. The running service uses `order_app` and never migrates.
- If any step fails, the version that was running keeps serving.
- The service runs on Cloud Run. It scales to zero without traffic and to two instances at most, to protect the database and the cost.
- The API is private: `order-service` has no login yet, so only authorized Google accounts can call it.
- The pipeline gets the permissions to deploy, and nothing else.
- New ADR (Architecture Decision Record): `docs/adr/0008-continuous-delivery-to-cloud-run.md`.

## Capabilities

### New Capabilities
- `continuous-delivery`: how a change in `main` reaches production: when a delivery starts, the order of its steps, what happens when one fails, and how to go back to an earlier version.

### Modified Capabilities
- `gcp-infrastructure`: adds the running service (private, with a limit of instances), the identity that runs the migrations and the limits of the pipeline identity.
- `service-runtime`: the image can also run only the migrations and exit. This already works with configuration alone; the change makes it a tested contract.

## Impact

- `.github/workflows/ci.yml`: a delivery job, and CI runs on `main` are no longer cancelled halfway by the next merge.
- `infra/`: Cloud Run service, migration job, one identity, permissions, and their tests.
- `scripts/delivery/`: the two decisions of the pipeline that are worth testing: whether there is something to deliver, and starting the database.
- `order-service/`: a new check in `scripts/smoke-test-image.sh`, README and `docs/architecture.md`. No Java code changes.
- GitHub settings: an environment `production`, limited to `main`, with two values that must not appear in the public logs.
- Migrations: from now on each one must also work with the version that is already running (see design.md).
- Cost: expected to stay in the free tier of Cloud Run, so the total stays at about 7 to 8 USD per month.
- Delivery: three PRs (pull requests), after one with only this proposal, each within the size rule.

## Out of scope

- A login for the buyers or a public API. Opening the service to the internet needs that change first.
- Release versions, version tags and release notes (`adopt-release-process`). Images are identified by their commit.
- A staging environment, and the script that creates many orders through the API. Both stay noted for later changes.
- Gradual deployments with automatic return (canary): send a small part of the traffic to the new version, compare its errors and response times with the previous one, and go back without a person when it is worse. It needs metrics, alerts and enough traffic first, so the order is: metrics and alerts, the script that creates many orders, then this. Until then, only a version that does not start is stopped automatically.
- Applying Terraform from GitHub Actions: Alexander still approves each plan.
- Metrics, traces and alerts.
- Custom domain and load balancer.
