variable "IMAGE" {
  default = "lhncwjbb/reelix"
}

variable "VERSION" {
  default = "1.0.0"
}

group "default" {
  targets = ["amd64", "arm64"]
}

target "common" {
  context    = "."
  dockerfile = "Dockerfile"
  args = {
    VERSION = VERSION
  }
}

target "amd64" {
  inherits  = ["common"]
  platforms = ["linux/amd64"]
  tags      = ["${IMAGE}:${VERSION}-amd64", "${IMAGE}:${VERSION}"]
}

target "arm64" {
  inherits  = ["common"]
  platforms = ["linux/arm64"]
  tags      = ["${IMAGE}:${VERSION}-arm64"]
}

target "multi" {
  inherits  = ["common"]
  platforms = ["linux/amd64", "linux/arm64"]
  tags      = ["${IMAGE}:${VERSION}", "${IMAGE}:latest"]
}
