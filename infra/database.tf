# One small PostgreSQL server for the marketplace. Why private and stopped at night: ADR 0007.
resource "google_sql_database_instance" "marketplace" {
  name             = "marketplace"
  database_version = "POSTGRES_18"

  # Protects against a deletion by Terraform. deletion_protection_enabled, below, covers the console and gcloud.
  deletion_protection = true

  settings {
    # The edition is Cloud SQL's price tier, not a PostgreSQL version.
    edition                     = "ENTERPRISE"
    tier                        = "db-f1-micro"
    availability_type           = "ZONAL"
    deletion_protection_enabled = true

    # Starts at 10 GB and grows by itself up to this limit. A disk never shrinks.
    disk_type             = "PD_SSD"
    disk_autoresize       = true
    disk_autoresize_limit = 20

    # Lets gcloud send SQL to the database, although it has no public address. It grants no permission by itself:
    # each user can do only what its role allows, and developers have order_reader, which only reads (database_users.tf).
    data_api_access = "ALLOW_DATA_API"

    database_flags {
      name  = "cloudsql.iam_authentication"
      value = "on"
    }

    ip_configuration {
      ipv4_enabled       = false
      private_network    = google_compute_network.marketplace.id
      allocated_ip_range = google_compute_global_address.private_services.name
      ssl_mode           = "ENCRYPTED_ONLY"
    }

    # Backups and maintenance do not run on a stopped database, so both are set while it is running.
    # These times are UTC: 00:00 is 19:00 in Bogota, and Sunday 14:00 is 09:00.
    backup_configuration {
      enabled                        = true
      start_time                     = "00:00"
      point_in_time_recovery_enabled = false

      backup_retention_settings {
        retained_backups = 7
      }
    }

    maintenance_window {
      day          = 7
      hour         = 14
      update_track = "stable"
    }
  }

  lifecycle {
    # The nightly stop changes this value. Without this line, an apply at night would start the database.
    ignore_changes = [settings[0].activation_policy]
  }

  depends_on = [
    google_project_service.sqladmin,
    google_service_networking_connection.private_services,
  ]
}

resource "google_sql_database" "orders" {
  name     = "orders"
  instance = google_sql_database_instance.marketplace.name
}
