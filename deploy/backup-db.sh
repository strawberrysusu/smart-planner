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
#
# MySQL 관리자 비밀번호는 MySQL 컨테이너 안의 환경변수를 컨테이너 안에서만 쓴다 (화면에 나오지 않는다).
# --single-transaction 이라 백업하는 동안에도 표를 잠그지 않는다 (앱을 멈추지 않아도 된다).
set -euo pipefail

# 내 PC 에서 연습할 때는 DOCKER=docker, MYSQL_CONTAINER=다른이름 처럼 바꿔서 실행할 수 있다
DOCKER="${DOCKER:-sudo -n docker}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"
KEEP="${KEEP:-60}"

cd "$(dirname "$0")"
mkdir -p backups

STAMP="$(TZ=Asia/Seoul date +%Y%m%d-%H%M%S)"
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
if ! has_users_table "$PART"; then
  fail "백업에 users 표가 없습니다"
fi

mv "$PART" "$FINAL"
echo "BACKUP-OK $FINAL ($(wc -c < "$FINAL") bytes)"

# 정식 이름(검사를 통과한 것)만 세어서 최근 KEEP 개만 남긴다 (KEEP=0 이면 지우지 않는다)
if [ "$KEEP" -gt 0 ]; then
  ls -1t backups/smart_planner-*.sql.gz | tail -n +"$((KEEP + 1))" | xargs -r rm --
fi
