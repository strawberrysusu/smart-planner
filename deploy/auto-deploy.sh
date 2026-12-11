#!/usr/bin/env bash
# 자동 배포: 깃허브 main 의 최신 빌드를 서버가 스스로 받아서 올린다.
#
# 흐름
#   누군가 main 에 올림 → 깃허브 Actions 가 테스트하고 jar 를 만들어 릴리스 "live" 에 올림
#   → 이 스크립트가 1분마다(planner-autodeploy.timer) "새 빌드가 있나" 보고, 있으면 받아서 바꿔 끼운다
#
# 지키는 것
# - 깃허브에는 이 서버에 들어올 열쇠가 없다. 서버가 깃허브에서 "받아 오기"만 한다
# - 자동으로 바뀌는 것은 jar 파일 하나뿐이다. 이 스크립트·compose.yml·nginx 설정·비밀값 파일은 서버 주인이 손으로만 바꾼다
#   (이 파일들까지 자동으로 받으면, 저장소에 글을 쓸 수 있는 사람이 이 서버의 관리자 권한을 얻게 된다)
# - 받은 jar 는 지문(sha256)이 build-info.json 과 같아야 쓴다
# - 바꾸기 전에 DB 를 백업한다(backup-db.sh). 백업이 안 되거나 DB 에 물어보지 못하면 아무것도 바꾸지 않는다
#   ("표가 없다"와 "DB 에 물어보지 못했다"를 구분한다. 물어보지 못한 것을 "지킬 것이 없다"로 치지 않는다)
# - 새 버전이 켜지지 않으면 바로 이전 jar 로 되돌린다. DB 는 되돌리지 않는다
#   (운영 설정은 없는 표·열만 더하므로 이전 jar 도 그대로 돈다. docs/deploy.md "되돌리기")
# - 이전 jar(.prev)는 "켜지는 것을 확인한 jar"만 된다(state/deployed-sha).
#   바꿔 끼운 직후 서버가 꺼졌다가 다시 시도해도, 확인 안 된 새 jar 가 .prev 를 덮어쓰지 않는다
# - 한 빌드를 끝까지 처리하면(올림·되돌림·포기) 그 빌드는 다시 시도하지 않는다. 새 빌드가 올라오면 그때 다시 본다
# - 빌드는 깃허브의 실행 번호(run)로 구분한다. 같은 커밋이라도 Run workflow 로 다시 돌리면 번호가 커져서 새로 올린다
# - 자동 배포·DB 되돌리기(restore-db.sh)·DB 백업(backup-db.sh)은 같은 잠금(state/auto-deploy.lock)을 써서 서로 겹치지 않는다
#
# DB 새로 만들기 (build-info.json 의 "resetDb": true)
# - 깃허브에서 Run workflow 를 누를 때 "DB 새로 만들기"를 체크한 실행만 true 가 된다. 평소처럼 올린 것은 언제나 false 다
# - 표의 구조를 바꾼 코드(있던 열의 이름·종류를 바꿈, 열을 지움, 중복 금지 약속을 풂)는 ddl-auto=update 로는 반영되지 않는다.
#   그럴 때 DB 를 통째로 지우고 빈 DB 로 켜서, 새 코드대로 표를 처음부터 만들게 하는 길이다
# - 차례: 앱을 멈춘다 → 백업한다(지킬 데이터가 있을 때) → smart_planner DB 를 지웠다 다시 만든다 → 새 버전을 켠다.
#   앱을 멈추지 못하거나 백업하지 못하면 지우지 않는다 (멈춘 뒤에 백업하므로, 마지막 순간에 저장된 것까지 백업에 들어간다)
# - 새 버전이 켜지지 않으면 이전 jar 로 되돌리고, DB 도 방금 한 백업으로 되돌린다 (아무 일도 없던 것처럼)
# - DB 를 되돌리지 못하면 앱을 켜지 않고 멈춰 둔다(state/hold). 반쯤 된 DB 로 사이트가 열리면 그 위에 새 데이터가 쌓여서 더 꼬인다.
#   서버 주인이 restore-db.sh 로 되돌리면 앱이 켜지고 hold 가 풀린다
# - DB 를 지우거나 되돌리는 동안에는 state/db-in-progress 를 남긴다(백업 파일과 그 빌드의 번호). 그 도중에 서버가 꺼지면
#   다음 실행이 이 파일을 보고 멈추고(hold), 그 빌드는 끝난 것으로 적는다. 복구한 뒤에 같은 빌드가 DB 를 또 지우지 않는다
# - 같은 실행 번호로는 한 번만 지운다(state/last-reset-run, 끝까지 지운 뒤에 적는다). 상태 파일을 지워서 다시 시도시켜도 또 지우지 않는다
#
# 결과를 보는 곳
# - 서버: state/auto-deploy.log (한 일만 한 줄씩), state/failed-start.log (켜지지 않은 버전의 마지막 로그)
# - 바깥: https://smart-planner.duckdns.org/deploy-status.json (nginx 가 보여 준다), /version.json (jar 안에 든 빌드 번호)
#
# 멈추기:  sudo systemctl stop planner-autodeploy.timer      다시 켜기:  sudo systemctl start planner-autodeploy.timer
# 손으로 한 번:  sudo systemctl start planner-autodeploy.service   (결과는 state/auto-deploy.log)
# 멈춤(hold) 풀기:  bash restore-db.sh <백업 파일>  (DB 가 멀쩡한 것을 확인했으면 rm state/hold 만 해도 된다)
set -euo pipefail
umask 022

