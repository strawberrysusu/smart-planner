#!/usr/bin/env bash
# 백업 파일로 smart_planner DB 를 통째로 되돌린다. 백업 뒤의 데이터는 사라지므로 사용자에게 먼저 묻는다.
# 쓰는 법: bash restore-db.sh backups/smart_planner-20261209-051438.sql.gz
# 하는 일과 까닭은 docs/deploy.md "되돌리기".
set -euo pipefail

DOCKER="${DOCKER:-sudo -n docker}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"
# DB 부분만 연습할 때 SKIP_APP=1
SKIP_APP="${SKIP_APP:-0}"
# 초. 새 버전을 올리는 중이면 길게는 10분쯤 걸린다
LOCK_WAIT="${LOCK_WAIT:-900}"

FILE="${1:-}"
cd "$(dirname "$0")"
mkdir -p state

if [ -z "$FILE" ] || [ ! -s "$FILE" ]; then
  echo "되돌릴 백업 파일을 적어 주세요. 예: bash restore-db.sh backups/smart_planner-20261209-051438.sql.gz" >&2
  exit 1
fi

# flock 이 없는 곳(Git Bash 등)에서는 잠그지 않는다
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

# grep -q 는 일찍 끝나 zcat 이 파이프 끊김으로 실패하므로 grep -c 로 센다
USERS_LINES="$(zcat "$FILE" | grep -cF 'CREATE TABLE `users`' || true)"
if ! zcat "$FILE" | tail -n 1 | grep -qF 'Dump completed' || [ "${USERS_LINES:-0}" -lt 1 ]; then
  echo "끝까지 된 백업 파일이 아닙니다. 아무것도 바꾸지 않았습니다: $FILE" >&2
  exit 1
fi
# 다른 DB 이름의 USE 줄이 있으면 그 DB 에 읽혀 smart_planner 가 빈 채로 남는다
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
  $DOCKER compose start smart-planner || return 1
  for _ in $(seq 1 60); do
    if curl -fsS --max-time 5 -o /dev/null http://127.0.0.1:8090/; then
      echo "UP"
      return 0
    fi
    sleep 2
  done
  echo "NOT UP: sudo -n docker logs --tail 100 smart-planner 를 보세요" >&2
  return 1
}

# 원래 멈춰 있던 앱은 실패해도 다시 켜지 않는다 (반쯤 된 DB 로 열릴 수 있다)
HELD=0
if [ -e state/hold ] || [ -e state/db-in-progress ]; then
  HELD=1
fi
WAS_RUNNING=0
if [ "$SKIP_APP" != "1" ] && [ "$($DOCKER inspect -f '{{.State.Running}}' smart-planner 2>/dev/null || true)" = "true" ]; then
  WAS_RUNNING=1
fi
# 자동 배포가 끊긴 흔적의 2~4줄. 그 빌드를 끝난 것으로 적지 않으면 복구한 DB 를 또 지운다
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
# users 표가 없어도 표가 있으면(반쯤 된 DB) 남은 것을 백업한다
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
if [ ! -s "$FILE" ]; then
  echo "되돌릴 백업 파일이 보이지 않습니다. DB 는 지우지 않았습니다: $FILE" >&2
  restart_if_it_was_running
  exit 1
fi

echo "4/5 smart_planner DB 를 비우고 백업을 읽어 들입니다"
# 도중에 끊기면 자동 배포가 멈춘다. 첫 줄 = 다시 되돌릴 파일, 2~4줄은 끊겼던 빌드 정보를 이어 적는다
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
if [ "$SKIP_APP" = "1" ]; then
  if [ "$HELD" = "0" ]; then
    rm -f state/db-in-progress
  fi
  echo "5/5 DB만 복원했습니다. 앱 기동을 생략하고 기존 자동 배포 차단 상태를 유지합니다."
  echo "RESTORE-OK"
  exit 0
fi

if [ -n "$PENDING_RUN" ]; then
  echo "$PENDING_SEEN" > state/last-handled
  if [ "$PENDING_RUN" -gt "$(cat state/last-reset-run 2>/dev/null || echo 0)" ]; then
    echo "$PENDING_RUN" > state/last-reset-run
  fi
  echo "$(TZ=Asia/Seoul date '+%F %T') restore-db.sh: DB 를 바꾸다 끊겼던 빌드 ${PENDING_COMMIT:0:7}(실행 $PENDING_RUN)를 끝난 것으로 적었습니다" >> state/auto-deploy.log
  echo "    끊겼던 빌드(실행 $PENDING_RUN)는 끝난 것으로 적었습니다. 다시 올리려면 깃허브에서 Run workflow 로 새로 실행하세요."
fi

echo "5/5 복원한 DB로 플래너 기동을 확인합니다"
if ! start_app; then
  echo "기동 실패로 자동 배포를 차단한 채 둡니다. 백업과 jar 버전, Flyway 이력과 로그를 확인하세요." >&2
  $DOCKER compose stop smart-planner || echo "앱 중지 실패. 컨테이너 상태를 확인하세요." >&2
  exit 1
fi
rm -f state/db-in-progress state/hold
echo "RESTORE-OK"
