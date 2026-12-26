# Stops the database at 00:00 and starts it at 08:00, Bogota time. A stopped database only pays for its disk.
# Each job calls the Cloud SQL API directly: activationPolicy NEVER stops the instance, ALWAYS starts it.

locals {
  database_api_url = join("/", [
    "https://sqladmin.googleapis.com/v1/projects", var.project_id,
    "instances", google_sql_database_instance.marketplace.name,
  ])
}

resource "google_service_account" "database_scheduler" {
  account_id   = "database-scheduler"
  display_name = "Stops and starts the database"

  depends_on = [google_project_service.iam]
}

resource "google_project_iam_custom_role" "database_scheduler" {
  role_id     = "databaseScheduler"
  title       = "Database scheduler"
  description = "Read and update Cloud SQL instances, to stop and start them"
  permissions = ["cloudsql.instances.get", "cloudsql.instances.update"]

  depends_on = [google_project_service.iam]
}

resource "google_project_iam_member" "database_scheduler" {
  project = var.project_id
  role    = google_project_iam_custom_role.database_scheduler.name
  member  = "serviceAccount:${google_service_account.database_scheduler.email}"
}

resource "google_cloud_scheduler_job" "stop_database" {
  name        = "stop-database"
  description = "Stops the database every night"
  region      = var.region
  schedule    = "0 0 * * *"
  time_zone   = "America/Bogota"

  retry_config {
    retry_count = 3
  }

  http_target {
    http_method = "PATCH"
    uri         = local.database_api_url
    headers     = { "Content-Type" = "application/json" }
    body        = base64encode(jsonencode({ settings = { activationPolicy = "NEVER" } }))

    oauth_token {
      service_account_email = google_service_account.database_scheduler.email
    }
  }

  depends_on = [google_project_service.cloud_scheduler]
}

resource "google_cloud_scheduler_job" "start_database" {
  name        = "start-database"
  description = "Starts the database every morning"
  region      = var.region
  schedule    = "0 8 * * *"
  time_zone   = "America/Bogota"

  retry_config {
    retry_count = 3
  }

  http_target {
    http_method = "PATCH"
    uri         = local.database_api_url
    headers     = { "Content-Type" = "application/json" }
    body        = base64encode(jsonencode({ settings = { activationPolicy = "ALWAYS" } }))

    oauth_token {
      service_account_email = google_service_account.database_scheduler.email
    }
  }

  depends_on = [google_project_service.cloud_scheduler]
}
