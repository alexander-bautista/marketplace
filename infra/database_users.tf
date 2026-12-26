# Who can do what in the database: ADR 0006.
#
# "ephemeral" values and arguments that end in "_wo" (write-only) never reach Terraform's state.
# Terraform generates a new value on every run, but sends it only when the version next to it changes.

# --- order_migrator: Flyway. Owns the tables. ---

ephemeral "random_password" "order_migrator" {
  length  = 32
  special = false
}

# With no role given, Cloud SQL grants cloudsqlsuperuser. This user needs it to create the roles below.
resource "google_sql_user" "order_migrator" {
  name                = "order_migrator"
  instance            = google_sql_database_instance.marketplace.name
  password_wo         = ephemeral.random_password.order_migrator.result
  password_wo_version = var.order_migrator_password_version
}

# For the migration job. Cloud Run cannot read regional secrets.
resource "google_secret_manager_secret" "order_migrator" {
  secret_id = "order-migrator-db-password"

  replication {
    auto {}
  }

  depends_on = [google_project_service.secret_manager]
}

resource "google_secret_manager_secret_version" "order_migrator" {
  secret                 = google_secret_manager_secret.order_migrator.id
  secret_data_wo         = ephemeral.random_password.order_migrator.result
  secret_data_wo_version = var.order_migrator_password_version
}

# The same password again, for the script below: it can only read regional secrets.
resource "google_secret_manager_regional_secret" "order_migrator" {
  secret_id = "order-migrator-db-password"
  location  = var.region

  depends_on = [google_project_service.secret_manager]
}

resource "google_secret_manager_regional_secret_version" "order_migrator" {
  secret                 = google_secret_manager_regional_secret.order_migrator.id
  secret_data_wo         = ephemeral.random_password.order_migrator.result
  secret_data_wo_version = var.order_migrator_password_version
}

# --- Roles: the same file as development and tests. It runs again when it changes. ---

resource "google_sql_provision_script" "roles" {
  description             = "Roles order_writer and order_reader"
  script                  = file("${path.module}/../order-service/db/roles.sql")
  instance                = google_sql_database_instance.marketplace.name
  database                = google_sql_database.orders.name
  user                    = google_sql_user.order_migrator.name
  password_secret_version = "${google_secret_manager_regional_secret.order_migrator.id}/versions/latest"

  depends_on = [google_secret_manager_regional_secret_version.order_migrator]
}

# --- order_app: the running service. Reads and writes rows. ---

ephemeral "random_password" "order_app" {
  length  = 32
  special = false
}

resource "google_sql_user" "order_app" {
  name                = "order_app"
  instance            = google_sql_database_instance.marketplace.name
  password_wo         = ephemeral.random_password.order_app.result
  password_wo_version = var.order_app_password_version
  database_roles      = ["order_writer"]

  # The role must exist before the user.
  depends_on = [google_sql_provision_script.roles]
}

resource "google_secret_manager_secret" "order_app" {
  secret_id = "order-app-db-password"

  replication {
    auto {}
  }

  depends_on = [google_project_service.secret_manager]
}

resource "google_secret_manager_secret_version" "order_app" {
  secret                 = google_secret_manager_secret.order_app.id
  secret_data_wo         = ephemeral.random_password.order_app.result
  secret_data_wo_version = var.order_app_password_version
}

# --- Developer: signs in with a Google account, no password. Only reads. ---

resource "google_sql_user" "developer" {
  name           = var.developer_email
  instance       = google_sql_database_instance.marketplace.name
  type           = "CLOUD_IAM_USER"
  database_roles = ["order_reader"]

  depends_on = [google_sql_provision_script.roles]
}

resource "google_project_iam_member" "developer_database_login" {
  project = var.project_id
  role    = "roles/cloudsql.instanceUser"
  member  = "user:${var.developer_email}"
}
