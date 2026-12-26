# A service account is an identity for a program instead of a person. Each one gets only what it needs.

# --- The running service: may only read its own database password. ---

resource "google_service_account" "order_service_runtime" {
  account_id   = "order-service-runtime"
  display_name = "order-service on Cloud Run"

  depends_on = [google_project_service.iam]
}

# A "binding" is the complete list: Terraform removes any other reader added by hand.
resource "google_secret_manager_secret_iam_binding" "order_app_readers" {
  secret_id = google_secret_manager_secret.order_app.id
  role      = "roles/secretmanager.secretAccessor"
  members   = [google_service_account.order_service_runtime.member]
}

# --- The delivery pipeline: may only upload images. The permission to deploy comes with add-continuous-delivery. ---

resource "google_service_account" "github_deployer" {
  account_id   = "github-deployer"
  display_name = "Delivery pipeline in GitHub Actions"

  depends_on = [google_project_service.iam]
}

resource "google_artifact_registry_repository_iam_member" "github_deployer" {
  repository = google_artifact_registry_repository.marketplace.name
  location   = google_artifact_registry_repository.marketplace.location
  role       = "roles/artifactregistry.writer"
  member     = google_service_account.github_deployer.member
}

# --- How GitHub becomes github-deployer without a stored key (Workload Identity Federation). ---
# GitHub signs a token that says which repository and branch a workflow runs on.
# Google checks the signature and the condition below, and answers with credentials that expire.

resource "google_iam_workload_identity_pool" "github" {
  workload_identity_pool_id = "github"
  display_name              = "GitHub Actions"

  depends_on = [google_project_service.iam]
}

resource "google_iam_workload_identity_pool_provider" "github" {
  workload_identity_pool_id          = google_iam_workload_identity_pool.github.workload_identity_pool_id
  workload_identity_pool_provider_id = "github-actions"
  display_name                       = "GitHub Actions"

  # Without this condition, any repository on GitHub could ask for credentials.
  attribute_condition = "assertion.repository == \"${var.github_repository}\" && assertion.ref == \"refs/heads/main\""

  attribute_mapping = {
    "google.subject"       = "assertion.sub"
    "attribute.repository" = "assertion.repository"
  }

  oidc {
    issuer_uri = "https://token.actions.githubusercontent.com"
  }
}

resource "google_service_account_iam_member" "github_deployer" {
  service_account_id = google_service_account.github_deployer.name
  role               = "roles/iam.workloadIdentityUser"
  member = join("/", [
    "principalSet://iam.googleapis.com", google_iam_workload_identity_pool.github.name,
    "attribute.repository", var.github_repository,
  ])

  depends_on = [google_project_service.sts, google_project_service.iam_credentials]
}
