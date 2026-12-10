#!/usr/bin/env bash
# MySQL 데이터베이스를 덤프해서 /opt/studyon/backups 에 보관한다 (최근 7개 유지).
# crontab 예: 30 4 * * * /opt/studyon/backup.sh >> /opt/studyon/backups/cron.log 2>&1
set -euo pipefail
cd /opt/studyon
mkdir -p backups
set -a; . ./.env; set +a

file="backups/studyon-$(date +%Y%m%d-%H%M%S).sql.gz"
docker compose -f docker-compose.prod.yml exec -T -e MYSQL_PWD="$DB_ROOT_PASSWORD" mysql \
  mysqldump -uroot --single-transaction --routines --no-tablespaces studyon | gzip > "$file"
echo "backup: $file ($(du -h "$file" | cut -f1))"

ls -1t backups/studyon-*.sql.gz | tail -n +8 | xargs -r rm --
