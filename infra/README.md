# Infrastructure

The Google Cloud resources of the marketplace, described with [Terraform](https://developer.hashicorp.com/terraform). Why [Terraform](../docs/glossary.md#terraform "The tool that creates the cloud resources from files that describe what must exist."): [ADR 0005](../docs/adr/0005-infrastructure-as-code-with-terraform.md).

Two diagrams show the result: [everything it creates](../order-service/docs/architecture.md#google-cloud), and [the network](#network) in detail.

## Terraform in five minutes

You write files that say **what should exist**. Terraform compares them with what exists and makes the difference. You never write the steps.

```hcl
resource "google_compute_network" "marketplace" {
  name                    = "marketplace"
  auto_create_subnetworks = false
}
```

This reads: "there is a network called `marketplace`". `google_compute_network` is the type of resource, and the second `marketplace` is the name other files use to refer to it.

| Command | What it does | Changes the cloud? |
|---|---|---|
| `terraform init` | Downloads the [Google provider](../docs/glossary.md#provider "The plugin that lets Terraform talk to a platform, such as Google Cloud.") (the plugin that talks to Google Cloud) and connects to the state | No |
| `terraform plan` | Shows what would be created (`+`), changed (`~`) or deleted (`-`) | No |
| `terraform apply` | Makes those changes | **Yes** |

**[The state](../docs/glossary.md#state "The record Terraform keeps of what it created.")** is Terraform's record of what it created. Without it, Terraform would try to create everything again. It lives in a private bucket, not in Git. Never edit it by hand.

When reading a [plan](../docs/glossary.md#plan "The list of what Terraform would create, change or delete, before doing it."), look first at its last line, `Plan: 3 to add, 0 to change, 0 to destroy`. Stop at any `destroy` or `must be replaced` that you did not expect: replacing a database deletes its data.

## Files

| File | Contents |
|---|---|
| `versions.tf` | Versions of Terraform and the provider, and where the state is |
| `variables.tf` | Values that can change: project, region, developer account and password versions |
| `apis.tf` | Google services that must be turned on |
| `network.tf` | Private network, and its connection to the network where [Cloud SQL](../docs/glossary.md#cloud-sql "The service of Google that manages our PostgreSQL: the server, its backups and its updates.") runs |
| `database.tf` | The PostgreSQL server and the `orders` database |
| `database_users.tf` | Database users, their roles and their passwords |
| `schedule.tf` | Nightly stop and morning start |
| `registry.tf` | Private store for the container images |
| `service.tf` | `order-service` on [Cloud Run](../docs/glossary.md#cloud-run "The service of Google that runs our image."), and the job that migrates its database |
| `identities.tf` | What the service, the [migrations](../docs/glossary.md#migration "A file with SQL that changes the structure of the database, such as adding a table or a column.") and [GitHub Actions](../docs/glossary.md#github-actions "The machines of GitHub that run our checks and deliveries.") may do, and who can call the service |
| `outputs.tf` | Values the delivery pipeline needs: `terraform output` shows them |
| `tests/` | Tests with a fake provider |
| `scripts/create-state-bucket.sh` | Creates the state bucket, once |

## Check a change

No Google account needed. [CI](../docs/glossary.md#ci "Continuous Integration: automatic checks that say whether a change is correct.") runs the same checks.

```bash
cd infra
terraform init -backend=false
terraform fmt -recursive
terraform validate
terraform test
```

## Set up a machine

1. Install the tools and sign in. The second login is the one Terraform uses.

   ```bash
   brew tap hashicorp/tap
   brew install hashicorp/tap/terraform
   gcloud auth login
   gcloud auth application-default login
   ```

2. Create the state bucket. Only the first time in a project; running it again is safe.

   ```bash
   cd infra
   scripts/create-state-bucket.sh <project-id>
   ```

3. Create the two local files and edit them with your project id, your Google account and the bucket name. Git ignores both.

   ```bash
   cp terraform.tfvars.example terraform.tfvars
   cp backend.hcl.example backend.hcl
   ```

4. Connect to the state.

   ```bash
   terraform init -reconfigure -backend-config=backend.hcl
   ```

## Change the infrastructure

1. Edit the files in a branch and run the checks above.
2. Save the plan and read it.

   ```bash
   terraform plan -out=change.tfplan
   ```

3. Apply exactly that plan, once Alexander has approved it. Changes to database users or roles need the database running.

   ```bash
   terraform apply change.tfplan
   ```

4. Run `terraform plan` again. It must say `No changes`. The first time Cloud Run is turned on in a project, creating the service can fail with `internal error`, because Google is still preparing its permissions. Wait a minute, plan again and apply.
5. Merge the [PR](../docs/glossary.md#pr "Pull request: a proposed change that is reviewed and checked before it enters main.") (pull request).

## Network

How a request reaches the database. Everything here is in `us-central1`.

```mermaid
flowchart LR
    caller(["Developer,<br/>from the Internet"])
    github(["GitHub Actions"])
    subgraph google["Cloud Run"]
        run["Service<br/>order-service"]
        job["Migration job"]
    end
    subgraph vpc["Our network: marketplace"]
        subnet["Subnet cloud-run<br/>10.10.0.0/26"]
    end
    subgraph services["Network owned by Google"]
        db[("Cloud SQL<br/>10.20.0.0/20<br/>no public address")]
    end
    caller -- "HTTPS, with a<br/>Google account" --> run
    github -- "starts it through<br/>the Google API" --> job
    run -- "takes a private<br/>address" --> subnet
    job -- "takes a private<br/>address" --> subnet
    subnet -- "peering,<br/>encrypted connection" --> db
```

- **The database cannot be reached from the Internet.** It has only a private address, from the range `10.20.0.0/20`. Cloud SQL runs in a network owned by Google, and a [peering](../docs/glossary.md#peering "A private connection between two networks, so they can talk without the Internet.") connects it to our [VPC](../docs/glossary.md#vpc "Virtual Private Cloud: a private network of our own inside Google Cloud, closed to the Internet.").
- **Cloud Run runs outside our network.** Each instance takes an address from the [subnet](../docs/glossary.md#subnet "A part of a network, with its own range of addresses.") `cloud-run` to enter it. Only traffic to private addresses goes this way.
- **The service has a public address, but it is not open.** Cloud Run refuses callers without permission before the request reaches our code.
- **[Queries with `gcloud`](#query-it) do not use this path.** They go through the Google API, which checks your account.

## Database

PostgreSQL 18, with no public address ([ADR 0007](../docs/adr/0007-cloud-sql-private-and-stopped-at-night.md)). It stops at 00:00 and starts at 08:00, Bogotá time.

### Query it

With your Google account and no password. You can only read, and the database must be running.

```bash
gcloud sql instances execute-sql marketplace --database=orders --sql="SELECT count(*) FROM orders"
```

### Start or stop it by hand

In the first test, stopping took about 4 minutes and starting about 10, so in the morning the database is ready around 08:10. The next scheduled stop or start still happens.

```bash
gcloud sql instances describe marketplace --format="value(state,settings.activationPolicy)"
gcloud sql instances patch marketplace --activation-policy=ALWAYS   # start
gcloud sql instances patch marketplace --activation-policy=NEVER    # stop
```

### Passwords

Terraform generates them and stores them only in [Secret Manager](../docs/glossary.md#secret-manager "The service of Google that stores the passwords and controls who can read them."). Normal applies never change them. To rotate one, increase its version in `variables.tf` (`order_app_password_version` or `order_migrator_password_version`) and apply. After rotating the one of `order_app`, redeploy the service.

### Cost

Published prices for `us-central1`, read on 2026-12-22, in USD per month:

| Resource | Calculation | Cost |
|---|---|---|
| Database instance | 16 h a day, about 487 h at 0.0105 | 5.11 |
| Database disk | 10 GB at 0.17, also while stopped | 1.70 |
| Backups | about 0.08 per GB used | under 1 |
| Cloud Run | no instances without traffic; expected to stay in the free tier | 0 |
| [Cloud Scheduler](../docs/glossary.md#cloud-scheduler "The service of Google that runs tasks at a fixed time.") | 2 jobs, 3 free per billing account | 0 |
| [Artifact Registry](../docs/glossary.md#artifact-registry "The private store of Google where our images are kept.") | 0.5 GB free, then about 0.10 per GB | under 0.10 |
| Cloud Logging | 50 GiB free per project | 0 |
| Secret Manager and state bucket | a few operations and kilobytes | cents |
| **Total** | | **about 7 to 8** |

## Service

`order-service` runs on Cloud Run, with no instances while nobody uses it and two at most. Terraform owns its configuration and the delivery pipeline owns its version, so an apply never changes the version that is running. In a new project it shows a sample page from Google until the first delivery. Do not merge to `main` while an apply is running.

It is private, because it has no login of its own: only the developer's Google account can call it. This command opens it on your machine while it runs, and adds your identity to each request. It needs one extra component, installed once:

```bash
gcloud components install cloud-run-proxy
gcloud run services proxy order-service --region us-central1 --port 8081
curl http://localhost:8081/actuator/health   # in another terminal
```

## Identities

| Identity | Used by | May do |
|---|---|---|
| `order-service-runtime` | The service on Cloud Run | Read the password of `order_app` |
| `order-service-migrator` | The migration job | Read the password of `order_migrator` |
| `github-deployer` | GitHub Actions, only from `main` of this repository | Upload images, update the service and its job, run the scheduled jobs and read the database instance |
| `database-scheduler` | The nightly stop and morning start | Read and update Cloud SQL instances |

GitHub has no stored key. It proves which repository and branch a workflow runs on, and Google answers with credentials that expire ([Workload Identity Federation](../docs/glossary.md#workload-identity-federation "How GitHub enters Google Cloud without a password: it proves who it is and gets credentials that expire.")).

## Logs

When a scheduled stop or start did not happen, look here first:

```bash
gcloud logging read 'resource.type="cloud_scheduler_job"' --freshness=1d --format="table(timestamp,resource.labels.job_id,severity,httpRequest.status)"
```
