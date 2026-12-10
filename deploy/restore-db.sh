#!/usr/bin/env bash
# 백업 파일로 플래너 DB(smart_planner)를 통째로 되돌린다.
# 백업 뒤에 들어온 데이터는 모두 사라지므로, 사용자에게 먼저 묻고 나서만 쓴다.
#
# 쓰는 법 (서버의 /home/ubuntu/smart-planner 에서):
#   bash restore-db.sh backups/smart_planner-20261209-051438.sql.gz
#
# 하는 일 (한 단계라도 실패하면 그 자리에서 멈춘다):
#   1. 백업 파일이 끝까지 된 것인지 본다
#   2. 플래너 컨테이너를 멈춘다 (켜진 채로 되돌리면, 되돌리기 전 회원의 로그인이 남아
#      같은 번호를 다시 받은 새 회원으로 쓰일 수 있다. 다시 켜면 메모리에 있던 로그인은 모두 풀린다)
#   3. 지금 DB 를 먼저 백업한다 (되돌리기가 잘못이었을 때 돌아올 곳). 실패하면 플래너를 다시 켜고 멈춘다
#      - 이 백업은 오래된 백업을 지우지 않는다 (KEEP=0). 지우면 되돌리려던 파일이 지워질 수 있었다
#      - 지금 DB 에 users 표가 없으면(새 서버, 빈 DB) 지킬 것이 없으므로 이 백업을 건너뛴다
#   4. smart_planner DB 를 지우고 빈 DB 로 다시 만든 뒤 백업을 읽어 들인다
#      (기존 DB 위에 읽으면 백업 뒤에 생긴 표(목표·면접 등)가 남아서, 예전 회원 번호를 받은
#       새 회원에게 남의 데이터가 붙을 수 있다. 그래서 언제나 빈 DB 에 읽는다)
#   5. 표가 있는지 확인한 다음에만 플래너를 다시 켠다. 4·5 가 실패하면 플래너는 멈춘 채로 둔다
#
# planner 계정의 권한(smart_planner.*)은 DB 를 지워도 남아 있어서 다시 줄 필요가 없다.
set -euo pipefail

DOCKER="${DOCKER:-sudo -n docker}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"
# 내 PC 에서 DB 부분만 연습할 때 SKIP_APP=1 (플래너 컨테이너를 멈추고 켜는 단계를 건너뛴다)
SKIP_APP="${SKIP_APP:-0}"

FILE="${1:-}"
cd "$(dirname "$0")"

if [ -z "$FILE" ] || [ ! -s "$FILE" ]; then
  echo "되돌릴 백업 파일을 적어 주세요. 예: bash restore-db.sh backups/smart_planner-20261209-051438.sql.gz" >&2
  exit 1
fi
# 백업 파일 검사 (backup-db.sh 와 같은 방법. grep -q 대신 끝까지 읽는 grep -c 로 센다)
USERS_LINES="$(zcat "$FILE" | grep -cF 'CREATE TABLE `users`' || true)"
if ! zcat "$FILE" | tail -n 1 | grep -qF 'Dump completed' || [ "${USERS_LINES:-0}" -lt 1 ]; then
  echo "끝까지 된 백업 파일이 아닙니다. 아무것도 바꾸지 않았습니다: $FILE" >&2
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

echo "1/5 백업 파일 확인: $FILE"
if ! echo "SELECT 1;" | root_sql > /dev/null; then
  echo "MySQL 에 접속하지 못했습니다 ($MYSQL_CONTAINER). 아무것도 바꾸지 않았습니다." >&2
  exit 1
fi

echo "2/5 플래너를 멈춥니다 (DB 는 켜 둡니다)"
if [ "$SKIP_APP" != "1" ]; then
  $DOCKER compose stop smart-planner
fi

echo "3/5 지금 DB 를 먼저 백업합니다"
HAS_USERS_NOW="$(echo "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'smart_planner' AND table_name = 'users';" | root_sql)"
if [ "$HAS_USERS_NOW" != "1" ]; then
  echo "    지금 DB 에 users 표가 없습니다 (새 서버이거나 비어 있음). 지킬 데이터가 없어서 이 백업은 건너뜁니다."
elif ! KEEP=0 bash ./backup-db.sh; then
  echo "지금 DB 를 백업하지 못해서 되돌리지 않았습니다. 플래너를 다시 켭니다." >&2
  start_app || true
  exit 1
fi
# 3단계 뒤에도 되돌릴 파일이 그대로 있는지 한 번 더 본다. 없으면 DB 를 지우지 않는다
if [ ! -s "$FILE" ]; then
  echo "되돌릴 백업 파일이 보이지 않습니다. DB 는 지우지 않았습니다: $FILE" >&2
  start_app || true
  exit 1
fi

echo "4/5 smart_planner DB 를 비우고 백업을 읽어 들입니다"
root_sql <<'SQL'
DROP DATABASE IF EXISTS smart_planner;
CREATE DATABASE smart_planner CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SQL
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

echo "5/5 플래너를 켭니다 (백업 뒤에 생긴 표나 열이 있으면 켜질 때 비어 있는 채로 다시 만들어집니다)"
start_app
echo "RESTORE-OK"
