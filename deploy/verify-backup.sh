#!/usr/bin/env bash
# 백업 복원 리허설: 가장 최근 백업을 임시 MySQL 컨테이너에 복원해 보고 운영 DB 와 비교한다.
# "백업 파일이 있다"가 아니라 "실제로 되살릴 수 있다"를 확인하는 것. 운영 DB 는 읽기만 한다.
#   수동: bash /opt/studyon/verify-backup.sh
#   자동: GitHub Actions "Backup verify" (매주 월요일 04:47 KST)
set -euo pipefail
cd /opt/studyon
set -a; . ./.env; set +a

latest=$(ls -1t backups/studyon-*.sql.gz 2>/dev/null | head -1 || true)
if [ -z "$latest" ]; then
  echo "::error::백업 파일이 없어요. crontab 에 backup.sh 가 등록돼 있는지 확인하세요 (docs/DEPLOY_AWS.md)"
  exit 1
fi
age_hours=$(( ( $(date +%s) - $(stat -c %Y "$latest") ) / 3600 ))
echo "최근 백업: $latest ($(du -h "$latest" | cut -f1), ${age_hours}시간 전)"
if [ "$age_hours" -gt 48 ]; then
  echo "::error::가장 최근 백업이 ${age_hours}시간 전이에요. 매일 백업이 돌고 있는지 확인하세요"
  exit 1
fi
gunzip -t "$latest"   # 압축이 깨지지 않았는지

name=studyon-restore-check
cleanup() { docker rm -f "$name" >/dev/null 2>&1 || true; }
trap cleanup EXIT
cleanup
# 서버 메모리(2GB)를 배려해 작게: 버퍼 풀 32MB, 성능 스키마 끔, 컨테이너 350MB 제한
docker run -d --name "$name" --memory 350m \
  -e MYSQL_ROOT_PASSWORD=restore-check -e MYSQL_DATABASE=studyon \
  mysql:8.4 --innodb-buffer-pool-size=32M --performance-schema=OFF >/dev/null
# 이미지의 초기화 단계(임시 서버)가 끝나고 3306 포트로 뜰 때까지
for _ in $(seq 1 90); do
  docker logs "$name" 2>&1 | grep -q "ready for connections.*port: 3306" && break
  sleep 2
done
docker logs "$name" 2>&1 | grep -q "ready for connections.*port: 3306" || { echo "::error::임시 MySQL 이 뜨지 않았어요"; docker logs --tail 30 "$name"; exit 1; }

start=$(date +%s)
gunzip -c "$latest" | docker exec -i -e MYSQL_PWD=restore-check "$name" mysql -uroot studyon
echo "복원 완료: $(( $(date +%s) - start ))초"

restored() { docker exec -e MYSQL_PWD=restore-check "$name" mysql -N -uroot studyon -e "$1"; }
live() { docker compose -f docker-compose.prod.yml exec -T -e MYSQL_PWD="$DB_ROOT_PASSWORD" mysql mysql -N -uroot studyon -e "$1"; }

version_sql="SELECT MAX(CAST(version AS UNSIGNED)) FROM flyway_schema_history WHERE success = 1"
r_version=$(restored "$version_sql"); l_version=$(live "$version_sql")
echo "스키마 버전: 복원 V${r_version} / 운영 V${l_version}"
if [ -z "$r_version" ] || [ "$r_version" = "NULL" ]; then echo "::error::복원본에 Flyway 기록이 없어요"; exit 1; fi
if [ "$r_version" -gt "$l_version" ]; then echo "::error::복원본 스키마가 운영보다 새로워요 (다른 DB 의 백업?)"; exit 1; fi

fail=0
printf '%-22s %10s %10s\n' "테이블" "복원" "운영"
for t in members studies study_logs notebooks quiz_attempts flashcard_reviews notifications; do
  r=$(restored "SELECT COUNT(*) FROM $t" 2>/dev/null || echo "없음")
  l=$(live "SELECT COUNT(*) FROM $t" 2>/dev/null || echo "없음")
  printf '%-22s %10s %10s\n' "$t" "$r" "$l"
  # 백업 뒤에도 데이터는 쌓이므로 복원본 ≤ 운영이 정상. 운영의 절반도 안 되거나(대량 유실?) 테이블이 없으면 실패
  if [ "$r" = "없음" ] || { [ "$l" != "없음" ] && [ "$l" -gt 0 ] && [ $(( r * 2 )) -lt "$l" ]; }; then
    echo "::error::$t 복원 결과가 이상해요 (복원 $r / 운영 $l)"; fail=1
  fi
done
[ "$fail" -eq 0 ] && echo "✅ 복원 리허설 통과" || exit 1
