# The marketplace's private network. The database will only be reachable from here.
resource "google_compute_network" "marketplace" {
  name                    = "marketplace"
  auto_create_subnetworks = false

  depends_on = [google_project_service.compute]
}

# Addresses for Cloud Run, so the service can reach the database. /26 (64 addresses) is the minimum it accepts.
resource "google_compute_subnetwork" "cloud_run" {
  name          = "cloud-run"
  network       = google_compute_network.marketplace.id
  region        = var.region
  ip_cidr_range = "10.10.0.0/26"
}

# Private services access: Cloud SQL runs in a network owned by Google.
# This reserves a private range for it and connects both networks.
resource "google_compute_global_address" "private_services" {
  name          = "private-services"
  network       = google_compute_network.marketplace.id
  purpose       = "VPC_PEERING"
  address_type  = "INTERNAL"
  address       = "10.20.0.0"
  prefix_length = 20
}

resource "google_service_networking_connection" "private_services" {
  network                 = google_compute_network.marketplace.id
  service                 = "servicenetworking.googleapis.com"
  reserved_peering_ranges = [google_compute_global_address.private_services.name]

  depends_on = [google_project_service.service_networking]
}
