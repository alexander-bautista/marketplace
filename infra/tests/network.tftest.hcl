# Runs with a fake Google provider: no credentials, no calls to Google Cloud, nothing created.
mock_provider "google" {}

variables {
  project_id      = "test-project"
  developer_email = "developer@example.com"
}

run "network" {
  command = plan

  assert {
    condition     = google_compute_network.marketplace.auto_create_subnetworks == false
    error_message = "The network must not create a subnet in every region."
  }

  assert {
    condition     = tonumber(split("/", google_compute_subnetwork.cloud_run.ip_cidr_range)[1]) <= 26
    error_message = "Cloud Run needs a subnet of /26 or larger to reach the network directly."
  }

  assert {
    condition     = google_compute_subnetwork.cloud_run.region == var.region
    error_message = "The subnet must be in the same region as everything else."
  }
}

run "private_services_access" {
  command = plan

  assert {
    condition     = google_compute_global_address.private_services.address_type == "INTERNAL"
    error_message = "The range reserved for Google services must be private."
  }

  assert {
    condition     = google_compute_global_address.private_services.purpose == "VPC_PEERING"
    error_message = "The range must be reserved for the connection to Google services."
  }

  assert {
    condition     = google_service_networking_connection.private_services.service == "servicenetworking.googleapis.com"
    error_message = "Cloud SQL gets its private address through this connection."
  }
}
