# Infrastructure

The Google Cloud resources of the marketplace, described with [Terraform](https://developer.hashicorp.com/terraform). Why Terraform: [ADR 0005](../docs/adr/0005-infrastructure-as-code-with-terraform.md).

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
| `terraform init` | Downloads the Google provider (the plugin that talks to Google Cloud) and connects to the state | No |
| `terraform plan` | Shows what would be created (`+`), changed (`~`) or deleted (`-`) | No |
| `terraform apply` | Makes those changes | **Yes** |

**The state** is Terraform's record of what it created. Without it, Terraform would try to create everything again. It lives in a private bucket, not in Git. Never edit it by hand.

When reading a plan, look first at its last line, `Plan: 3 to add, 0 to change, 0 to destroy`. Stop at any `destroy` or `must be replaced` that you did not expect: replacing a database deletes its data.

## Files

| File | Contents |
|---|---|
| `versions.tf` | Versions of Terraform and the provider, and where the state is |
| `variables.tf` | Values that can change: project and region |
| `apis.tf` | Google services that must be turned on |
| `network.tf` | Private network, and its connection to the network where Cloud SQL runs |
| `tests/` | Tests with a fake provider |
| `scripts/create-state-bucket.sh` | Creates the state bucket, once |

## Check a change

No Google account needed. CI runs the same checks.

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

3. Create the two local files and edit them with your project id and the bucket name. Git ignores both.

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

3. Apply exactly that plan, once Alexander has approved it.

   ```bash
   terraform apply change.tfplan
   ```

4. Run `terraform plan` again. It must say `No changes`.
5. Merge the PR (pull request).
