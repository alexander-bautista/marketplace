terraform {
  required_version = "~> 1.17.3"

  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 8.12"
    }
    # Generates the database passwords.
    random = {
      source  = "hashicorp/random"
      version = "~> 3.9"
    }
  }

  # Where the state is kept. The bucket name comes from backend.hcl, which is not in Git.
  backend "gcs" {}
}

provider "google" {
  project = var.project_id
  region  = var.region
}
