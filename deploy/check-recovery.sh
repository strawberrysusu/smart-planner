#!/usr/bin/env bash
# 백업을 만들어 S3 에 보낸 뒤 다시 받아 임시 MySQL 에 복원해 본다.
set -euo pipefail
umask 077
cd "$(dirname "$0")"
DOCKER="${DOCKER:-sudo -n docker}"
stage="local backup"
container=""
work=""
cleanup() {
  local rc=$?
  trap - EXIT
  if [[ -n "$container" ]]; then
    $DOCKER rm -fv "$container" >/dev/null || rc=1
  fi
  if [[ -n "$work" ]]; then rm -rf "$work" || rc=1; fi
  if (( rc )); then
    echo "RECOVERY-FAILED: $stage" >&2
  else
    echo "RECOVERY-OK $name"
  fi
  exit "$rc"
}
trap cleanup EXIT
trap 'exit 1' HUP INT TERM

result=$(bash ./backup-db.sh)
echo "$result"
read -r status file _ <<< "$result"
[[ "$status" == BACKUP-OK && "$file" =~ ^backups/smart_planner-[0-9]{8}-[0-9]{6}\.sql\.gz$ && -s "$file" ]]
name=${file##*/}
stage="S3 configuration"
[[ ${BACKUP_BUCKET:-} =~ ^[a-z0-9][a-z0-9.-]+[a-z0-9]$ ]]
remote="s3://$BACKUP_BUCKET/smart-planner/$name"
work=$(mktemp -d)
stage="S3 upload"
aws s3 cp "$file" "$remote" --sse AES256 --only-show-errors
stage="S3 download and comparison"
aws s3 cp "$remote" "$work/copy.gz" --only-show-errors
cmp -s "$file" "$work/copy.gz"

# 운영 볼륨·네트워크를 연결하지 않는다. 익명 데이터 볼륨도 종료할 때 함께 삭제한다.
stage="isolated MySQL startup"
id=$($DOCKER create --network none --log-driver none --memory 384m --cpus 0.5 \
  --user 999:999 --cap-drop ALL --security-opt no-new-privileges:true \
  -e MYSQL_ALLOW_EMPTY_PASSWORD=yes mysql:8.0.46 \
  --skip-networking --skip-log-bin --performance-schema=OFF --innodb-buffer-pool-size=64M)
[[ "$id" =~ ^[0-9a-f]{64}$ ]]
container=$id
$DOCKER start "$container" >/dev/null
# 초기화 중 잠깐 뜨는 임시 서버가 끝나고 mysqld가 PID 1이 될 때까지 기다린다.
ready=0
for ((i=0; i<120; i++)); do
  if $DOCKER exec "$container" sh -c 'test "$(cat /proc/1/comm)" = mysqld && mysqladmin -uroot ping' >/dev/null 2>&1; then
    ready=1
    break
  fi
  sleep 1
done
(( ready ))
sql() {
  # 오류에 회원 자료가 섞일 수 있어서 SQL 출력은 남기지 않는다.
  $DOCKER exec -i "$container" mysql --binary-mode -uroot -N >/dev/null 2>&1
}
stage="SQL import"
gzip -dc "$work/copy.gz" | sql
stage="restored table queries"
sql <<'SQL'
SELECT COUNT(*) FROM smart_planner.users;
SELECT COUNT(*) FROM smart_planner.schedules;
SELECT COUNT(*) FROM smart_planner.tasks;
SQL
stage="cleanup"
