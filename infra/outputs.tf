# What the delivery pipeline needs to know. None of these values is secret. Show them with: terraform output

output "image_registry" {
  description = "Where the images are stored. The image of a service is <this>/<service>:<tag>."
  value = join("/", [
    "${google_artifact_registry_repository.marketplace.location}-docker.pkg.dev", var.project_id,
    google_artifact_registry_repository.marketplace.repository_id,
  ])
}

output "github_identity_provider" {
  description = "Where GitHub Actions asks for temporary credentials."
  value       = google_iam_workload_identity_pool_provider.github.name
}

output "github_deployer_email" {
  description = "Identity of the delivery pipeline."
  value       = google_service_account.github_deployer.email
}

output "order_service_runtime_email" {
  description = "Identity of the running service."
  value       = google_service_account.order_service_runtime.email
}

output "database_private_address" {
  description = "Address of the database inside the private network."
  value       = google_sql_database_instance.marketplace.private_ip_address
}
