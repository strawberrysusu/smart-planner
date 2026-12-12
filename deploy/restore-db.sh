#!/usr/bin/env bash
# 백업 파일로 플래너 DB(smart_planner)를 통째로 되돌린다.
# 백업 뒤에 들어온 데이터는 모두 사라지므로, 사용자에게 먼저 묻고 나서만 쓴다.
#
# 쓰는 법 (서버의 /home/ubuntu/smart-planner 에서):
#   bash restore-db.sh backups/smart_planner-20261209-051438.sql.gz
#
# 자동 배포(auto-deploy.sh)·백업(backup-db.sh)과 같은 잠금을 쓴다. 자동 배포가 돌고 있으면 끝날 때까지 기다렸다가 시작하고,
# 되돌리는 동안에는 자동 배포가 끼어들지 않는다. 그래서 자동 배포 타이머를 따로 멈출 필요가 없다.
#
# 하는 일 (한 단계라도 실패하면 그 자리에서 멈춘다):
#   1. 백업 파일이 끝까지 된 것인지, smart_planner DB 의 백업이 맞는지 본다
#   2. 플래너 컨테이너를 멈춘다 (켜진 채로 되돌리면, 되돌리기 전 회원의 로그인이 남아
#      같은 번호를 다시 받은 새 회원으로 쓰일 수 있다. 다시 켜면 메모리에 있던 로그인은 모두 풀린다)
#   3. 지금 DB 를 먼저 백업한다 (되돌리기가 잘못이었을 때 돌아올 곳). 실패하면 플래너를 다시 켜고 멈춘다
#      - 이 백업은 오래된 백업을 지우지 않는다 (KEEP=0). 지우면 되돌리려던 파일이 지워질 수 있었다
#      - 지금 DB 에 표가 하나도 없으면(새 서버, 빈 DB) 지킬 것이 없으므로 이 백업을 건너뛴다.
#        표는 있는데 users 표가 없으면(반쯤 된 DB) 남아 있는 것을 그대로 백업해 둔다
#      - 시작할 때 이미 멈춰 있던 앱(자동 배포의 "멈춤" 상태 등)은 여기서 실패해도 다시 켜지 않는다
#   4. smart_planner DB 를 지우고 빈 DB 로 다시 만든 뒤 백업을 읽어 들인다
#      (기존 DB 위에 읽으면 백업 뒤에 생긴 표(목표·면접 등)가 남아서, 예전 회원 번호를 받은
#       새 회원에게 남의 데이터가 붙을 수 있다. 그래서 언제나 빈 DB 에 읽는다)
#   5. 표가 있는지 확인한 다음에만 플래너를 다시 켠다. 4·5 가 실패하면 플래너는 멈춘 채로 둔다
#
# 4·5 를 하는 동안 state/db-in-progress 를 남긴다. 그 도중에 끊기면 자동 배포가 이 파일을 보고 새 버전을 올리지 않는다(멈춤).
# 끝까지 성공하면 이 파일과 state/hold(자동 배포가 "사람이 봐야 함"으로 멈춘 표시)를 지운다.
# 자동 배포가 DB 를 지우다 끊긴 뒤라면, 끊겼던 그 빌드를 끝난 것으로 적는다 (복구한 DB 를 같은 빌드가 또 지우지 않게).
#
# planner 계정의 권한(smart_planner.*)은 DB 를 지워도 남아 있어서 다시 줄 필요가 없다.
set -euo pipefail

DOCKER="${DOCKER:-sudo -n docker}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"
# 내 PC 에서 DB 부분만 연습할 때 SKIP_APP=1 (플래너 컨테이너를 멈추고 켜는 단계를 건너뛴다)
SKIP_APP="${SKIP_APP:-0}"
# 자동 배포가 끝나기를 기다리는 시간(초). 새 버전을 올리는 중이면 길게는 10분쯤 걸린다
LOCK_WAIT="${LOCK_WAIT:-900}"

FILE="${1:-}"
cd "$(dirname "$0")"
mkdir -p state

if [ -z "$FILE" ] || [ ! -s "$FILE" ]; then
  echo "되돌릴 백업 파일을 적어 주세요. 예: bash restore-db.sh backups/smart_planner-20261209-051438.sql.gz" >&2
  exit 1
fi

# flock 이 없는 곳(내 PC 의 Git Bash 등)에서는 잠그지 않는다
if [ "${PLANNER_LOCK_HELD:-0}" != "1" ] && command -v flock > /dev/null 2>&1; then
  exec 9> state/auto-deploy.lock
  if ! flock -n 9; then
    echo "자동 배포나 백업이 돌고 있습니다. 끝날 때까지 기다립니다 (길게는 ${LOCK_WAIT}초)..."
    if ! flock -w "$LOCK_WAIT" 9; then
      echo "다른 작업이 끝나지 않아서 되돌리지 않았습니다. 아무것도 바꾸지 않았습니다." >&2
      exit 1
    fi
  fi
  export PLANNER_LOCK_HELD=1
fi

