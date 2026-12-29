# From a pull request to production

How a change is checked and how it reaches production. The reasons are in [ADR 0008](adr/0008-continuous-delivery-to-cloud-run.md) (Architecture Decision Record).

Two words that are easy to mix up:

- **[CI](glossary.md#ci "Continuous Integration: automatic checks that say whether a change is correct.") (Continuous Integration)** answers "is this change correct?". It runs in every [PR](glossary.md#pr "Pull request: a proposed change that is reviewed and checked before it enters main.") (pull request) and again after the merge.
- **[CD](glossary.md#cd "Continuous Delivery: putting a change in production automatically once its checks pass.") (Continuous Delivery)** puts the change in production. It runs only after a merge to `main`.

Both are in one file, [ci.yml](../.github/workflows/ci.yml).

```mermaid
flowchart TB
    subgraph ci["CI: in every PR, and again on main"]
        direction LR
        tests["Build and test"]
        image["Build container image"]
        infra["Validate infrastructure"]
        specs["Validate OpenSpec"]
    end
    ci -- "all green, only on main" --> needed{"Did order-service<br/>change?"}
    needed -- "no" --> stop(["Done, nothing deployed"])
    needed -- "yes" --> publish["1. Publish the tested image"]
    publish --> start["2. Start the database,<br/>if it is stopped"]
    start --> migrate["3. Run the migrations"]
    migrate --> deploy["4. Deploy"]
    deploy --> live(["The new version gets the traffic<br/>once it is ready"])
```

## CI: the four checks

All of them are required: without them in green, GitHub does not allow the merge.

| Check | What it proves |
|---|---|
| Build and test (order-service) | It compiles, and the unit, architecture and integration tests pass, with a real PostgreSQL |
| Build container [image](glossary.md#image "A package with the program and all it needs to run.") | The image starts, migrates, answers its [health checks](glossary.md#health-check "A question the platform asks the service from time to time to know whether it works."), stops cleanly and holds no credentials |
| Validate infrastructure | The [Terraform](glossary.md#terraform "The tool that creates the cloud resources from files that describe what must exist.") code is valid and safe, and the delivery scripts decide correctly. It never contacts Google Cloud |
| Validate [OpenSpec](glossary.md#openspec "The tool we use to write what the system must do before writing the code.") | The specifications are well formed |

After the merge the same checks run again, because `main` may have other changes that the PR did not have. The image built in that run is the one that is deployed.

A fifth workflow, [PR Agent](../.github/workflows/pr-agent.yml), asks an AI (Gemini) to review each PR when it leaves draft. It comments and never blocks. It can be wrong: check what it says.

## CD: the job "Deliver"

"Did order-service change?" compares with the version that is running, not with the previous commit. That way a failed delivery stays pending until one works. Documentation, specs and Terraform do not count. Terraform is applied by hand: [Change the infrastructure](../infra/README.md#change-the-infrastructure).

With the database running, the first delivery took 2 minutes and 22 seconds. Starting the database adds about 12 minutes.

### When a delivery fails

The version that was running keeps serving, whatever the step. Open the run in the [Actions tab](https://github.com/alexander-bautista/marketplace/actions) and look for the step in red:

| Step in red | Usual cause | What to do |
|---|---|---|
| Sign in to Google Cloud | The secrets of the environment, or the identity in `infra/identities.tf` | Compare them with the settings below |
| Start the database | It took more than 20 minutes, or it met the stop at 00:00 | Look at its [state](../infra/README.md#start-or-stop-it-by-hand) and run the job again |
| Migrate the database | An error in the [migration](glossary.md#migration "A file with SQL that changes the structure of the database, such as adding a table or a column.") | Read the [log of the job](../order-service/README.md#migrations) and fix it in another PR |
| Deploy the service | The new version does not start, or does not reach the database | Read the log of the service, below, and fix it in another PR |

```bash
gcloud logging read 'resource.type="cloud_run_revision"' --freshness=1h --order=asc --format="value(timestamp,textPayload)"
```

To run it again, use "Re-run failed jobs" in that same run. After one day use "Re-run all jobs": the tested image is kept only for that time. If `main` already has a newer commit, the run skips the delivery, because the newer one includes it.

A version that starts but has a defect is not detected automatically. [Return to the earlier one](../order-service/README.md#return-to-an-earlier-version) with one command.

## Settings in GitHub

These are set by hand on the website, so they are not in the code. If you change one, update this list.

| Where | Setting |
|---|---|
| Settings → Rules → Rulesets → `main` | The four checks are required. `main` cannot be deleted or rewritten, and its history is linear, so PRs are merged with squash or rebase |
| Settings → Environments → `production` | Only `main` can use it. Secrets: `GCP_PROJECT_ID` and `GCP_IDENTITY_PROVIDER` |
| Settings → Secrets → Actions | `GEMINI_API_KEY`, for PR Agent |

An environment in GitHub is not a server. It is a set of secrets with a rule about who can use them, and a [history of deployments](https://github.com/alexander-bautista/marketplace/deployments).

The two secrets of `production` are not passwords. The repository is public, and so are its logs: as secrets, GitHub hides them there.

## No stored keys

GitHub has no password for Google Cloud. Each run proves who it is:

```mermaid
sequenceDiagram
    participant J as Job "Deliver"
    participant H as GitHub
    participant G as Google Cloud
    J->>H: Who am I?
    H-->>J: Signed token: this repository, branch main
    J->>G: Here is the token
    G->>G: Is it this repository and main?
    alt yes
        G-->>J: Credentials of github-deployer, for a short time
    else any other branch or repository
        G-->>J: Denied
    end
```

What `github-deployer` may do is in [Identities](../infra/README.md#identities).
