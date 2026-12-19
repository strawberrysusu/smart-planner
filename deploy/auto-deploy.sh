#!/usr/bin/env bash
# 서버가 깃허브 릴리스 "live" 의 새 빌드를 받아 올린다. 흐름·운영 명령은 docs/deploy.md "자동 배포".
# 자동으로 바꾸는 것은 jar 뿐이다. 스크립트·설정까지 받으면 저장소 쓰기 권한이 서버 관리자 권한이 된다.
set -euo pipefail
umask 022

REPO="${REPO:-strawberrysusu/smart-planner}"
BASE_URL="${BASE_URL:-https://github.com/${REPO}/releases/download/live}"
# https 만 허용한다. 서버에서 연습할 때만 CURL_PROTO='=file'
CURL_PROTO="${CURL_PROTO:-=https}"
DOCKER="${DOCKER:-sudo -n docker}"
APP_URL="${APP_URL:-http://127.0.0.1:8090}"
# 초 단위. 이 서버에서 앱은 15~20초면 켜진다
WAIT_SECONDS="${WAIT_SECONDS:-180}"
# nginx 가 읽을 수 있어야 한다
STATUS_DIR="${STATUS_DIR:-/var/www/planner-status}"
MAX_TRIES="${MAX_TRIES:-5}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"

cd "$(dirname "$0")"
mkdir -p state app

# restore-db.sh·backup-db.sh 와 같은 잠금. 자동 배포는 기다리지 않고 다음 차례에 다시 본다
exec 9> state/auto-deploy.lock
if ! flock -n 9; then
  exit 0
fi
export PLANNER_LOCK_HELD=1

if [ -f state/auto-deploy.log ] && [ "$(wc -c < state/auto-deploy.log)" -gt 1048576 ]; then
  tail -n 2000 state/auto-deploy.log > state/auto-deploy.log.tmp && mv -f state/auto-deploy.log.tmp state/auto-deploy.log
fi

say() { echo "$(TZ=Asia/Seoul date '+%F %T') $*" | tee -a state/auto-deploy.log; }

TMP="$(mktemp -d state/tmp.XXXXXX)"
trap 'rm -rf "$TMP"' EXIT

COMMIT=""
RUN="0"
SHORT=""
SEEN=""
BACKUP_FILE=""
HAS_USERS="0"

# $1 = ok | rolled-back | failed, $2 = 팀원이 읽을 한 줄
write_status() {
  [ -d "$STATUS_DIR" ] && [ -w "$STATUS_DIR" ] || return 0
  python3 - "$STATUS_DIR/deploy-status.json" "$1" "$2" "$COMMIT" "$RUN" <<'PY' || true
import datetime, json, os, sys
path, state, message, commit, run = sys.argv[1:6]
kst = datetime.timezone(datetime.timedelta(hours=9))
data = {
    "state": state,
    "message": message,
    "commit": commit,
    "short": commit[:7],
    "run": int(run) if run.isdigit() else 0,
    "at": datetime.datetime.now(kst).strftime("%Y-%m-%d %H:%M:%S KST"),
}
tmp = path + ".tmp"
with open(tmp, "w", encoding="utf-8") as f:
    json.dump(data, f, ensure_ascii=False)
    f.write("\n")
os.chmod(tmp, 0o644)
os.replace(tmp, path)
PY
}

http_code() { curl -s -o /dev/null --max-time 5 -w '%{http_code}' "$1" 2>/dev/null || true; }

restart_count() { $DOCKER inspect -f '{{.RestartCount}}' smart-planner 2>/dev/null || echo 0; }

# 관리자 비밀번호는 MySQL 컨테이너 안에서만 읽는다
root_sql() {
  $DOCKER exec -i "$MYSQL_CONTAINER" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N'
}

