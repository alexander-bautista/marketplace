# Tasks

The change ships in three PRs (pull requests), after one with only this proposal, each within the project's size rule (400 changed lines as the target, 800 at most, tests included). Each PR leaves `main` green.

Tasks marked **(cloud)** change the Google Cloud project, and tasks marked **(github)** change the settings of the repository. They run only after Alexander approves them.

## PR 1: Service and migration job in Google Cloud

### 1. Infrastructure

- [x] 1.1 Write `infra/tests/service.tftest.hcl`: no public access, from 0 to 2 instances, pool of 5, Flyway off in the service, the three health checks, private network, passwords only from Secret Manager, a different identity and user for the job, no retries, and the exact permissions of the pipeline — verify: `terraform test` **fails** because the resources do not exist
- [x] 1.2 Add `infra/service.tf` with the service and the migration job, and the Cloud Run API in `apis.tf` — verify: their tests pass, and a public service or a password as a plain value makes a test fail
- [x] 1.3 Add to `infra/identities.tf` the identity `order-service-migrator`, the reader of its secret, the permissions of `github-deployer` and the developer's access to the service — verify: all the infrastructure tests pass
- [x] 1.4 Update `infra/README.md` (files, identities, cost, how to call the private service) and the "Google Cloud" section of `order-service/docs/architecture.md` — verify: every command runs as written and every resource in the diagram exists in `infra/`
- [x] 1.5 **(cloud)** Apply — verify: a second plan reports no changes, an anonymous request gets `403`, the developer reaches the sample page, and each identity reads only its own password
- [x] 1.6 **(cloud)** Check the permissions of `github-deployer`: it can run the job and wait for it, and cannot change the database instance or who can call the service — verify: the results are in the PR

## PR 2: Publish the tested image

### 2. Image

- [x] 2.1 Add "migrate and exit" to `order-service/scripts/smoke-test-image.sh`: empty database, nothing to apply and refused credentials — verify: the new checks pass with the current image, and **fail** when the variable that turns off HTTP is removed
- [ ] 2.2 Change `ci.yml` so that runs on `main` are never cancelled and the tested image is saved as a file of the run — verify: a second push to a PR still cancels the first run, and after the merge the run on `main` has the file
- [x] 2.3 **(github)** Create the environment `production`, limited to `main`, with its two secrets — verify: `gh api` shows the branch limit and the names of the secrets
- [ ] 2.4 Add the job "Publish image" to `ci.yml`, only on a push to `main`: get credentials, load the image and push it with the commit as its tag — verify: on the PR the job appears as skipped
- [ ] 2.5 After the merge, check the first publication — verify: the image is in the registry with the digest of the tested one, an anonymous download is denied, and the log does not show the project id

## PR 3: Migrate and deploy

### 3. Delivery

- [ ] 3.0 **(cloud)** Give `github-deployer` the read permission on versions it needs to see the running commit (see the findings in design.md) — verify: acting as that identity, the label can be read, and a new plan reports no changes
- [ ] 3.1 Write `scripts/delivery/test.sh` with a fake `gcloud`: only documentation changed, service changed, nothing deployed yet, database running, stopped, and one that never starts — verify: it **fails** because the scripts do not exist
- [ ] 3.2 Add `needs-delivery.sh` and `start-database.sh`, and run their tests in CI — verify: the tests pass on the PR
- [ ] 3.3 Complete the job, now "Deliver": skip when the commit is not the head of `main` or there is nothing to deliver, start the database, run the migration job and update the service with the commit as a label — verify: the job is skipped on the PR and the order of the steps is the one in design.md
- [ ] 3.4 Write `docs/adr/0008-continuous-delivery-to-cloud-run.md`, and update `order-service/README.md` (what happens after a merge, the rule for migrations, how to go back), `order-service/docs/data-model.md` (who runs the migrations) and `order-service/docs/architecture.md` (the steps of a delivery) — verify: the links resolve and `openspec validate --all --strict` passes
- [ ] 3.5 After the merge, check the first delivery — verify: the migration history has version 1, an order created through the API is in the database, the image has the digest of the tested one, a new Terraform plan reports no changes, and the log shows no private values
- [ ] 3.6 **(cloud)** Check the failures and the way back: a version that does not become ready leaves the previous one serving, and the documented command returns to an earlier version — verify: the results are in the closing PR

## Workflow follow-up

- Open each PR as a draft. Alexander reviews and merges.
- Tasks 2.5, 3.5 and 3.6 need a merge first. Their results go in the next PR; the last one, only documentation, archives the change.
