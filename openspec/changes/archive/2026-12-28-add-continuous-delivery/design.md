# Design

## Context

See proposal.md for why. What shapes the approach:

- `infra/` already creates the private network, the database, the registry, the identities and the federation with GitHub, which accepts only `main`. Terraform is applied by hand, with Alexander's approval.
- The database is stopped from 00:00 to 08:00, Bogotá time. The first real start took 11 and a half minutes.
- `db-f1-micro` accepts 25 connections and reserves 3 of them for administration (read from `pg_settings` on 2026-12-26). That leaves 22.
- `order-service` has no authentication: whoever reaches it can create orders.
- The repository is public, and so are the logs of GitHub Actions.
- Today a new push to `main` cancels the CI run in progress, which would be dangerous in the middle of a migration.

## Goals / Non-Goals

**Goals:**
- A delivery that can fail at any step without leaving production worse than before.
- Few parts, each one readable by someone new to delivery pipelines.

**Non-Goals:**
- A pipeline for several services. The second service is the moment to share it.

## Decisions

1. **Two owners, no overlap.** Terraform owns the configuration (memory, users, network, permissions) and the pipeline owns the version (the image). Terraform ignores changes to the image and to the commit label.
   - Terraform creates the service and the job with Google's public sample images, `hello` and `job` in `us-docker.pkg.dev/cloudrun/container`, so an empty project can still be created in one apply. The first delivery replaces them. `hello` answers `200` on every path, health checks included (checked locally), and `job` exits by itself.
   - *Alternatives:* the pipeline runs Terraform (it would need permission over everything), or `gcloud run deploy` with all the options (the configuration would have no plan and no tests).

2. **The delivery is the last job of the CI workflow**, in `ci.yml`. It runs only on a push to `main`, once all the checks pass.
   - PRs still cancel their older runs. On `main` nothing is cancelled: the next run waits, and GitHub keeps only the most recent one waiting.
   - A run whose commit is no longer the head of `main` skips the delivery, so running an old one again never deploys old code.
   - *Alternatives:* its own file, called from `ci.yml`: the secrets of the environment only reach a called workflow if it receives all the others too. Or a workflow that starts when CI finishes (`workflow_run`). It always runs with the permissions of `main`, even when a PR from a stranger's copy started it, so one missing condition would be a security hole.

3. **Build once.** The job that builds and tests the image saves it as a file of the run, kept for one day. The delivery loads that file, pushes it with the commit as its tag, and deploys it by digest, the fingerprint of its content.

4. **Compare with what is running.** `scripts/delivery/needs-delivery.sh` reads the `commit` label of the last version, if it became ready, and compares `order-service/` with it, leaving out `docs/` and Markdown files. If there is no label, or that version never became ready, it delivers. That is how a failed delivery stays pending.

5. **Steps of a delivery**, in this order:

   | Step | If it fails |
   |---|---|
   | 1. Is there something to deliver? | Production does not change |
   | 2. Publish the image | Production does not change |
   | 3. Start the database if it is stopped, and wait | Production does not change |
   | 4. Update the migration job to the new image, run it and wait | The previous version keeps serving |
   | 5. Update the service to the new image | The previous version keeps serving |

6. **Start the database through its schedule.** `scripts/delivery/start-database.sh` runs the existing `start-database` job and waits, up to 20 minutes, for the instance to be available. The pipeline needs only two permissions: run a scheduled job and read the instance.
   - *Alternative:* change the instance directly. Google has no permission only to start it, so the pipeline could also resize it or give it a public address.
   - The same permission also allows running `stop-database`. Accepted: the data is kept.

7. **Migrations: a Cloud Run job with the same image.** `SPRING_MAIN_WEB_APPLICATION_TYPE=none` makes the image migrate, check that the schema matches the code, and exit. Checked locally on 2026-12-26 with 512 MB: exit 0 in 4 seconds on an empty database, and exit 1 with a wrong password. No Java code changes.
   - The job connects as `order_migrator`, runs as the new identity `order-service-migrator`, has a limit of 10 minutes and does not retry: a failed migration needs a person.
   - The service runs with `SPRING_FLYWAY_ENABLED=false`.
   - *Alternatives:* the Flyway image (a second version of Flyway to keep in step, and the migrations would have to be copied into it), or migrating on startup (the service would need the user that can change the schema).

8. **Migrations must work with the previous version too.** Between steps 4 and 5 the old code runs on the new schema, and it stays that way if step 5 fails. So a change that breaks the old code goes in two deliveries: first add, later remove. For example, to rename a column: add the new one and write both; in a later delivery, drop the old one.
   - This is what makes returning to the previous version safe, because migrations are never undone. The rule goes in ADR 0008 and in the service README.