# "표수 users(1/0)" 를 찍는다. 물어보지 못하면 실패한다. 부르는 쪽은 실패를 "비었다"로 치면 안 된다
db_tables() {
  local out t u
  out="$(echo "SELECT COUNT(*), COALESCE(SUM(table_name = 'users'), 0) FROM information_schema.tables WHERE table_schema = 'smart_planner';" | root_sql 2>/dev/null)" || return 1
  read -r t u <<< "$out"
  case "$t" in ''|*[!0-9]*) return 1 ;; esac
  case "$u" in 0|1) ;; *) return 1 ;; esac
  echo "$t $u"
}

users_table_count() {
  local s
  s="$(db_tables)" || return 1
  echo "${s#* }"
}

# planner 계정의 권한(smart_planner.*)은 DB 를 지워도 남는다
empty_db() {
  root_sql <<'SQL'
DROP DATABASE IF EXISTS smart_planner;
CREATE DATABASE smart_planner CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SQL
}

app_running() { [ "$($DOCKER inspect -f '{{.State.Running}}' smart-planner 2>/dev/null || true)" = "true" ]; }

stop_app() {
  $DOCKER compose stop smart-planner >> state/auto-deploy.log 2>&1 || return 1
  ! app_running
}

# jar 도 DB 도 바꾸지 않았을 때만 쓴다
start_app() {
  $DOCKER compose start smart-planner >> state/auto-deploy.log 2>&1 || true
}

recreate_app() {
  # --force-recreate 로 재시작 횟수도 0 부터 센다
  $DOCKER compose up -d --no-deps --force-recreate smart-planner >> state/auto-deploy.log 2>&1 || true
}

restore_backup() {
  [ -s "$BACKUP_FILE" ] || return 1
  empty_db >> state/auto-deploy.log 2>&1 || return 1
  zcat "$BACKUP_FILE" | root_sql >> state/auto-deploy.log 2>&1 || return 1
  [ "$(users_table_count || true)" = "1" ]
}

put_back_prev_jar() {
  if [ -f app/smart-planner.jar.prev ]; then
    cp -f app/smart-planner.jar.prev app/smart-planner.jar.new
    mv -f app/smart-planner.jar.new app/smart-planner.jar
  fi
}

# 앱을 멈춘 채 state/hold 를 남긴다. restore-db.sh 가 성공해야 풀린다. $1 = 팀원이 읽을 한 줄
hold() {
  $DOCKER compose stop smart-planner >> state/auto-deploy.log 2>&1 || true
  echo "$(TZ=Asia/Seoul date '+%F %T') $1" > state/hold
  rm -f state/db-in-progress state/tries
  if [ -n "$SEEN" ]; then
    echo "$SEEN" > state/last-handled
  fi
  write_status failed "$1"
  say "멈춤: $1"
  say "앱을 멈춰 두었고 자동 배포도 쉽니다(state/hold). 고치는 법: bash restore-db.sh ${BACKUP_FILE:-<되돌릴 백업 파일>}  (성공하면 앱이 켜지고 hold 도 풀립니다)"
  exit 0
}

# 두 번 이상 다시 켜지면(켜지다 죽으면 도커가 다시 켠다) 기다리지 않고 실패로 본다
wait_new_version() {
  local waited=0 body
  while [ "$waited" -lt "$WAIT_SECONDS" ]; do
    body="$(curl -fsS --max-time 5 "$APP_URL/version.json" 2>/dev/null || true)"
    # 실행 번호까지 봐야 같은 커밋을 다시 빌드한 것과 구분된다
    if [[ "$body" == *"\"$COMMIT\""* ]] && [[ "$body" == *"\"run\":$RUN,"* ]] && [ "$(http_code "$APP_URL/api/auth/me")" = "401" ]; then
      return 0
    fi
    if [ "$(restart_count)" -ge 2 ]; then
      return 1
    fi
    sleep 3
    waited=$((waited + 3))
  done
  return 1
}