REPO="${REPO:-strawberrysusu/smart-planner}"
BASE_URL="${BASE_URL:-https://github.com/${REPO}/releases/download/live}"
# 받는 주소는 https 만 허용한다. 서버에서 연습할 때만 CURL_PROTO='=file' 로 바꾼다
CURL_PROTO="${CURL_PROTO:-=https}"
DOCKER="${DOCKER:-sudo -n docker}"
APP_URL="${APP_URL:-http://127.0.0.1:8090}"
# 새 버전이 켜지기를 기다리는 시간(초). 이 서버에서 앱은 15~20초면 켜진다
WAIT_SECONDS="${WAIT_SECONDS:-180}"
# 바깥에 보여 줄 결과 파일을 두는 곳 (nginx 가 읽을 수 있어야 한다)
STATUS_DIR="${STATUS_DIR:-/var/www/planner-status}"
# 내려받기 실패처럼 잠깐 생긴 문제로 실패한 빌드를 몇 번까지 다시 해 볼지
MAX_TRIES="${MAX_TRIES:-5}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-smart-planner-mysql}"

cd "$(dirname "$0")"
mkdir -p state app

# 동시에 두 번 돌지 않게 한다. restore-db.sh 와 backup-db.sh 도 같은 잠금을 쓴다.
# 자동 배포는 기다리지 않는다: 다른 것이 잡고 있으면 그냥 끝내고 1분 뒤에 다시 본다
exec 9> state/auto-deploy.lock
if ! flock -n 9; then
  exit 0
fi
# 여기서 부르는 backup-db.sh 는 잠금을 다시 잡지 않는다 (이미 잡고 있다)
export PLANNER_LOCK_HELD=1

# 기록 파일이 1MB 를 넘으면 마지막 2000줄만 남긴다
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

# 바깥에 보여 줄 결과 파일을 쓴다. $1 = ok | rolled-back | failed, $2 = 팀원이 읽을 한 줄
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

# MySQL 관리자로 SQL 을 넣는다. 비밀번호는 MySQL 컨테이너 안의 환경변수를 컨테이너 안에서만 쓴다 (화면에 나오지 않는다)
root_sql() {
  $DOCKER exec -i "$MYSQL_CONTAINER" sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N'
}

# DB 에 묻는다: smart_planner 안의 표 수와, 그 가운데 users 표가 있는지(1/0)를 "표수 users" 로 찍는다.
# 물어보지 못하면(접속 실패 등) 아무것도 찍지 않고 실패로 끝난다. 부르는 쪽은 실패를 "비었다"로 치면 안 된다
db_tables() {
  local out t u
  out="$(echo "SELECT COUNT(*), COALESCE(SUM(table_name = 'users'), 0) FROM information_schema.tables WHERE table_schema = 'smart_planner';" | root_sql 2>/dev/null)" || return 1
  read -r t u <<< "$out"
  case "$t" in ''|*[!0-9]*) return 1 ;; esac
  case "$u" in 0|1) ;; *) return 1 ;; esac
  echo "$t $u"
}

# users 표가 있으면 1, 없으면 0 을 찍는다. 물어보지 못하면 실패로 끝난다
users_table_count() {
  local s
  s="$(db_tables)" || return 1
  echo "${s#* }"
}

# smart_planner DB 를 지우고 빈 DB 로 다시 만든다. planner 계정의 권한(smart_planner.*)은 DB 를 지워도 남는다
empty_db() {
  root_sql <<'SQL'
DROP DATABASE IF EXISTS smart_planner;
CREATE DATABASE smart_planner CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SQL
}

app_running() { [ "$($DOCKER inspect -f '{{.State.Running}}' smart-planner 2>/dev/null || true)" = "true" ]; }

# 앱을 멈추고, 정말 멈췄는지까지 본다
stop_app() {
  $DOCKER compose stop smart-planner >> state/auto-deploy.log 2>&1 || return 1
  ! app_running
}

