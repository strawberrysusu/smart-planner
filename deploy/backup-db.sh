#!/usr/bin/env bash
# smart_planner DB 를 backups/ 에 백업한다. 쓰는 법: bash backup-db.sh
# 검사(끝줄 "Dump completed", users 표)를 통과해야 .part 에서 정식 이름이 되고, 최근 KEEP 개만 남는다.
# --single-transaction 이라 앱을 멈추지 않아도 된다.
set -euo pipefail

# 연습할 때는 DOCKER=docker, MYSQL_CONTAINER=다른이름
DOCKER="${DOCKER:-sudo -n docker}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"
KEEP="${KEEP:-60}"
# 초. planner-backup.service 의 제한 시간(900초)보다 짧아야 한다
LOCK_WAIT="${LOCK_WAIT:-240}"

cd "$(dirname "$0")"
mkdir -p backups state

# 자동 배포와 복원은 이미 같은 잠금을 잡고 있어 다시 잡으면 자기 작업이 끝나기를 기다리게 된다.
if [ "${PLANNER_LOCK_HELD:-0}" != "1" ] && command -v flock > /dev/null 2>&1; then
  exec 9> state/auto-deploy.lock
  if ! flock -w "$LOCK_WAIT" 9; then
    echo "BACKUP-FAILED: 다른 작업(자동 배포·되돌리기)이 ${LOCK_WAIT}초 안에 끝나지 않아서 백업하지 못했습니다" >&2
    exit 1
  fi
  export PLANNER_LOCK_HELD=1
fi

STAMP="$(TZ=Asia/Seoul date +%Y%m%d-%H%M%S)"
while [ -e "backups/smart_planner-$STAMP.sql.gz" ] || [ -e "backups/smart_planner-$STAMP.sql.gz.part" ]; do
  sleep 1
  STAMP="$(TZ=Asia/Seoul date +%Y%m%d-%H%M%S)"
done
FINAL="backups/smart_planner-$STAMP.sql.gz"
PART="$FINAL.part"

fail() {
  rm -f "$PART"
  echo "BACKUP-FAILED: $1" >&2
  exit 1
}

# grep -q 는 일찍 끝나 zcat 이 파이프 끊김으로 실패하므로 grep -c 로 센다
last_line_ok() { zcat "$1" | tail -n 1 | grep -qF 'Dump completed'; }
has_users_table() {
  local n
  n="$(zcat "$1" | grep -cF 'CREATE TABLE `users`' || true)"
  [ "${n:-0}" -ge 1 ]
}

if ! $DOCKER exec "$MYSQL_CONTAINER" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump -uroot --single-transaction --no-tablespaces --set-gtid-purged=OFF --databases smart_planner' | gzip > "$PART"; then
  fail "mysqldump 가 실패했습니다 (MySQL 컨테이너 이름·상태를 확인하세요)"
fi
if ! last_line_ok "$PART"; then
  fail "백업이 끝까지 되지 않았습니다"
fi
# REQUIRE_USERS=0 은 restore-db.sh 가 반쯤 된 DB 를 지우기 전에만 쓴다
if [ "${REQUIRE_USERS:-1}" = "1" ] && ! has_users_table "$PART"; then
  fail "백업에 users 표가 없습니다"
fi

mv "$PART" "$FINAL"
echo "BACKUP-OK $FINAL ($(wc -c < "$FINAL") bytes)"

# 멈춤(hold)이거나 DB 를 바꾸던 흔적이 있으면 지우지 않는다 (복구에 쓸 백업 보존). KEEP=0 도 지우지 않는다
if [ "$KEEP" -gt 0 ] && [ ! -e state/hold ] && [ ! -e state/db-in-progress ]; then
  ls -1t backups/smart_planner-*.sql.gz | tail -n +"$((KEEP + 1))" | xargs -r rm --
fi