# 백업 파일 검사 (backup-db.sh 와 같은 방법. grep -q 대신 끝까지 읽는 grep -c 로 센다)
USERS_LINES="$(zcat "$FILE" | grep -cF 'CREATE TABLE `users`' || true)"
if ! zcat "$FILE" | tail -n 1 | grep -qF 'Dump completed' || [ "${USERS_LINES:-0}" -lt 1 ]; then
  echo "끝까지 된 백업 파일이 아닙니다. 아무것도 바꾸지 않았습니다: $FILE" >&2
  exit 1
fi
# 다른 DB 의 백업이 아닌지 본다. backup-db.sh 는 "USE `smart_planner`;" 한 줄을 넣는다.
# 다른 이름의 USE 줄이 있으면, 읽어 들일 때 그 DB 로 들어가고 smart_planner 는 빈 채로 남는다
OUR_USE="$(zcat "$FILE" | grep -cxF 'USE `smart_planner`;' || true)"
OTHER_USE="$(zcat "$FILE" | grep -E '^USE ' | grep -vcxF 'USE `smart_planner`;' || true)"
if [ "${OUR_USE:-0}" -lt 1 ] || [ "${OTHER_USE:-0}" -gt 0 ]; then
  echo "smart_planner DB 의 백업이 아닙니다 (USE \`smart_planner\`; 줄이 없거나 다른 DB 이름이 들어 있음). 아무것도 바꾸지 않았습니다: $FILE" >&2
  exit 1
fi

root_sql() {
  $DOCKER exec -i "$MYSQL_CONTAINER" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N'
}

start_app() {
  if [ "$SKIP_APP" = "1" ]; then
    return 0
  fi
  $DOCKER compose start smart-planner
  for _ in $(seq 1 60); do
    if curl -fsS -o /dev/null http://127.0.0.1:8090/; then
      echo "UP"
      return 0
    fi
    sleep 2
  done
  echo "NOT UP: sudo -n docker logs --tail 100 smart-planner 를 보세요" >&2
  return 1
}

# 시작할 때의 상태를 기억한다. 원래 멈춰 있던 앱(자동 배포가 "멈춤"으로 세워 둔 것 등)은
# 되돌리기가 DB 를 바꾸기 전에 실패하더라도 다시 켜지 않는다 (반쯤 된 DB 로 사이트가 열리면 안 된다)
HELD=0
if [ -e state/hold ] || [ -e state/db-in-progress ]; then
  HELD=1
fi
WAS_RUNNING=0
if [ "$SKIP_APP" != "1" ] && [ "$($DOCKER inspect -f '{{.State.Running}}' smart-planner 2>/dev/null || true)" = "true" ]; then
  WAS_RUNNING=1
fi
# 자동 배포가 DB 를 지우다 끊긴 흔적(state/db-in-progress)이면 둘째 줄부터 그 빌드의 실행 번호·커밋·build-info 지문이 있다.
# 되돌리기에 성공하면 그 빌드를 "끝난 것"으로 적는다. 그러지 않으면, 자동 배포가 이 흔적을 보기 전에 손으로 먼저 복구했을 때
# 같은 빌드가 처음부터 다시 돌아서 복구한 DB 를 또 지운다
PENDING_RUN=""
PENDING_COMMIT=""
PENDING_SEEN=""
if [ -e state/db-in-progress ]; then
  M_RUN="$(sed -n '2p' state/db-in-progress)"
  M_COMMIT="$(sed -n '3p' state/db-in-progress)"
  M_SEEN="$(sed -n '4p' state/db-in-progress)"
  if [[ "$M_RUN" =~ ^[0-9]{1,9}$ ]] && [[ "$M_COMMIT" =~ ^[0-9a-f]{40}$ ]] && [[ "$M_SEEN" =~ ^[0-9a-f]{64}$ ]]; then
    PENDING_RUN="$M_RUN"
    PENDING_COMMIT="$M_COMMIT"
    PENDING_SEEN="$M_SEEN"
  fi
fi
restart_if_it_was_running() {
  if [ "$WAS_RUNNING" = "1" ] && [ "$HELD" = "0" ]; then
    echo "플래너를 다시 켭니다." >&2
    start_app || true
  elif [ "$SKIP_APP" != "1" ]; then
    echo "플래너는 멈춘 채로 둡니다 (시작할 때 이미 멈춰 있었거나 '멈춤' 상태였습니다)." >&2
  fi
}

echo "1/5 백업 파일 확인: $FILE"
if ! echo "SELECT 1;" | root_sql > /dev/null; then
  echo "MySQL 에 접속하지 못했습니다 ($MYSQL_CONTAINER). 아무것도 바꾸지 않았습니다." >&2
  exit 1
fi

echo "2/5 플래너를 멈춥니다 (DB 는 켜 둡니다)"
if [ "$SKIP_APP" != "1" ]; then
  if ! $DOCKER compose stop smart-planner; then
    echo "플래너를 멈추지 못했습니다. 아무것도 바꾸지 않았습니다." >&2
    exit 1
  fi
  if [ "$($DOCKER inspect -f '{{.State.Running}}' smart-planner 2>/dev/null || true)" = "true" ]; then
    echo "플래너가 아직 켜져 있습니다. 아무것도 바꾸지 않았습니다." >&2
    exit 1
  fi
