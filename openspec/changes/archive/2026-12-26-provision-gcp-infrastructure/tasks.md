# Tasks

The change ships in four PRs (pull requests), each within the project's size rule (400 changed lines as the target, 800 at most, tests included). Each PR leaves `main` green.

Tasks marked **(cloud)** change the Google Cloud project. They run only after Alexander has read the plan and approved it.

## PR 1: Foundations (Terraform, state, network, CI)

### 1. Terraform setup

- [x] 1.1 Write `infra/tests/network.tftest.hcl` with a mocked provider: the subnet for Cloud Run is `/26` or larger and the network does not create subnets automatically — verify: `terraform test` **fails** because the resources do not exist
- [x] 1.2 Add `infra/versions.tf`, `variables.tf`, `apis.tf` and `network.tf` (VPC, subnet, private services access), with `.example` files for the local values and the `.gitignore` entries — verify: `terraform fmt -check`, `terraform validate` and `terraform test` pass, and `git status` does not list the local value files
- [x] 1.3 Write `infra/scripts/create-state-bucket.sh` (private, versioned bucket; safe to run twice) — verify: `bash -n` passes and the script refuses to run without a project id
- [x] 1.4 Add the job "Validate infrastructure" to `.github/workflows/ci.yml`: format, `init -backend=false`, validate and test, with no credentials — verify: the job is green on the PR, and a badly formatted file in a temporary PR makes it fail
- [x] 1.5 Write `docs/adr/0005-infrastructure-as-code-with-terraform.md` and `infra/README.md`: what Terraform is, the init, plan and apply cycle, what the state is, and how to set up a machine — verify: every command in the README runs as written
- [x] 1.6 **(cloud)** Create the state bucket and apply — verify: a second `terraform plan` reports no changes

## PR 2: Separate database users in development and tests

### 2. Database users

- [x] 2.1 Write an integration test that connects as `order_app`: it reads and writes rows, and creating, altering or dropping a table is refused — verify: the test **fails** because the user does not exist
- [x] 2.2 Add `order-service/db/roles.sql` (roles `order_writer` and `order_reader`, default privileges, safe to run twice) and use both users in every Testcontainers test: Flyway as `order_migrator`, the service as `order_app` — verify: `./mvnw verify` passes, and running the file twice gives no error
- [x] 2.3 Use both users in `compose.yaml`, the `local` profile and `.env.example` — verify: with a new volume, `./mvnw spring-boot:run` reports readiness `UP`, the tables belong to `order_migrator` and the open connections of the service belong to `order_app`
- [x] 2.4 Write `docs/adr/0006-separate-database-users.md`, and update `order-service/README.md` (users, port, how to recreate the volume and that it deletes local data) and `order-service/docs/data-model.md` (who can do what) — verify: every command in the README runs as written, and `scripts/smoke-test-image.sh` still passes

## PR 3: Database

### 3. Database, users and schedule

- [x] 3.1 Write `infra/tests/database.tftest.hcl`: PostgreSQL 18, `ENTERPRISE`, `db-f1-micro`, no public address, encrypted connections only, deletion protection, disk limit, backup window inside the running hours, `order_app` with only `order_writer`, the developer with only `order_reader`, and the two schedules with their time zone and body — verify: `terraform test` **fails** because the resources do not exist
- [x] 3.2 Add `database.tf`: instance, `orders` database and `order_migrator`, with its password through write-only arguments into Secret Manager — verify: the instance tests pass
- [x] 3.3 Add `database_users.tf`: the script that runs `order-service/db/roles.sql`, then `order_app` with its secret, and the developer's Google account — verify: the user tests pass
- [x] 3.4 Add `schedule.tf`: the stop and start jobs and their identity with the custom role — verify: the schedule tests pass
- [x] 3.5 Write `docs/adr/0007-cloud-sql-private-and-stopped-at-night.md`, and add to `infra/README.md` how to start, stop and query the database, rotate a password, and the cost table — verify: the links resolve
- [x] 3.6 **(cloud)** Apply — verify: the instance has only a private address, no password is in the output of `terraform state pull`, and a second plan reports no changes
- [x] 3.7 **(cloud)** Check the permissions: the developer's `SELECT` with `gcloud sql instances execute-sql` works and an `UPDATE` is refused; `order_app` is a member of `order_writer` and not of `cloudsqlsuperuser` — verify: the results are in the PR
- [x] 3.8 **(cloud)** Run each scheduled job once by hand: the stop job stops the instance, a plan while it is stopped reports no changes, and the start job starts it again — verify: the roles and users that existed before the stop are there after the start
- [x] 3.9 Check the first real night — verify: the operations list of the instance shows a stop at 00:00 and a start at 08:00, Bogotá time

## PR 4: Registry and identities

### 4. Registry and identities

- [x] 4.1 Write `infra/tests/identities.tftest.hcl`: the federation condition includes the repository and `refs/heads/main`, the runtime identity can read only the password of `order_app`, and the registry keeps 5 images — verify: `terraform test` **fails** because the resources do not exist
- [x] 4.2 Add `registry.tf` and `identities.tf`, and the values the pipeline needs in `outputs.tf` — verify: `terraform test` passes
- [x] 4.3 **(cloud)** Apply — verify: a second plan reports no changes, an anonymous image download is denied, and the IAM (Identity and Access Management) policies of the secrets give the runtime identity only the password of `order_app`
- [x] 4.4 Check the federation with a temporary workflow — verify: a run on another branch is denied. The positive case on `main` is checked by the first run of `add-continuous-delivery`

### 5. Service docs

- [x] 5.1 Update `order-service/docs/architecture.md`: where the service will run, its database, its users and its secret, drawn from the code in the branch — verify: every resource in the section exists in `infra/`, and `openspec validate --all --strict` passes

## Workflow follow-up

- Open each PR as a draft. After the first green run of PR 1, Alexander adds "Validate infrastructure" to the required checks of the `main` ruleset.
- The change is archived in its own PR: PR 4 was merged before the cloud apply, and the last checks need the resources to exist.
