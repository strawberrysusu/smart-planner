#!/usr/bin/env bash
# 플래너 DB(smart_planner)를 이 폴더의 backups/ 에 백업한다.
#
# 쓰는 법 (서버의 /home/ubuntu/smart-planner 에서):
#   bash backup-db.sh
#
# - 끝까지 된 백업만 정식 이름(smart_planner-날짜-시각.sql.gz)을 받는다.
#   쓰는 동안에는 .part 이름으로 쓰고, 검사를 통과해야 이름을 바꾼다. 실패하면 .part 는 지운다.
#   그래서 실패한 백업이 "최근 10개"에 섞여서 좋은 백업을 밀어내지 않는다.
# - 검사: 마지막 줄이 "Dump completed" 인지, users 표를 만드는 줄이 들어 있는지.
# - 성공하면 "BACKUP-OK 파일 (크기)" 를, 실패하면 "BACKUP-FAILED: 까닭" 을 찍고 1 로 끝난다.
# - 정식 이름의 백업은 최근 60개만 남긴다 (KEEP 로 바꿀 수 있다).
#   매일 04:10 의 백업(planner-backup.timer)과 자동 배포 직전의 백업이 같은 곳에 쌓이므로 넉넉히 둔다.
# - 자동 배포(auto-deploy.sh)·되돌리기(restore-db.sh)와 같은 잠금을 쓴다. 그 둘이 DB 를 바꾸는 도중에는 백업하지 않고 기다린다.
#   그 둘이 이 스크립트를 부를 때는 이미 잠금을 잡고 있으므로(PLANNER_LOCK_HELD=1) 다시 잡지 않는다.
# - 같은 초에 두 번 불려도 앞의 백업 파일을 덮어쓰지 않는다 (이름이 겹치면 1초 기다린다).
#
# MySQL 관리자 비밀번호는 MySQL 컨테이너 안의 환경변수를 컨테이너 안에서만 쓴다 (화면에 나오지 않는다).
# --single-transaction 이라 백업하는 동안에도 표를 잠그지 않는다 (앱을 멈추지 않아도 된다).
set -euo pipefail

# 내 PC 에서 연습할 때는 DOCKER=docker, MYSQL_CONTAINER=다른이름 처럼 바꿔서 실행할 수 있다
DOCKER="${DOCKER:-sudo -n docker}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"
KEEP="${KEEP:-60}"
# 다른 작업이 끝나기를 기다리는 시간(초). planner-backup.service 의 제한 시간(300초)보다 짧게 둔다
LOCK_WAIT="${LOCK_WAIT:-240}"

cd "$(dirname "$0")"
mkdir -p backups state

# flock 이 없는 곳(내 PC 의 Git Bash 등)에서는 잠그지 않는다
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

# 백업 파일 검사. grep -q 는 찾자마자 끝나서 큰 파일이면 zcat 이 "파이프 끊김"으로 실패한 것처럼 보이므로,
# 끝까지 읽는 grep -c 로 센다
last_line_ok() { zcat "$1" | tail -n 1 | grep -qF 'Dump completed'; }
has_users_table() {
  local n
  n="$(zcat "$1" | grep -cF 'CREATE TABLE `users`' || true)"
  [ "${n:-0}" -ge 1 ]
}

# mysqldump 가 실패하면 pipefail 때문에 이 줄 전체가 실패로 끝난다
if ! $DOCKER exec "$MYSQL_CONTAINER" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump -uroot --single-transaction --no-tablespaces --set-gtid-purged=OFF --databases smart_planner' | gzip > "$PART"; then
  fail "mysqldump 가 실패했습니다 (MySQL 컨테이너 이름·상태를 확인하세요)"
fi
if ! last_line_ok "$PART"; then
  fail "백업이 끝까지 되지 않았습니다"
fi
# restore-db.sh 가 반쯤 된 DB(표는 있는데 users 표가 없음)를 지우기 전에 남아 있는 것이라도 담아 둘 때만 REQUIRE_USERS=0 으로 부른다
if [ "${REQUIRE_USERS:-1}" = "1" ] && ! has_users_table "$PART"; then
  fail "백업에 users 표가 없습니다"
fi

mv "$PART" "$FINAL"
echo "BACKUP-OK $FINAL ($(wc -c < "$FINAL") bytes)"

# 정식 이름(검사를 통과한 것)만 세어서 최근 KEEP 개만 남긴다 (KEEP=0 이면 지우지 않는다)
# 자동 배포가 "멈춤"(state/hold)이거나 DB 를 바꾸던 흔적(state/db-in-progress)이 있는 동안에는 지우지 않는다.
# 복구에 써야 할 백업이 오래됐다는 까닭으로 지워지면 안 된다
if [ "$KEEP" -gt 0 ] && [ ! -e state/hold ] && [ ! -e state/db-in-progress ]; then
  ls -1t backups/smart_planner-*.sql.gz | tail -n +"$((KEEP + 1))" | xargs -r rm --
fi