# 손으로 올린 jar 는 version.json 이 없을 수 있다
wait_any_version() {
  local waited=0
  while [ "$waited" -lt "$WAIT_SECONDS" ]; do
    if [ "$(http_code "$APP_URL/")" = "200" ] && [ "$(http_code "$APP_URL/api/auth/me")" = "401" ]; then
      return 0
    fi
    sleep 3
    waited=$((waited + 3))
  done
  return 1
}

# ---------- 0. 사람이 봐야 하는 상태면 아무것도 하지 않는다 ----------
if [ -e state/hold ]; then
  exit 0
fi
# DB 를 바꾸다 끊긴 흔적이면 새 버전을 올리지 않는다. 첫 줄 = 되돌릴 백업 파일
if [ -e state/db-in-progress ]; then
  BACKUP_FILE="$(sed -n '1p' state/db-in-progress)"
  if [ -n "$BACKUP_FILE" ]; then
    # 2~4줄(실행 번호·커밋·지문)이 있으면 그 빌드를 처리 끝으로 적어, 복구한 DB 를 또 지우지 않게 한다
    M_RUN="$(sed -n '2p' state/db-in-progress)"
    M_COMMIT="$(sed -n '3p' state/db-in-progress)"
    M_SEEN="$(sed -n '4p' state/db-in-progress)"
    if [[ "$M_RUN" =~ ^[0-9]{1,9}$ ]] && [[ "$M_COMMIT" =~ ^[0-9a-f]{40}$ ]] && [[ "$M_SEEN" =~ ^[0-9a-f]{64}$ ]]; then
      RUN="$M_RUN"
      COMMIT="$M_COMMIT"
      SHORT="${COMMIT:0:7}"
      SEEN="$M_SEEN"
      if [ "$RUN" -gt "$(cat state/last-reset-run 2>/dev/null || echo 0)" ]; then
        echo "$RUN" > state/last-reset-run
      fi
    fi
    hold "지난 작업이 DB 를 바꾸는 도중에 끊겨서 사이트를 멈춰 두었습니다. 서버 관리자가 봐야 합니다. 그 전의 데이터는 서버의 백업에 있습니다. 복구가 끝난 뒤에 Run workflow 로 다시 실행해 주세요."
  fi
  # 첫 줄이 비어 있으면 원래 빈 DB 였다
  rm -f state/db-in-progress
fi

# ---------- 1. 최신 빌드 정보 ----------
if ! curl -fsSL --proto "$CURL_PROTO" --proto-redir "$CURL_PROTO" --max-time 30 -o "$TMP/build-info.json" "$BASE_URL/build-info.json" 2>/dev/null; then
  exit 0
fi

SEEN="$(sha256sum "$TMP/build-info.json" | cut -c1-64)"
if [ "$SEEN" = "$(cat state/last-handled 2>/dev/null || true)" ]; then
  exit 0
fi

# 이 값들은 파일 이름과 주소에 들어가므로 모양을 검사한다
if ! INFO="$(python3 - "$TMP/build-info.json" <<'PY'
import json, re, sys
try:
    d = json.load(open(sys.argv[1], encoding="utf-8"))
except Exception:
    sys.exit(1)
commit, jar, sha, run = (str(d.get(k, "")) for k in ("commit", "jar", "sha256", "run"))
ok = (
    re.fullmatch(r"[0-9a-f]{40}", commit)
    and jar == "smart-planner-%s.jar" % commit[:7]
    and re.fullmatch(r"[0-9a-f]{64}", sha)
    and re.fullmatch(r"[0-9]{1,9}", run)
)
if not ok:
    sys.exit(1)
print(commit, jar, sha, run, "1" if d.get("resetDb") is True else "0")
PY
)"; then
  say "build-info.json 의 모양이 달라서 쓰지 않습니다"
  echo "$SEEN" > state/last-handled
  exit 0
fi
read -r COMMIT JAR SHA256 RUN RESET <<< "$INFO"
SHORT="${COMMIT:0:7}"