9. **Private API.** Cloud Run checks the caller's Google identity before the request reaches the service. The developer's account may call it; `gcloud run services proxy` opens it on `localhost` for `curl` or Postman.
   - It is also a cost decision: two instances busy all month would cost about 140 USD, and with a public address anyone could cause that.
   - *Alternative:* public. It needs a login and a limit of requests first.

10. **Size.** 1 vCPU, 1 GiB, from 0 to 2 instances, compute charged only during requests, extra CPU at startup. The connection pool goes from 10 to 5, through `SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE`: two versions at once use 2 × 2 × 5 = 20 of the 22 connections. The job uses 2, and it runs before the new version starts.
    - *Alternative:* one instance always on, which avoids the slow first request and costs money every hour.

11. **Health checks**, with the endpoints that already exist:

    | Check | Path | Effect |
    |---|---|---|
    | Startup | `/actuator/health/readiness` | The new version gets traffic only when it reaches the database |
    | Readiness | `/actuator/health/readiness` | An instance without database stops getting requests |
    | Liveness | `/actuator/health/liveness` | A blocked instance is replaced |

12. **Connection to the database.** Service and job reach the private address through the `cloud-run` subnet, with `sslmode=require`. Only traffic to private addresses goes through that network. The password arrives as an environment variable that Cloud Run fills from Secret Manager; it is never a plain value in the configuration.

13. **Permissions of `github-deployer`.** `roles/run.developer` only on this service and this job, permission to use the two identities they run as, and a custom role with `cloudscheduler.jobs.run` and `cloudsql.instances.get`. The writer role on the registry already exists. None of them lets it change permissions.

14. **GitHub environment `production`**, which only `main` can use. It holds the project id and the name of the identity provider as secrets. They are not passwords, but as secrets GitHub hides them in the public logs. It also gives a list of deployments. Actions from third parties are pinned by commit, as in CI.

15. **Tests.** `terraform test` covers what is unsafe or expensive: private service, instances, pool, secrets, identities and permissions. The two scripts are tested with a fake `gcloud`, in CI. The smoke test covers "migrate and exit". What needs the real cloud is checked after each apply and in the first delivery, with the results in the PR.

## Risks / Trade-offs

- [The first request after a quiet period waits for Java to start, probably 10 to 20 seconds] → Accepted for a learning environment; the first delivery measures it.
- [From 00:00 to about 08:12 the service answers with an error] → Accepted with ADR 0007.
- [A merge at night starts the database, which then runs until the next midnight] → Less than 0.10 USD. Merges that only change documentation do not start it.
- [A delivery just before midnight meets the nightly stop] → It fails and the previous version stays. Each migration runs in a transaction, so it is applied completely or not at all. Running the delivery again starts the database.
- [Whoever can merge to `main` can deploy code that reads both database passwords, although the pipeline cannot read them directly] → Only Alexander merges, and `main` requires the checks.
- [`sslmode=require` encrypts but does not verify the server's certificate] → The traffic stays inside the private network.
- [An apply of Terraform and a delivery at the same time] → Do not merge while an apply is running; the README says so.
- [The registry keeps 5 images, so an older version cannot be deployed again directly] → Revert the commit, which builds it again.

## Migration Plan

1. PR 1 creates the service and the job with the sample image. It is applied before the merge, like the previous ones.
2. PR 2 publishes the image after a merge. It proves that `main` gets credentials, which is still unchecked.
3. PR 3 adds the remaining steps. Its own merge is the first real delivery.

To go back: `gcloud run services update-traffic` sends the traffic to the previous version at once. A merge that does not change the service leaves it there. The next delivery sends the traffic to its new version, once it is ready. Terraform ignores the traffic, so an apply does not undo the return.

## Findings from the first apply

Checked on 2026-12-26, acting as `github-deployer`:

- `roles/run.developer` on the job is enough to run it and wait for its result.
- On the service, it is enough to change the image and the label together. Listing versions is denied (`run.revisions.list`), but it is not needed: the service itself says which version is the last one, whether it became ready, and its label. So the pipeline gets no other permission.

## Results in production

First delivery, 2026-12-26: 2 minutes and 22 seconds with the database already running. It applied migration 1 as `order_migrator` and deployed the digest that CI had tested. An order created through the API was in the database, the same request again did not create another one, and an anonymous request got `403`. The public log had no project id, project number or credentials.

Failure and return, 2026-12-28, with a request to the API every second:

| Check | Result |
|---|---|
| Deploy an image that exits at once | Failed in 6 seconds; the previous version kept 100% of the traffic |
| `needs-delivery.sh` after that failure | `true`: a failed delivery stays pending |
| Return to the previous version with the command of the README | 27 seconds; the requests were answered by that version |
| `needs-delivery.sh` and a Terraform plan while the traffic was on it | `false` and no changes: neither undoes the return |
| All the requests during both checks | 79, all of them `200` |

- The first request after a quiet period took between 13 and 18 seconds.
- Changing the version does not cut the service, but one request took 10 seconds while an instance started.
