#!/usr/bin/env bash
set -euo pipefail
root=$(mktemp -d)
trap 'rm -rf "$root"' EXIT
cp "$(dirname "$0")/restore-db.sh" "$root/"
cd "$root"
mkdir state
gzip > fixture.sql.gz <<'SQL'
USE `smart_planner`;
CREATE TABLE `users` (id BIGINT);
-- Dump completed
SQL
cat > fake-docker <<'SH'
#!/usr/bin/env bash
set -eu
case "$1" in
  inspect) echo false ;;
  compose)
    echo "$2" >> trace
    [[ "$2" != start || "$scenario" != start-error ]] ;;
  exec)
    query=$(cat)
    case "$query" in
      *COALESCE*) echo '0 0' ;;
      *SELECT*) echo 1 ;;
    esac ;;
  *) exit 1 ;;
esac
SH
cat > curl <<'SH'
#!/usr/bin/env bash
[[ "$scenario" != timeout ]]
SH
printf '#!/bin/sh\nexit 0\n' > sleep
printf '#!/bin/sh\nexec gzip -dc "$@"\n' > zcat
chmod +x fake-docker curl sleep zcat
export PATH="$root:$PATH" DOCKER="$root/fake-docker" SKIP_APP=0 scenario
scenario=skip
SKIP_APP=1 bash restore-db.sh fixture.sql.gz > log 2>&1
[[ ! -e state/hold && ! -e state/db-in-progress && ! -e trace ]] || exit 1
printf 'fixture.sql.gz\n12\n%040d\n%064d\n' 1 2 > state/db-in-progress
cp state/db-in-progress pending
SKIP_APP=1 bash restore-db.sh fixture.sql.gz > log 2>&1
cmp pending state/db-in-progress
[[ ! -e state/last-handled && ! -e state/last-reset-run ]] || exit 1
echo held > state/hold
SKIP_APP=1 bash restore-db.sh fixture.sql.gz > log 2>&1
[[ "$(cat state/hold)" == held && ! -e trace ]] || exit 1
grep -qx RESTORE-OK log
echo "PASS skip"
for scenario in timeout start-error ok; do
  : > trace
  if bash restore-db.sh fixture.sql.gz > log 2>&1; then
    [[ "$scenario" == ok && ! -e state/db-in-progress && ! -e state/hold ]] || exit 1
    [[ "$(cat trace)" == $'stop\nstart' ]] || exit 1
    grep -qx RESTORE-OK log
    [[ "$(cat state/last-reset-run)" == 12 && "$(cat state/last-handled)" == "$(tail -1 pending)" ]] || exit 1
  else
    [[ "$scenario" != ok && -s state/hold && -s state/db-in-progress ]] || exit 1
    [[ "$(head -1 state/db-in-progress)" == fixture.sql.gz ]] || exit 1
    [[ "$(cat trace)" == $'stop\nstart\nstop' ]] || exit 1
    if grep -qx RESTORE-OK log; then exit 1; fi
  fi
  echo "PASS $scenario"
done