# 멈춰 둔 앱을 그대로 다시 켠다 (jar 도 DB 도 바꾸지 않았을 때)
start_app() {
  $DOCKER compose start smart-planner >> state/auto-deploy.log 2>&1 || true
}

recreate_app() {
  # --no-deps: DB 컨테이너는 그대로 두고 앱만 새로 만든다 (다시 살아난 횟수도 0 부터 센다)
  $DOCKER compose up -d --no-deps --force-recreate smart-planner >> state/auto-deploy.log 2>&1 || true
}

# 지우기 전 백업($BACKUP_FILE)을 빈 DB 에 읽어 들이고, users 표가 돌아왔는지까지 본다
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

# 사람이 봐야 하는 상태로 멈춘다. 앱을 멈춘 채로 두고, state/hold 를 남겨서 자동 배포도 쉰다.
# 서버 주인이 restore-db.sh 로 DB 를 되돌리면 앱이 켜지고 hold 가 풀린다. $1 = 팀원이 읽을 한 줄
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

# 새 jar 가 자기 빌드 번호(version.json)를 내놓고 API 도 대답하면 "켜졌다"로 본다.
# 컨테이너가 두 번 이상 다시 켜지면(켜지다 죽으면 도커가 다시 켠다) 기다리지 않고 실패로 본다
wait_new_version() {
  local waited=0 body
  while [ "$waited" -lt "$WAIT_SECONDS" ]; do
    body="$(curl -fsS --max-time 5 "$APP_URL/version.json" 2>/dev/null || true)"
    # 커밋과 실행 번호가 둘 다 맞아야 한다 (같은 커밋을 다시 빌드한 것과 구분한다)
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

# 되돌린 버전은 version.json 이 없을 수도 있어서(손으로 올린 jar) 첫 화면과 API 만 본다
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
# DB 를 지우거나 되돌리는 도중에 끊긴 흔적이 있으면(서버가 꺼졌거나 스크립트가 죽음) DB 가 반쯤 된 상태일 수 있다.
# 그 위에 새 버전을 올리지 않고 멈춘다. 파일의 첫 줄 = 되돌릴 때 쓸 백업 파일
if [ -e state/db-in-progress ]; then
  BACKUP_FILE="$(sed -n '1p' state/db-in-progress)"
  if [ -n "$BACKUP_FILE" ]; then
    # 끊긴 것이 어느 빌드였는지(실행 번호·커밋·build-info 지문)도 적혀 있으면 꺼낸다 (restore-db.sh 가 남긴 흔적에는 없다).
    # 그 빌드는 "끝까지 처리한 것"으로 적는다. 그러지 않으면 서버 주인이 DB 를 복구한 바로 다음에
    # 같은 빌드가 처음부터 다시 돌아서, 복구한 DB 를 또 지운다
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
  # 첫 줄이 비어 있으면 지킬 데이터가 없던 것이다(원래 빈 DB). 그냥 이어서 한다
  rm -f state/db-in-progress
fi

# ---------- 1. 최신 빌드 정보 ----------
# 아직 빌드가 없거나 깃허브가 잠깐 안 될 때는 조용히 끝낸다 (1분 뒤에 다시 본다)
if ! curl -fsSL --proto "$CURL_PROTO" --proto-redir "$CURL_PROTO" --max-time 30 -o "$TMP/build-info.json" "$BASE_URL/build-info.json" 2>/dev/null; then
  exit 0
fi

# 같은 build-info 를 이미 끝까지 처리했으면(올림·되돌림·포기) 아무것도 하지 않는다
SEEN="$(sha256sum "$TMP/build-info.json" | cut -c1-64)"
if [ "$SEEN" = "$(cat state/last-handled 2>/dev/null || true)" ]; then
  exit 0
fi

# 값의 모양을 검사하고 꺼낸다. 모양이 다르면 쓰지 않는다 (이 값들이 파일 이름과 주소에 들어가기 때문)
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
# 이미 올라가 있는 실행이거나 그보다 오래된 실행(예전 실행을 다시 돌린 것)은 올리지 않는다.
# 같은 커밋이라도 실행 번호가 더 크면(Run workflow 로 다시 돌린 것) 새로 올린다
if [ "$RUN" -le "$DEPLOYED_RUN" ]; then
  if [ "$RUN" -lt "$DEPLOYED_RUN" ]; then
    say "빌드 $SHORT(실행 $RUN)는 지금 것(실행 $DEPLOYED_RUN)보다 오래돼서 올리지 않습니다"
  fi
  echo "$SEEN" > state/last-handled
  exit 0
fi

# DB 새로 만들기는 실행 번호마다 한 번만 한다
DO_RESET=0
if [ "$RESET" = "1" ] && [ "$RUN" -gt "$(cat state/last-reset-run 2>/dev/null || echo 0)" ]; then
  DO_RESET=1
fi

# 잠깐 생긴 문제로 실패하면 몇 번 더 해 보고, 그래도 안 되면 이 빌드는 포기한다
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
# 아직 jar 도 DB 도 바꾸지 않은 단계에서 그만둘 때. DB 새로 만들기 때문에 앱을 멈춰 두었으면 다시 켜 놓는다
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
# 멈춘 뒤에 백업해야, 백업과 지우기 사이에 저장된 것이 백업에서 빠지지 않는다. 멈추지 못하면 아무것도 바꾸지 않는다
if [ "$DO_RESET" = "1" ]; then
  if ! stop_app; then
    abort_unchanged "앱을 멈추지 못해서 DB 를 새로 만들지 않았습니다."
  fi
fi

# ---------- 4. DB 백업 (실패하면 바꾸지 않는다) ----------
# 먼저 지킬 데이터가 있는지(표가 하나라도 있는지) 묻는다. 물어보지 못했으면 "없다"로 치지 않고 그만둔다.
# 표가 하나도 없으면(새 서버이거나 빈 DB) 백업할 것이 없으므로 건너뛴다
if ! DB_STATE="$(db_tables)"; then
  abort_unchanged "DB 에 물어보지 못해서 아무것도 바꾸지 않았습니다."
fi
read -r DB_TABLE_COUNT DB_HAS_USERS <<< "$DB_STATE"
# 표가 하나라도 있으면 지킬 데이터가 있는 것이다. 표는 있는데 users 표만 없으면 반쯤 된 DB 다(되돌리다 만 상태 등).
# 그런 DB 는 "비었다"로 치지 않는다. 지우지도, 새 버전을 올리지도 않고 사람이 보게 한다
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
# 지금 jar 가 "켜지는 것을 확인한 jar"(state/deployed-sha)일 때만 .prev 로 남긴다.
# 바꿔 끼운 직후 서버가 꺼졌다가 다시 시도하는 경우, 지금 jar 는 확인 안 된 새 jar 다. 그것으로 .prev 를 덮어쓰면 되돌아갈 곳이 없어진다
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
  # 여기부터 DB 가 다시 멀쩡해질 때까지 흔적을 남긴다 (도중에 끊기면 다음 실행이 보고 멈춘다)
  # 줄 차례: 되돌릴 백업 파일, 실행 번호, 커밋, build-info 지문 (끊겼을 때 다음 실행이 "어느 빌드였는지" 알 수 있게)
  printf '%s\n%s\n%s\n%s\n' "$BACKUP_FILE" "$RUN" "$COMMIT" "$SEEN" > state/db-in-progress
  if empty_db >> state/auto-deploy.log 2>&1; then
    DID_RESET=1
    # 끝까지 지운 뒤에만 "이 실행은 지웠다"고 적는다
    echo "$RUN" > state/last-reset-run
  else
    say "빌드 $SHORT: DB 를 새로 만들지 못했습니다. 이전 버전으로 되돌립니다"
    put_back_prev_jar
    if [ "$HAS_USERS" = "1" ] && [ "$(users_table_count || true)" != "1" ]; then
      # 지우기만 되고 다시 만들기가 실패했거나, DB 가 어떤 상태인지 알 수 없다. 백업으로 되돌린다
      if restore_backup; then
        say "DB 를 지우기 전 백업($BACKUP_FILE)으로 되돌렸습니다"
      else
        hold "DB 를 새로 만들다 실패했고, 지우기 전으로 되돌리지도 못해서 사이트를 멈춰 두었습니다. 서버 관리자가 봐야 합니다. 지우기 전 데이터는 서버의 백업에 있습니다."
      fi
    elif [ "$HAS_USERS" = "0" ]; then
      # 원래 빈 DB 였다. DB 자체가 없어졌을 수 있으니 다시 만들어 둔다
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
    # DB 도 지우기 전으로 되돌린다. 앱을 멈춘 채로, 빈 DB 에 백업을 읽어 들인다.
    # 앱을 멈추지 못하거나 되돌리다 실패하면, 반쯤 된 DB 로 사이트를 열지 않고 멈춰 둔다
    if stop_app && restore_backup; then
      DB_NOTE=" DB 도 지우기 전으로 되돌렸습니다."
      say "DB 를 지우기 전 백업($BACKUP_FILE)으로 되돌렸습니다"
    else
      hold "새 버전이 켜지지 않았고, DB 를 지우기 전으로 되돌리지 못해서 사이트를 멈춰 두었습니다. 서버 관리자가 봐야 합니다. 지우기 전 데이터는 서버의 백업에 있습니다."
    fi
  else
    # 원래 빈 DB 였다. 켜지지 않은 새 버전이 만들다 만 표가 남지 않게 다시 비운다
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