fi

echo "3/5 지금 DB 를 먼저 백업합니다"
# 표가 하나도 없을 때만 "지킬 것이 없다"로 본다. 표는 있는데 users 표가 없으면(반쯤 된 DB) 남아 있는 것을 그대로 백업해 둔다
if ! NOW_STATE="$(echo "SELECT COUNT(*), COALESCE(SUM(table_name = 'users'), 0) FROM information_schema.tables WHERE table_schema = 'smart_planner';" | root_sql)"; then
  echo "DB 에 물어보지 못해서 되돌리지 않았습니다." >&2
  restart_if_it_was_running
  exit 1
fi
read -r TABLES_NOW USERS_NOW <<< "$NOW_STATE"
SAFETY_OK=1
if [ "${TABLES_NOW:-x}" = "0" ]; then
  echo "    지금 DB 에 표가 하나도 없습니다 (새 서버이거나 비어 있음). 지킬 데이터가 없어서 이 백업은 건너뜁니다."
elif [ "${USERS_NOW:-x}" = "1" ]; then
  KEEP=0 bash ./backup-db.sh || SAFETY_OK=0
elif [ "${USERS_NOW:-x}" = "0" ]; then
  echo "    지금 DB 에 표는 있는데 users 표가 없습니다 (반쯤 된 DB). 남아 있는 것을 그대로 백업해 둡니다."
  KEEP=0 REQUIRE_USERS=0 bash ./backup-db.sh || SAFETY_OK=0
else
  SAFETY_OK=0
fi
if [ "$SAFETY_OK" != "1" ]; then
  echo "지금 DB 를 백업하지 못해서 되돌리지 않았습니다." >&2
  restart_if_it_was_running
  exit 1
fi
# 3단계 뒤에도 되돌릴 파일이 그대로 있는지 한 번 더 본다. 없으면 DB 를 지우지 않는다
if [ ! -s "$FILE" ]; then
  echo "되돌릴 백업 파일이 보이지 않습니다. DB 는 지우지 않았습니다: $FILE" >&2
  restart_if_it_was_running
  exit 1
fi

echo "4/5 smart_planner DB 를 비우고 백업을 읽어 들입니다"
# 여기부터 끝까지 성공할 때까지 흔적을 남긴다 (도중에 끊기면 자동 배포가 보고 멈춘다). 첫 줄 = 다시 되돌릴 때 쓸 파일
# 끊겼던 빌드의 정보가 있었으면 그대로 이어 적는다 (이 되돌리기마저 끊겨도 자동 배포가 그 빌드를 알아본다)
printf '%s\n%s\n%s\n%s\n' "$FILE" "$PENDING_RUN" "$PENDING_COMMIT" "$PENDING_SEEN" > state/db-in-progress
if ! root_sql <<'SQL'
DROP DATABASE IF EXISTS smart_planner;
CREATE DATABASE smart_planner CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SQL
then
  echo "DB 를 비우다가 실패했습니다. 플래너는 멈춘 채로 둡니다. MySQL 상태를 본 뒤 같은 명령을 다시 실행하세요." >&2
  exit 1
fi
if ! zcat "$FILE" | root_sql; then
  echo "백업을 읽다가 실패했습니다. 플래너는 멈춘 채로 둡니다. 3단계에서 만든 백업으로 다시 되돌리세요." >&2
  exit 1
fi

TABLES="$(echo "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'smart_planner';" | root_sql)"
HAS_USERS="$(echo "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'smart_planner' AND table_name = 'users';" | root_sql)"
if [ "$HAS_USERS" != "1" ]; then
  echo "되돌린 DB 에 users 표가 없습니다(표 ${TABLES}개). 플래너는 멈춘 채로 둡니다." >&2
  exit 1
fi
USERS="$(echo "SELECT COUNT(*) FROM smart_planner.users;" | root_sql)"
echo "되돌린 DB: 표 ${TABLES}개, 회원 ${USERS}명"
# DB 가 다시 멀쩡해졌다. 흔적과, 자동 배포가 남긴 "멈춤" 표시를 지운다
if [ -n "$PENDING_RUN" ]; then
  echo "$PENDING_SEEN" > state/last-handled
  if [ "$PENDING_RUN" -gt "$(cat state/last-reset-run 2>/dev/null || echo 0)" ]; then
    echo "$PENDING_RUN" > state/last-reset-run
  fi
  echo "$(TZ=Asia/Seoul date '+%F %T') restore-db.sh: DB 를 바꾸다 끊겼던 빌드 ${PENDING_COMMIT:0:7}(실행 $PENDING_RUN)를 끝난 것으로 적었습니다" >> state/auto-deploy.log
  echo "    끊겼던 빌드(실행 $PENDING_RUN)는 끝난 것으로 적었습니다. 다시 올리려면 깃허브에서 Run workflow 로 새로 실행하세요."
fi
rm -f state/db-in-progress state/hold

echo "5/5 플래너를 켭니다 (백업 뒤에 생긴 표나 열이 있으면 켜질 때 비어 있는 채로 다시 만들어집니다)"
start_app
echo "RESTORE-OK"
