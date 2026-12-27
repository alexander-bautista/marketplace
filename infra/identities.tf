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

# --- The migration job: may only read the password of the user that changes the schema. ---

resource "google_service_account" "order_service_migrator" {
  account_id   = "order-service-migrator"
  display_name = "Migrations of order-service"

  depends_on = [google_project_service.iam]
}

resource "google_secret_manager_secret_iam_binding" "order_migrator_readers" {
  secret_id = google_secret_manager_secret.order_migrator.id
  role      = "roles/secretmanager.secretAccessor"
  members   = [google_service_account.order_service_migrator.member]
}

# --- Who can call the service. It has no login of its own, so Cloud Run refuses everyone else. ---

resource "google_cloud_run_v2_service_iam_binding" "order_service_callers" {
  name     = google_cloud_run_v2_service.order_service.name
  location = google_cloud_run_v2_service.order_service.location
  role     = "roles/run.invoker"
  members  = ["user:${var.developer_email}"]
}

# --- The delivery pipeline: uploads images, updates the service and its job, and starts the database. ---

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

# On this service and this job only. The role cannot change who has access to them.
resource "google_cloud_run_v2_service_iam_member" "github_deployer" {
  name     = google_cloud_run_v2_service.order_service.name
  location = google_cloud_run_v2_service.order_service.location
  role     = "roles/run.developer"
  member   = google_service_account.github_deployer.member
}

resource "google_cloud_run_v2_job_iam_member" "github_deployer" {
  name     = google_cloud_run_v2_job.order_service_migrations.name
  location = google_cloud_run_v2_job.order_service_migrations.location
  role     = "roles/run.developer"
  member   = google_service_account.github_deployer.member
}

# To deploy something that runs with an identity, Google asks for permission to use that identity.
resource "google_service_account_iam_member" "github_deployer_uses_runtime" {
  service_account_id = google_service_account.order_service_runtime.name
  role               = "roles/iam.serviceAccountUser"
  member             = google_service_account.github_deployer.member
}

resource "google_service_account_iam_member" "github_deployer_uses_migrator" {
  service_account_id = google_service_account.order_service_migrator.name
  role               = "roles/iam.serviceAccountUser"
  member             = google_service_account.github_deployer.member
}

# Google has no permission only to start a database: the one that exists also allows resizing it or making it public.
# So the pipeline runs the scheduled job that starts it, and reads the instance to know when it is ready.
resource "google_project_iam_custom_role" "database_starter" {
  role_id     = "databaseStarter"
  title       = "Database starter"
  description = "Run the scheduled jobs and read Cloud SQL instances"
  permissions = ["cloudscheduler.jobs.run", "cloudsql.instances.get"]

  depends_on = [google_project_service.iam]
}

resource "google_project_iam_member" "github_deployer_database_starter" {
  project = var.project_id
  role    = google_project_iam_custom_role.database_starter.name
  member  = google_service_account.github_deployer.member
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