DEPLOYED="$(cat state/deployed-commit 2>/dev/null || true)"
DEPLOYED_RUN="$(cat state/deployed-run 2>/dev/null || echo 0)"
# 더 오래된 실행은 올리지 않는다. 같은 커밋도 실행 번호가 크면 새로 올린다
if [ "$RUN" -le "$DEPLOYED_RUN" ]; then
  if [ "$RUN" -lt "$DEPLOYED_RUN" ]; then
    say "빌드 $SHORT(실행 $RUN)는 지금 것(실행 $DEPLOYED_RUN)보다 오래돼서 올리지 않습니다"
  fi
  echo "$SEEN" > state/last-handled
  exit 0
fi

DO_RESET=0
if [ "$RESET" = "1" ] && [ "$RUN" -gt "$(cat state/last-reset-run 2>/dev/null || echo 0)" ]; then
  DO_RESET=1
fi

TRIES=0
if [ "$(cut -d' ' -f1 state/tries 2>/dev/null || true)" = "$SEEN" ]; then
  TRIES="$(cut -d' ' -f2 state/tries)"
fi
give_up_or_retry() {  # $1 = 까닭
  TRIES=$((TRIES + 1))
  echo "$SEEN $TRIES" > state/tries
  if [ "$TRIES" -ge "$MAX_TRIES" ]; then
    say "빌드 $SHORT: $1 (${TRIES}번째, 이 빌드는 그만 시도합니다)"
    echo "$SEEN" > state/last-handled
    write_status failed "$1 사이트는 이전 버전 그대로입니다."
  else
    say "빌드 $SHORT: $1 (${TRIES}번째, 1분 뒤 다시 해 봅니다)"
  fi
  exit 0
}
# jar 도 DB 도 바꾸기 전에만 쓴다. 멈춰 둔 앱은 다시 켠다
abort_unchanged() {  # $1 = 까닭
  if [ "$DO_RESET" = "1" ]; then
    start_app
  fi
  give_up_or_retry "$1"
}

say "새 빌드 $SHORT (실행 $RUN) 를 받습니다. 지금 올라가 있는 것: ${DEPLOYED:0:7} (실행 $DEPLOYED_RUN)$([ "$DO_RESET" = "1" ] && echo " · DB 새로 만들기 요청")"

# ---------- 2. jar 받기와 지문 확인 ----------
if ! curl -fsSL --proto "$CURL_PROTO" --proto-redir "$CURL_PROTO" --max-time 600 -o "$TMP/new.jar" "$BASE_URL/$JAR" 2>/dev/null; then
  give_up_or_retry "jar 를 내려받지 못했습니다."
fi
if [ "$(sha256sum "$TMP/new.jar" | cut -c1-64)" != "$SHA256" ]; then
  give_up_or_retry "받은 jar 의 지문이 build-info.json 과 다릅니다."
fi
if [ "$(wc -c < "$TMP/new.jar")" -lt 10000000 ]; then
  give_up_or_retry "받은 jar 가 너무 작습니다(10MB 미만)."
fi

# ---------- 3. (DB 새로 만들기일 때만) 앱을 먼저 멈춘다 ----------
# 멈춘 뒤에 백업해야 백업과 지우기 사이에 저장된 것이 빠지지 않는다
if [ "$DO_RESET" = "1" ]; then
  if ! stop_app; then
    abort_unchanged "앱을 멈추지 못해서 DB 를 새로 만들지 않았습니다."
  fi
fi

# ---------- 4. DB 백업 (실패하면 바꾸지 않는다) ----------
if ! DB_STATE="$(db_tables)"; then
  abort_unchanged "DB 에 물어보지 못해서 아무것도 바꾸지 않았습니다."
