variable "project_id" {
  description = "Id of the Google Cloud project. Set it in terraform.tfvars, which is not in Git."
  type        = string
}

variable "region" {
  description = "Region of every resource. One region avoids traffic charges between regions."
  type        = string
  default     = "us-central1"
}
