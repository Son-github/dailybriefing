# 오류 폭주 시 집계 종료용 예약만 생성. 그룹 삭제 시 대기 중인 예약도 삭제
resource "aws_scheduler_schedule_group" "summary" {
  name = "${local.name}-summary"
}

resource "aws_iam_role" "summary_scheduler" {
  name = "${local.name}-summary-scheduler"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "scheduler.amazonaws.com" }
      Action    = "sts:AssumeRole"
      Condition = {
        StringEquals = { "aws:SourceAccount" = var.aws_account_id }
        ArnEquals    = { "aws:SourceArn" = aws_scheduler_schedule_group.summary.arn }
      }
    }]
  })
}

resource "aws_iam_role_policy" "summary_scheduler" {
  role = aws_iam_role.summary_scheduler.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = "lambda:InvokeFunction"
      Resource = local.analyzer_arn
    }]
  })
}
