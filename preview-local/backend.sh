#!/bin/bash
# macOS local preview. No production env files or credentials used.
set -euo pipefail
umask 077
HERE="$(cd "$(dirname "$0")" && pwd -P)"
ROOT="$(dirname "$HERE")"
STATE="$HOME/.local/state/smart-planner-pentask/backend"
URL=http://127.0.0.1:18349
BASE_PATH=/usr/bin:/bin:/usr/sbin:/sbin
mkdir -p "$STATE/db"
jobpid() {
  local pid line
  [[ -r "$STATE/backend.pid" ]] || return 0
  read -r pid < "$STATE/backend.pid" || return 0
  [[ "$pid" =~ ^[0-9]+$ ]] || return 0
  # A reused PID must not be stopped: both its working directory and stdout must match.
  line="$(/usr/sbin/lsof -a -p "$pid" -d cwd,1 -Fn 2>/dev/null || :)"
  if grep -Fxq "n$STATE" <<< "$line" && grep -Fxq "n$STATE/backend.log" <<< "$line"; then printf '%s\n' "$pid"; fi
}
ready() {
  local pid; pid="$(jobpid)"
  [[ -n "$pid" ]] && /usr/sbin/lsof -a -nP -p "$pid" -iTCP:18349 -sTCP:LISTEN -Fn | /usr/bin/grep -qx 'n127.0.0.1:18349' &&
  [[ "$(/usr/bin/curl --noproxy '*' -s --max-time 2 -o /dev/null -w '%{http_code}' "$URL/api/auth/me" || :)" == 401 ]]
}
case "${1:-start}" in
start)
  if ready; then echo "READY $URL (PID $(jobpid))"; exit 0; fi
  if [[ -n "$(jobpid)" ]] || /usr/sbin/lsof -nP -iTCP:18349 -sTCP:LISTEN >/dev/null; then echo 'Port or preview job in use; not starting another server.' >&2; exit 1; fi
  J17="${PREVIEW_JDK17_HOME:-$STATE/toolchains/jdk17/Contents/Home}"
  [[ -x "$J17/bin/javac" ]] || J17="$(/usr/libexec/java_home -F -v 17 2>/dev/null || :)"
  [[ -x "$J17/bin/javac" ]] || J17='/Applications/SQLDeveloper.app/Contents/Resources/sqldeveloper/jdk'
  [[ -x "$J17/bin/javac" ]] || { echo 'A local JDK 17 is required (PREVIEW_JDK17_HOME).' >&2; exit 1; }
  J21="${PREVIEW_GRADLE_JAVA_HOME:-$(/usr/libexec/java_home -F -v 21)}"
  # Invoke the already-installed wrapper distribution directly so even a missing cache cannot cause a download.
  VERSION="$(sed -nE 's@^distributionUrl=.*gradle-([0-9.]+)-bin.zip$@\1@p' "$ROOT/gradle/wrapper/gradle-wrapper.properties")"
  G=("$HOME/.gradle/wrapper/dists/gradle-$VERSION-bin/"*/"gradle-$VERSION/bin/gradle")
  [[ -x "${G[0]}" ]] || { echo "Missing cached Gradle $VERSION; this launcher does not download it." >&2; exit 1; }
  /usr/bin/env -i HOME="$HOME" PATH="$BASE_PATH" LANG=en_US.UTF-8 JAVA_HOME="$J21" "${G[0]}" --offline -p "$ROOT" -I "$HERE/backend.init.gradle" "-Porg.gradle.java.installations.paths=$J17" "-PpreviewCpFile=$STATE/backend.cp" writePreviewBackendClasspath --quiet
  cp "$HERE/backend.properties" "$STATE/backend.properties"
  cd "$STATE"
  # The detached JVM, not a Gradle task, owns the HTTP service after this shell exits.
  /usr/bin/nohup /bin/bash "$HERE/backend.sh" _run "$J17" </dev/null >>"$STATE/backend.log" 2>>"$STATE/backend.err" &
  pid=$!; echo "$pid" >"$STATE/backend.pid"
  for ((i=0;i<90;i++)); do
    if ready; then echo "READY $URL (PID $(jobpid))"; exit 0; fi
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
  done
  echo "Not ready; check $STATE/backend.log and backend.err" >&2; exit 1 ;;
_run)
  cd "$STATE"
  exec /usr/bin/env -i HOME="$HOME" PATH="$BASE_PATH" LANG=en_US.UTF-8 "$2/bin/java" "-Dpentask.preview.state=$STATE" -Xmx512m -cp "$(cat backend.cp)" com.planner.SmartPlannerApplication --spring.config.location=file:./backend.properties ;;
status) if ready; then echo "READY $URL (PID $(jobpid))"; else echo 'NOT READY'; exit 1; fi ;;
stop)
  pid="$(jobpid)"
  if [[ -n "$pid" ]]; then
    kill -TERM "$pid"
    for ((i=0;i<30;i++)); do [[ -z "$(jobpid)" ]] && break; sleep 1; done
    [[ -z "$(jobpid)" ]] || { echo 'Still stopping; data left intact.' >&2; exit 1; }
  fi
  rm -f "$STATE/backend.pid"; echo 'Stopped; preview data preserved.' ;;
*) echo "Usage: $0 {start|status|stop}" >&2; exit 2 ;;
esac
