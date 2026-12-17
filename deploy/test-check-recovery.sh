#!/usr/bin/env bash
set -euo pipefail
root=$(mktemp -d)
trap 'rm -rf "$root"' EXIT
cp "$(dirname "$0")/check-recovery.sh" "$root/"
cd "$root"
mkdir backups
cat > backup-db.sh <<'SH'
[[ "$scenario" != local ]] || exit 1
file=backups/smart_planner-20260101-041000.sql.gz
if [[ "$scenario" == mysql ]]; then
  gzip > "$file" <<'SQL'
CREATE DATABASE smart_planner;
USE smart_planner;
CREATE TABLE users (id BIGINT PRIMARY KEY);
CREATE TABLE schedules (id BIGINT PRIMARY KEY);
CREATE TABLE tasks (id BIGINT PRIMARY KEY);
INSERT INTO users VALUES (1);
SQL
else
  echo 'SELECT 1;' | gzip > "$file"
fi
echo "BACKUP-OK $file (30 bytes)"
SH
cat > aws <<'SH'
#!/usr/bin/env bash
set -eu
uri=s3://test-bucket/smart-planner/smart_planner-20260101-041000.sql.gz
if [[ "$4" == "$uri" ]]; then
  [[ "$scenario" != upload && "$5" == --sse ]] || exit 1
  cp "$3" object
else
  [[ "$3" == "$uri" ]] || exit 1
  cp object "$4"
  if [[ "$scenario" == corrupt ]]; then echo x >> "$4"; fi
fi
SH
cat > docker <<'SH'
#!/usr/bin/env bash
set -eu
case "$1" in
  create)
    [[ "$*" == *"--network none"* && "$*" != *" -v "* && "$*" != *"--mount"* ]]
    echo "$fake_id" ;;
  start) [[ "$2" == "$fake_id" ]] ;;
  exec)
    if [[ "$2" == "$fake_id" ]]; then exit 0; fi
    [[ "$2" == -i && "$3" == "$fake_id" && "$4" == mysql ]]
    input=$(cat)
    if [[ "$input" == 'SELECT 1;' ]]; then
      echo import >> trace
      echo private-error >&2
      [[ "$scenario" != import ]]
    else
      [[ "$input" == *smart_planner.users* && "$input" == *smart_planner.schedules* && "$input" == *smart_planner.tasks* ]]
      echo query >> trace
      [[ "$scenario" != query ]]
    fi ;;
  rm) [[ "$2" == -fv && "$3" == "$fake_id" ]]; echo cleanup >> trace ;;
  *) exit 1 ;;
esac
SH
chmod +x aws docker
export PATH="$root:$PATH" DOCKER=docker TMPDIR="$root" scenario
export fake_id="$(printf '%064d' 1)"
for scenario in local missing upload corrupt import query ok; do
  export BACKUP_BUCKET=test-bucket
  if [[ "$scenario" == missing ]]; then unset BACKUP_BUCKET; fi
  : > trace
  if bash check-recovery.sh > log 2>&1; then
    [[ "$scenario" == ok ]]
    grep -q '^RECOVERY-OK ' log
  else
    [[ "$scenario" != ok ]]
    grep -q '^RECOVERY-FAILED:' log
  fi
  case "$scenario" in
    import) [[ "$(cat trace)" == $'import\ncleanup' ]] ;;
    query|ok) [[ "$(cat trace)" == $'import\nquery\ncleanup' ]] ;;
    *) [[ ! -s trace ]] ;;
  esac
  [[ ! -d "$(find . -mindepth 1 -type d ! -name backups -print -quit)" ]]
  if grep -q private-error log; then exit 1; fi
  echo "PASS $scenario"
done

# 실제 MySQL 검사에서도 S3 대신 위의 로컬 사본을 쓴다.
if [[ ${1:-} == --mysql ]]; then
  scenario=mysql
  DOCKER=$(PATH="${PATH#*:}" command -v docker)
  [[ "$DOCKER" != "$root/docker" ]]
  bash check-recovery.sh
fi
