# Runs with fake providers: no credentials, no calls to Google Cloud, nothing created.
# These settings are unsafe or expensive when wrong, so a change to one of them must be deliberate.
mock_provider "google" {}
mock_provider "random" {}

variables {
  project_id      = "test-project"
  developer_email = "developer@example.com"
}

run "size_and_cost" {
  command = plan

  assert {
    condition     = google_sql_database_instance.marketplace.settings[0].edition == "ENTERPRISE"
    error_message = "ENTERPRISE_PLUS, the default for PostgreSQL 16 and later, has no small sizes."
  }

  assert {
    condition     = google_sql_database_instance.marketplace.settings[0].tier == "db-f1-micro"
    error_message = "The database must use the smallest size."
  }

  assert {
    condition     = google_sql_database_instance.marketplace.settings[0].availability_type == "ZONAL"
    error_message = "A second zone doubles the cost."
  }

  assert {
    condition = (google_sql_database_instance.marketplace.settings[0].disk_autoresize_limit > 0 &&
    google_sql_database_instance.marketplace.settings[0].disk_autoresize_limit <= 20)
    error_message = "The disk must have a maximum size of 20 GB or less; 0 means no limit."
  }
}

run "same_postgres_version_everywhere" {
  command = plan

  assert {
    condition     = google_sql_database_instance.marketplace.database_version == "POSTGRES_18"
    error_message = "The database must be PostgreSQL 18."
  }

  # POSTGRES_18 in Cloud SQL is the image postgres:18 in Docker.
  assert {
    condition = strcontains(
      file("../order-service/compose.yaml"),
      replace(lower(google_sql_database_instance.marketplace.database_version), "_", ":")
    )
    error_message = "Local development must use the same major version."
  }

  assert {
    condition = strcontains(
      file("../order-service/src/test/java/com/marketplace/order/OrderPostgresContainer.java"),
      replace(lower(google_sql_database_instance.marketplace.database_version), "_", ":")
    )
    error_message = "The tests must use the same major version."
  }
}

run "private_and_encrypted" {
  command = plan

  assert {
    condition     = google_sql_database_instance.marketplace.settings[0].ip_configuration[0].ipv4_enabled == false
    error_message = "The database must not have a public address."
  }

  assert {
    condition     = google_sql_database_instance.marketplace.settings[0].ip_configuration[0].ssl_mode == "ENCRYPTED_ONLY"
    error_message = "The database must refuse connections without encryption."
  }
}

run "protected_data" {
  command = plan

  assert {
    condition = (google_sql_database_instance.marketplace.deletion_protection &&
    google_sql_database_instance.marketplace.settings[0].deletion_protection_enabled)
    error_message = "The database must be protected against deletion, both in Terraform and in Google Cloud."
  }

  assert {
    condition     = google_sql_database_instance.marketplace.settings[0].backup_configuration[0].enabled
    error_message = "The database must have daily backups."
  }

  # 00:00 UTC is 19:00 in Bogota. The database is stopped from 05:00 to 13:00 UTC.
  assert {
    condition     = google_sql_database_instance.marketplace.settings[0].backup_configuration[0].start_time == "00:00"
    error_message = "Backups must start while the database is running."
  }

  assert {
    condition     = google_sql_database_instance.marketplace.settings[0].maintenance_window[0].hour == 14
    error_message = "Maintenance must happen while the database is running."
  }
}

run "separate_users" {
  command = plan

  # Without a role, Cloud SQL makes a password user almost an administrator.
  assert {
    condition     = google_sql_user.order_app.database_roles == tolist(["order_writer"])
    error_message = "The user of the service must have only the role order_writer."
  }

  assert {
    condition     = google_sql_user.developer.database_roles == tolist(["order_reader"])
    error_message = "A developer must have only the role order_reader."
  }

  assert {
    condition     = google_sql_user.developer.type == "CLOUD_IAM_USER"
    error_message = "Developers must use their Google account, not a password."
  }

  assert {
    condition     = google_sql_provision_script.roles.script == file("../order-service/db/roles.sql")
    error_message = "The cloud must get its permissions from the same file as development and tests."
  }

  assert {
    condition     = google_sql_provision_script.roles.user == "order_migrator"
    error_message = "The default privileges only cover tables of the user that runs the file."
  }
}

run "nightly_stop" {
  command = plan

  assert {
    condition = (google_cloud_scheduler_job.stop_database.schedule == "0 0 * * *" &&
    google_cloud_scheduler_job.stop_database.time_zone == "America/Bogota")
    error_message = "The database must stop at 00:00 in Bogota."
  }

  assert {
    condition = (google_cloud_scheduler_job.start_database.schedule == "0 8 * * *" &&
    google_cloud_scheduler_job.start_database.time_zone == "America/Bogota")
    error_message = "The database must start at 08:00 in Bogota."
  }

  assert {
    condition = (jsondecode(base64decode(google_cloud_scheduler_job.stop_database.http_target[0].body)) ==
    { settings = { activationPolicy = "NEVER" } })
    error_message = "The stop job must only change the activation policy, to NEVER."
  }

  assert {
    condition = (jsondecode(base64decode(google_cloud_scheduler_job.start_database.http_target[0].body)) ==
    { settings = { activationPolicy = "ALWAYS" } })
    error_message = "The start job must only change the activation policy, to ALWAYS."
  }

  assert {
    condition = (google_project_iam_custom_role.database_scheduler.permissions ==
    toset(["cloudsql.instances.get", "cloudsql.instances.update"]))
    error_message = "The identity of the jobs must only read and update instances."
  }
}