fi
read -r DB_TABLE_COUNT DB_HAS_USERS <<< "$DB_STATE"
# 표는 있는데 users 표가 없으면 반쯤 된 DB 다. "비었다"로 치지 않는다
if [ "$DB_TABLE_COUNT" != "0" ] && [ "$DB_HAS_USERS" != "1" ]; then
  abort_unchanged "DB 에 표는 있는데 users 표가 없습니다. 반쯤 된 상태로 보여서 아무것도 바꾸지 않았습니다. 서버 관리자가 봐야 합니다."
fi
HAS_USERS="$DB_HAS_USERS"
if [ "$HAS_USERS" = "1" ]; then
  if BACKUP_OUT="$(bash ./backup-db.sh 2>&1)"; then
    echo "$BACKUP_OUT" >> state/auto-deploy.log
    BACKUP_FILE="$(echo "$BACKUP_OUT" | sed -n 's/^BACKUP-OK \(backups\/[^ ]*\) .*/\1/p' | head -n 1)"
  else
    echo "$BACKUP_OUT" >> state/auto-deploy.log
    abort_unchanged "DB 백업에 실패해서 새 버전을 올리지 않았습니다."
  fi
  if [ ! -s "$BACKUP_FILE" ]; then
    abort_unchanged "방금 만든 DB 백업 파일을 찾지 못해서 아무것도 바꾸지 않았습니다."
  fi
fi

# ---------- 5. jar 바꿔 끼우기 ----------
# .prev 는 켜지는 것을 확인한 jar 만 된다. 교체 직후 꺼졌다 재시도할 때 새 jar 가 덮으면 돌아갈 곳이 없다
if [ -f app/smart-planner.jar ]; then
  CUR_SHA="$(sha256sum app/smart-planner.jar | cut -c1-64)"
  GOOD_SHA="$(cat state/deployed-sha 2>/dev/null || true)"
  if [ ! -f app/smart-planner.jar.prev ] || [ "$CUR_SHA" = "$GOOD_SHA" ]; then
    cp -f app/smart-planner.jar app/smart-planner.jar.prev.new
    mv -f app/smart-planner.jar.prev.new app/smart-planner.jar.prev
  else
    say "지금 jar 는 켜지는 것을 확인한 jar 가 아니어서(올리다 끊겼거나 확인한 기록이 없음) 이전 jar(.prev)는 그대로 둡니다"
  fi
fi
install -m 644 "$TMP/new.jar" app/smart-planner.jar.new
mv -f app/smart-planner.jar.new app/smart-planner.jar

# ---------- 6. (요청이 있으면) DB 를 새로 만들고, 새 버전 켜기 ----------
DID_RESET=0
if [ "$DO_RESET" = "1" ]; then
  say "빌드 $SHORT: DB 를 새로 만듭니다 (지우기 전 백업: ${BACKUP_FILE:-없음, 빈 DB 였음})"
  # 끊기면 다음 실행이 보고 멈춘다. 줄 차례: 백업 파일, 실행 번호, 커밋, build-info 지문
  printf '%s\n%s\n%s\n%s\n' "$BACKUP_FILE" "$RUN" "$COMMIT" "$SEEN" > state/db-in-progress
  if empty_db >> state/auto-deploy.log 2>&1; then
    DID_RESET=1
    # 끝까지 지운 뒤에만 적는다
    echo "$RUN" > state/last-reset-run
  else
    say "빌드 $SHORT: DB 를 새로 만들지 못했습니다. 이전 버전으로 되돌립니다"
    put_back_prev_jar
    if [ "$HAS_USERS" = "1" ] && [ "$(users_table_count || true)" != "1" ]; then
      if restore_backup; then
        say "DB 를 지우기 전 백업($BACKUP_FILE)으로 되돌렸습니다"
      else
        hold "DB 를 새로 만들다 실패했고, 지우기 전으로 되돌리지도 못해서 사이트를 멈춰 두었습니다. 서버 관리자가 봐야 합니다. 지우기 전 데이터는 서버의 백업에 있습니다."
      fi
    elif [ "$HAS_USERS" = "0" ]; then
      # 원래 빈 DB 였지만 DB 자체가 없어졌을 수 있다
      echo "CREATE DATABASE IF NOT EXISTS smart_planner CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;" | root_sql >> state/auto-deploy.log 2>&1 || true
    fi
    rm -f state/db-in-progress
    recreate_app
    echo "$SEEN" > state/last-handled
    rm -f state/tries
    if wait_any_version; then
      write_status failed "DB 를 새로 만들지 못했습니다. 사이트는 이전 버전과 이전 데이터 그대로입니다. 서버 관리자가 봐야 합니다."
    else
      write_status failed "DB 를 새로 만들지 못했고, 이전 버전도 켜지지 않았습니다. 서버 관리자가 봐야 합니다."
      say "이전 버전도 켜지지 않았습니다. sudo docker logs --tail 100 smart-planner 를 보세요"
    fi
    exit 0
  fi
