variable "project_id" {
  description = "Id of the Google Cloud project. Set it in terraform.tfvars, which is not in Git."
  type        = string
}

variable "region" {
  description = "Region of every resource. One region avoids traffic charges between regions."
  type        = string
  default     = "us-central1"
}

variable "developer_email" {
  description = "Google account that may read the database. Set it in terraform.tfvars, which is not in Git."
  type        = string
}

# To rotate a password, increase its version and apply. Any other apply keeps the current password.
variable "order_migrator_password_version" {
  description = "Version of the password of order_migrator."
  type        = number
  default     = 1
}

variable "order_app_password_version" {
  description = "Version of the password of order_app. After a rotation, redeploy the service."
  type        = number
  default     = 1
}

variable "github_repository" {
  description = "The only GitHub repository whose workflows may get Google Cloud credentials."
  type        = string
  default     = "alexander-bautista/marketplace"
}
