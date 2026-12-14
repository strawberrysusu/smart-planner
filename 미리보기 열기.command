#!/bin/bash
# Double-click on this Mac to (re)start the isolated showcase without changing its data.
set -eu
umask 077
ROOT="$(cd "$(dirname "$0")" && pwd -P)"; cd "$ROOT"
export PATH="$HOME/.aside/runtime/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
mkdir -p .local-preview
./preview-local/backend.sh start
URL='http://127.0.0.1:18348/preview'
MYPID="$(cat .local-preview/ui.pid 2>/dev/null || true)"
if ! ([[ "$MYPID" =~ ^[0-9]+$ ]] && /usr/sbin/lsof -a -p "$MYPID" -d 1 -Fn 2>/dev/null | grep -Fxq "n$ROOT/.local-preview/ui.log" && curl --noproxy '*' -fsS --max-time 2 -o /dev/null "$URL"); then
  if /usr/sbin/lsof -nP -iTCP:18348 -sTCP:LISTEN >/dev/null; then echo '미리보기 포트를 다른 앱이 사용 중입니다. 해당 앱은 변경하지 않았습니다.' >&2; exit 1; fi
  [ -d frontend/node_modules ] || { echo '먼저 frontend에서 npm ci로 의존성을 설치하세요.' >&2; exit 1; }
  (cd frontend && npm run build)
  /usr/bin/nohup "$(node -p 'process.execPath')" "$ROOT/preview-design/server.mjs" </dev/null >>"$ROOT/.local-preview/ui.log" 2>>"$ROOT/.local-preview/ui.err" &
  echo $! > .local-preview/ui.pid
  n=0; until curl --noproxy '*' -fsS --max-time 2 -o /dev/null "$URL" 2>/dev/null; do n=$((n+1)); [ "$n" -lt 45 ] || { echo "로컬 화면 서버를 시작하지 못했습니다. .local-preview/ui.err를 확인하세요." >&2; exit 1; }; sleep 1; done
fi
if [ "${1:-}" != '--no-open' ]; then /usr/bin/open "$URL"; fi
printf '미리보기 준비됨: %s\n' "$URL"