fi
recreate_app

# ---------- 7. 켜졌는지 확인, 안 켜지면 되돌리기 ----------
if wait_new_version; then
  echo "$COMMIT" > state/deployed-commit
  echo "$RUN" > state/deployed-run
  echo "$SHA256" > state/deployed-sha
  echo "$SEEN" > state/last-handled
  rm -f state/tries state/db-in-progress
  if [ "$DID_RESET" = "1" ]; then
    if [ -n "$BACKUP_FILE" ]; then
      write_status ok "새 버전이 올라갔고, DB 를 새로 만들었습니다. 가입부터 다시 하면 됩니다. 이전 데이터는 서버의 백업에 있습니다."
    else
      write_status ok "새 버전이 올라갔고, DB 를 새로 만들었습니다. 가입부터 다시 하면 됩니다. (지우기 전 DB 는 비어 있었습니다.)"
    fi
    say "빌드 $SHORT 올라감 (DB 새로 만듦)"
  else
    write_status ok "새 버전이 올라갔습니다."
    say "빌드 $SHORT 올라감"
  fi
  exit 0
fi

say "빌드 $SHORT 가 켜지지 않아서 이전 버전으로 되돌립니다"
$DOCKER logs --tail 200 smart-planner > state/failed-start.log 2>&1 || true
put_back_prev_jar
DB_NOTE=""
if [ "$DID_RESET" = "1" ]; then
  if [ "$HAS_USERS" = "1" ]; then
    # 반쯤 된 DB 로 사이트를 열지 않는다
    if stop_app && restore_backup; then
      DB_NOTE=" DB 도 지우기 전으로 되돌렸습니다."
      say "DB 를 지우기 전 백업($BACKUP_FILE)으로 되돌렸습니다"
    else
      hold "새 버전이 켜지지 않았고, DB 를 지우기 전으로 되돌리지 못해서 사이트를 멈춰 두었습니다. 서버 관리자가 봐야 합니다. 지우기 전 데이터는 서버의 백업에 있습니다."
    fi
  else
    # 켜지지 않은 새 버전이 만들다 만 표를 남기지 않는다
    stop_app || true
    empty_db >> state/auto-deploy.log 2>&1 || true
    DB_NOTE=" DB 는 원래 비어 있었습니다."
  fi
  rm -f state/db-in-progress
fi
recreate_app
echo "$SEEN" > state/last-handled
rm -f state/tries
if wait_any_version; then
  write_status rolled-back "새 버전이 켜지지 않아서 이전 버전으로 되돌렸습니다. 사이트는 이전 버전으로 열립니다.$DB_NOTE"
  say "되돌림 끝: 이전 버전이 켜졌습니다 (켜지지 않은 버전의 로그는 state/failed-start.log)"
else
  write_status failed "새 버전도, 되돌린 이전 버전도 켜지지 않았습니다. 서버 관리자가 봐야 합니다.$DB_NOTE"
  say "되돌린 버전도 켜지지 않았습니다. sudo docker logs --tail 100 smart-planner 를 보세요"
fi
exit 0
