output "db_host" { value = aws_db_instance.main.address }
output "db_secret_arn" { value = aws_db_instance.main.master_user_secret[0].secret_arn }
output "rds_identifier" { value = aws_db_instance.main.identifier }
