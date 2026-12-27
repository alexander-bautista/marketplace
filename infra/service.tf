# order-service on Cloud Run, and the job that migrates its database.
#
# Terraform owns the configuration below. The delivery pipeline owns the version: it changes only the image and the
# label with its commit, and "ignore_changes" keeps Terraform from undoing that, or a manual return to an earlier version. The images written here are Google's
# samples: they are used only until the first delivery.

locals {
  # Encrypted, through the private network.
  order_database_url = join("", [
    "jdbc:postgresql://", google_sql_database_instance.marketplace.private_ip_address,
    ":5432/", google_sql_database.orders.name, "?sslmode=require",
  ])
}

resource "google_cloud_run_v2_service" "order_service" {
  name     = "order-service"
  location = var.region

  # The service keeps no data, so Terraform may replace it. The database has its own protection.
  deletion_protection = false

  template {
    service_account = google_service_account.order_service_runtime.email
    timeout         = "30s"

    # No instances without traffic. The maximum protects the database, which accepts 25 connections and reserves 3.
    # During a deployment two versions run at once: 2 versions x 2 instances x 5 connections = 20.
    scaling {
      min_instance_count = 0
      max_instance_count = 2
    }

    # Only the traffic to private addresses, such as the database, goes through the private network.
    vpc_access {
      egress = "PRIVATE_RANGES_ONLY"

      network_interfaces {
        network    = google_compute_network.marketplace.id
        subnetwork = google_compute_subnetwork.cloud_run.id
      }
    }

    containers {
      image = "us-docker.pkg.dev/cloudrun/container/hello:latest"

      ports {
        container_port = 8080
      }

      resources {
        limits            = { cpu = "1", memory = "1Gi" }
        cpu_idle          = true # charged only while it answers requests
        startup_cpu_boost = true # more CPU while Java starts
      }

      env {
        name  = "SPRING_DATASOURCE_URL"
        value = local.order_database_url
      }

      env {
        name  = "SPRING_DATASOURCE_USERNAME"
        value = google_sql_user.order_app.name
      }

      # Cloud Run reads the password from Secret Manager when an instance starts.
      env {
        name = "SPRING_DATASOURCE_PASSWORD"

        value_source {
          secret_key_ref {
            secret  = google_secret_manager_secret.order_app.secret_id
            version = "latest"
          }
        }
      }

      env {
        name  = "SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE"
        value = "5"
      }

      # The job below migrates; this user cannot change the schema.
      env {
        name  = "SPRING_FLYWAY_ENABLED"
        value = "false"
      }

      # A new version gets traffic only after this answers, database included. It has up to 4 minutes.
      startup_probe {
        period_seconds    = 5
        timeout_seconds   = 5
        failure_threshold = 48

        http_get {
          path = "/actuator/health/readiness"
        }
      }

      # Without database, the instance stops getting requests until it recovers.
      readiness_probe {
        period_seconds    = 10
        timeout_seconds   = 5
        failure_threshold = 3

        http_get {
          path = "/actuator/health/readiness"
        }
      }

      # Replaces a blocked instance. It ignores the database: a restart does not fix it.
      liveness_probe {
        period_seconds    = 30
        timeout_seconds   = 5
        failure_threshold = 3

        http_get {
          path = "/actuator/health/liveness"
        }
      }
    }
  }

  lifecycle {
    ignore_changes = [
      client,
      client_version,
      template[0].labels,
      template[0].containers[0].image,
      traffic,
    ]
  }

  depends_on = [
    google_project_service.run,
    google_secret_manager_secret_iam_binding.order_app_readers,
    google_secret_manager_secret_version.order_app,
  ]
}

# The same image as the service. Without a web server it migrates, checks the schema and exits.
resource "google_cloud_run_v2_job" "order_service_migrations" {
  name                = "order-service-migrations"
  location            = var.region
  deletion_protection = false

  template {
    template {
      service_account = google_service_account.order_service_migrator.email
      timeout         = "600s"
      max_retries     = 0 # a failed migration needs a person

      vpc_access {
        egress = "PRIVATE_RANGES_ONLY"

        network_interfaces {
          network    = google_compute_network.marketplace.id
          subnetwork = google_compute_subnetwork.cloud_run.id
        }
      }

      containers {
        image = "us-docker.pkg.dev/cloudrun/container/job:latest"

        resources {
          limits = { cpu = "1", memory = "1Gi" }
        }

        env {
          name  = "SPRING_MAIN_WEB_APPLICATION_TYPE"
          value = "none"
        }

        env {
          name  = "SPRING_DATASOURCE_URL"
          value = local.order_database_url
        }

        env {
          name  = "SPRING_DATASOURCE_USERNAME"
          value = google_sql_user.order_migrator.name
        }

        env {
          name = "SPRING_DATASOURCE_PASSWORD"

          value_source {
            secret_key_ref {
              secret  = google_secret_manager_secret.order_migrator.secret_id
              version = "latest"
            }
          }
        }

        env {
          name  = "SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE"
          value = "2"
        }
      }
    }
  }

  lifecycle {
    ignore_changes = [
      client,
      client_version,
      template[0].template[0].containers[0].image,
    ]
  }

  depends_on = [
    google_project_service.run,
    google_secret_manager_secret_iam_binding.order_migrator_readers,
    google_secret_manager_secret_version.order_migrator,
  ]
}
