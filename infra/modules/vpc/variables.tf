variable "project" {
  type = string
}

variable "region" {
  type = string
}

variable "availability_zones" {
  type = list(string)
}

variable "enable_backend" {
  type    = bool
  default = false
}
