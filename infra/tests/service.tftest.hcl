# Runs with fake providers: no credentials, no calls to Google Cloud, nothing created.
# "apply" only fills in values that Google would generate, such as the address of the database.
mock_provider "google" {}
mock_provider "random" {}

# Values Google would generate. The provider checks their format, and each identity must be different.
override_resource {
  target = google_compute_network.marketplace
  values = { id = "projects/test-project/global/networks/marketplace" }
}

override_resource {
  target = google_sql_database_instance.marketplace
  values = { private_ip_address = "10.20.0.3" }
}

override_resource {
  target = google_secret_manager_secret.order_app
  values = { id = "projects/test-project/secrets/order-app-db-password" }
}

override_resource {
  target = google_secret_manager_secret.order_migrator
  values = { id = "projects/test-project/secrets/order-migrator-db-password" }
}

override_resource {
  target = google_service_account.order_service_runtime
  values = {
    name   = "projects/test-project/serviceAccounts/order-service-runtime@test-project.iam.gserviceaccount.com"
    email  = "order-service-runtime@test-project.iam.gserviceaccount.com"
    member = "serviceAccount:order-service-runtime@test-project.iam.gserviceaccount.com"
  }
}

override_resource {
  target = google_service_account.order_service_migrator
  values = {
    name   = "projects/test-project/serviceAccounts/order-service-migrator@test-project.iam.gserviceaccount.com"
    email  = "order-service-migrator@test-project.iam.gserviceaccount.com"
    member = "serviceAccount:order-service-migrator@test-project.iam.gserviceaccount.com"
  }
}

override_resource {
  target = google_service_account.github_deployer
  values = {
    name   = "projects/test-project/serviceAccounts/github-deployer@test-project.iam.gserviceaccount.com"
    email  = "github-deployer@test-project.iam.gserviceaccount.com"
    member = "serviceAccount:github-deployer@test-project.iam.gserviceaccount.com"
  }
}

override_resource {
  target = google_service_account.database_scheduler
  values = {
    name   = "projects/test-project/serviceAccounts/database-scheduler@test-project.iam.gserviceaccount.com"
    email  = "database-scheduler@test-project.iam.gserviceaccount.com"
    member = "serviceAccount:database-scheduler@test-project.iam.gserviceaccount.com"
  }
}

variables {
  project_id      = "test-project"
  developer_email = "developer@example.com"
}

run "private_service" {
  command = apply

  # A "binding" is the complete list of who has the role, so nobody else can be on it.
  assert {
    condition = (google_cloud_run_v2_service_iam_binding.order_service_callers.role == "roles/run.invoker" &&
    google_cloud_run_v2_service_iam_binding.order_service_callers.members == toset(["user:developer@example.com"]))
    error_message = "Only the developer may call the service: it has no login of its own."
  }

  assert {
    condition     = google_cloud_run_v2_service.order_service.invoker_iam_disabled != true
    error_message = "Cloud Run must check who calls the service."
  }
}

run "size_and_cost" {
  command = apply

  assert {
    condition = (google_cloud_run_v2_service.order_service.template[0].scaling[0].min_instance_count == 0 &&
    google_cloud_run_v2_service.order_service.template[0].scaling[0].max_instance_count == 2)
    error_message = "The service must scale from 0 to 2 instances."
  }

  assert {
    condition     = google_cloud_run_v2_service.order_service.template[0].containers[0].resources[0].cpu_idle
    error_message = "Compute must be charged only while the service answers requests."
  }

  # During a deployment two versions run at once. 25 connections, minus 3 reserved, minus 1 for a developer.
  assert {
    condition = (2 * google_cloud_run_v2_service.order_service.template[0].scaling[0].max_instance_count * one([
      for variable in google_cloud_run_v2_service.order_service.template[0].containers[0].env :
      tonumber(variable.value) if variable.name == "SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE"
    ]) <= 21)
    error_message = "Two versions at their maximum must fit within the connections of the database."
  }
}

