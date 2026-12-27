# Runs with fake providers: no credentials, no calls to Google Cloud, nothing created.
# "apply" only fills in values that Google would generate, such as the address of an identity.
mock_provider "google" {}
mock_provider "random" {}

# Values Google would generate. The provider checks their format, and each identity must be different.
override_resource {
  target = google_compute_network.marketplace
  values = { id = "projects/test-project/global/networks/marketplace" }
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

run "registry" {
  command = plan

  assert {
    condition     = google_artifact_registry_repository.marketplace.format == "DOCKER"
    error_message = "The registry must hold container images."
  }

  assert {
    condition = anytrue([
      for policy in google_artifact_registry_repository.marketplace.cleanup_policies :
      policy.action == "KEEP" && try(policy.most_recent_versions[0].keep_count, 0) == 5
    ])
    error_message = "The registry must keep the 5 most recent images."
  }

  # KEEP alone deletes nothing: it only protects images from a DELETE policy.
  assert {
    condition = anytrue([
      for policy in google_artifact_registry_repository.marketplace.cleanup_policies :
      policy.action == "DELETE" && try(policy.condition[0].tag_state, "") == "ANY"
    ])
    error_message = "The registry must delete the other images, with or without a tag."
  }

  assert {
    condition     = google_artifact_registry_repository.marketplace.cleanup_policy_dry_run == false
    error_message = "With a dry run, no image is ever deleted."
  }
}

run "github_only_from_main" {
  command = plan

  assert {
    condition = (google_iam_workload_identity_pool_provider.github.attribute_condition ==
    "assertion.repository == \"alexander-bautista/marketplace\" && assertion.ref == \"refs/heads/main\"")
    error_message = "Only workflows of this repository that run on main may get credentials."
  }

  assert {
    condition = (google_iam_workload_identity_pool_provider.github.oidc[0].issuer_uri ==
    "https://token.actions.githubusercontent.com")
    error_message = "Only tokens issued by GitHub Actions are accepted."
  }
}

run "least_privilege" {
  command = apply

  # A "binding" is the complete list of who has the role, so nobody else can be on it.
  assert {
    condition = (google_secret_manager_secret_iam_binding.order_app_readers.members ==
    toset([google_service_account.order_service_runtime.member]))
    error_message = "Only the running service may read the password of order_app."
  }

  assert {
    condition = (google_secret_manager_secret_iam_binding.order_app_readers.secret_id ==
    google_secret_manager_secret.order_app.id)
    error_message = "The service must read its own password, not the one of order_migrator."
  }

  assert {
    condition = (google_artifact_registry_repository_iam_member.github_deployer.member ==
      google_service_account.github_deployer.member &&
    google_artifact_registry_repository_iam_member.github_deployer.role == "roles/artifactregistry.writer")
    error_message = "The pipeline must only write images, not administer the registry."
  }
}
