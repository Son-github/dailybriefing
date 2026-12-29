# 가비아 DNS 검증은 두 단계로 진행
# 1. domain_enabled=false로 인증서 요청 후 검증 CNAME 등록
# 2. true로 전환해 ACM 검증 완료 후 CloudFront 연결
resource "aws_acm_certificate" "frontend" {
  count             = var.manage_frontend_certificate ? 1 : 0
  provider          = aws.us_east_1
  domain_name       = var.frontend_hostname
  validation_method = "DNS"

  options {
    export = "DISABLED"
  }

  lifecycle {
    create_before_destroy = true
    precondition {
      condition     = var.frontend_hostname != "" && var.frontend_certificate_arn == ""
      error_message = "자동 인증서 관리 시 frontend_hostname을 입력하고 frontend_certificate_arn은 비워 주세요."
    }
  }
}

resource "aws_acm_certificate_validation" "frontend" {
  count           = var.manage_frontend_certificate && var.frontend_domain_enabled ? 1 : 0
  provider        = aws.us_east_1
  certificate_arn = aws_acm_certificate.frontend[0].arn
  validation_record_fqdns = [
    for option in aws_acm_certificate.frontend[0].domain_validation_options : option.resource_record_name
  ]
  timeouts {
    create = "10m"
  }
}

locals {
  active_frontend_hostname = var.frontend_domain_enabled ? var.frontend_hostname : ""
  active_frontend_certificate_arn = !var.frontend_domain_enabled ? "" : (
    var.manage_frontend_certificate ? aws_acm_certificate_validation.frontend[0].certificate_arn : var.frontend_certificate_arn
  )
}

# 백엔드를 띄우기 전에 API 인증서를 검증할 수 있도록 enable_backend와 분리
resource "aws_acm_certificate" "api" {
  count             = var.manage_api_certificate ? 1 : 0
  domain_name       = var.api_hostname
  validation_method = "DNS"

  options {
    export = "DISABLED"
  }

  lifecycle {
    create_before_destroy = true
    precondition {
      condition     = var.api_hostname != "" && var.alb_certificate_arn == ""
      error_message = "자동 API 인증서 관리 시 api_hostname을 입력하고 alb_certificate_arn은 비워 주세요."
    }
  }
}

resource "aws_acm_certificate_validation" "api" {
  count           = var.manage_api_certificate && var.api_certificate_validation_enabled ? 1 : 0
  certificate_arn = aws_acm_certificate.api[0].arn
  validation_record_fqdns = [
    for option in aws_acm_certificate.api[0].domain_validation_options : option.resource_record_name
  ]
  timeouts {
    # Terraform이 시간 초과돼도 ACM 검증은 계속되므로 발급 상태 확인 후 재적용
    create = "10m"
  }
}

locals {
  active_api_certificate_arn = var.manage_api_certificate ? (
    var.api_certificate_validation_enabled ? aws_acm_certificate_validation.api[0].certificate_arn : ""
  ) : var.alb_certificate_arn
}