run "service_configuration" {
  command = apply

  assert {
    condition = {
      for variable in google_cloud_run_v2_service.order_service.template[0].containers[0].env :
      variable.name => variable.value if length(variable.value_source) == 0
      } == {
      SPRING_DATASOURCE_URL                    = "jdbc:postgresql://10.20.0.3:5432/orders?sslmode=require"
      SPRING_DATASOURCE_USERNAME               = "order_app"
      SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE = "5"
      SPRING_FLYWAY_ENABLED                    = "false"
    }
    error_message = "The service must connect as order_app, encrypted, and never migrate. Passwords never go here."
  }

  assert {
    condition = {
      for variable in google_cloud_run_v2_service.order_service.template[0].containers[0].env :
      variable.name => variable.value_source[0].secret_key_ref[0].secret if length(variable.value_source) > 0
    } == { SPRING_DATASOURCE_PASSWORD = "order-app-db-password" }
    error_message = "The password must come from Secret Manager, and be the one of order_app."
  }

  assert {
    condition = (google_cloud_run_v2_service.order_service.template[0].service_account ==
    google_service_account.order_service_runtime.email)
    error_message = "The service must run with its own identity."
  }

  assert {
    condition     = google_cloud_run_v2_service.order_service.template[0].vpc_access[0].egress == "PRIVATE_RANGES_ONLY"
    error_message = "The service must reach the database through the private network."
  }
}

run "health_checks" {
  command = apply

  assert {
    condition = (google_cloud_run_v2_service.order_service.template[0].containers[0].startup_probe[0].http_get[0].path ==
    "/actuator/health/readiness")
    error_message = "A new version must get traffic only once it reaches the database."
  }

  assert {
    condition = (google_cloud_run_v2_service.order_service.template[0].containers[0].readiness_probe[0].http_get[0].path ==
    "/actuator/health/readiness")
    error_message = "An instance without database must stop getting requests."
  }

  assert {
    condition = (google_cloud_run_v2_service.order_service.template[0].containers[0].liveness_probe[0].http_get[0].path ==
    "/actuator/health/liveness")
    error_message = "Liveness must not depend on the database: a restart does not fix it."
  }
}

run "migration_job" {
  command = apply

  assert {
    condition = {
      for variable in google_cloud_run_v2_job.order_service_migrations.template[0].template[0].containers[0].env :
      variable.name => variable.value if length(variable.value_source) == 0
      } == {
      SPRING_DATASOURCE_URL                    = "jdbc:postgresql://10.20.0.3:5432/orders?sslmode=require"
      SPRING_DATASOURCE_USERNAME               = "order_migrator"
      SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE = "2"
      SPRING_MAIN_WEB_APPLICATION_TYPE         = "none"
    }
    error_message = "The job must connect as order_migrator, encrypted, and exit when it finishes."
  }

  assert {
    condition = {
      for variable in google_cloud_run_v2_job.order_service_migrations.template[0].template[0].containers[0].env :
      variable.name => variable.value_source[0].secret_key_ref[0].secret if length(variable.value_source) > 0
    } == { SPRING_DATASOURCE_PASSWORD = "order-migrator-db-password" }
    error_message = "The password must come from Secret Manager, and be the one of order_migrator."
  }

  assert {
    condition = (google_cloud_run_v2_job.order_service_migrations.template[0].template[0].service_account ==
    google_service_account.order_service_migrator.email)
    error_message = "The job must run with its own identity, not the one of the service."
  }

  assert {
    condition     = google_cloud_run_v2_job.order_service_migrations.template[0].template[0].max_retries == 0
    error_message = "A failed migration needs a person, not another attempt."
  }

  assert {
    condition = (google_secret_manager_secret_iam_binding.order_migrator_readers.members ==
      toset([google_service_account.order_service_migrator.member]) &&
      google_secret_manager_secret_iam_binding.order_migrator_readers.secret_id ==
    google_secret_manager_secret.order_migrator.id)
    error_message = "Only the migration job may read the password of order_migrator."
  }
}

run "pipeline_only_delivers" {
  command = apply

  assert {
    condition = alltrue([
      for grant in [
        google_cloud_run_v2_service_iam_member.github_deployer,
        google_cloud_run_v2_job_iam_member.github_deployer,
      ] :
      grant.role == "roles/run.developer" && grant.member == google_service_account.github_deployer.member
    ])
    error_message = "The pipeline must update the service and the job, without changing who can use them."
  }

  assert {
    condition = (google_project_iam_custom_role.database_starter.permissions ==
    toset(["cloudscheduler.jobs.run", "cloudsql.instances.get"]))
    error_message = "The pipeline may start the database only through its schedule, never change it."
  }

  assert {
    condition = (google_project_iam_member.github_deployer_database_starter.role ==
    google_project_iam_custom_role.database_starter.name)
    error_message = "The only permission of the pipeline on the whole project must be that role."
  }
}
