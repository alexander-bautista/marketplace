# Private store for the container images. The pipeline writes them and Cloud Run reads them.
resource "google_artifact_registry_repository" "marketplace" {
  repository_id = "marketplace"
  description   = "Container images of the marketplace services"
  location      = var.region
  format        = "DOCKER"

  # Together: delete every image except the 5 most recent of each service. KEEP wins over DELETE.
  cleanup_policy_dry_run = false

  cleanup_policies {
    id     = "keep-most-recent"
    action = "KEEP"

    most_recent_versions {
      keep_count = 5
    }
  }

  cleanup_policies {
    id     = "delete-the-rest"
    action = "DELETE"

    condition {
      tag_state = "ANY"
    }
  }

  depends_on = [google_project_service.artifact_registry]
}
