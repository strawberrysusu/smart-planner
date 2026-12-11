#!/bin/bash
set -eu
root="$(cd "$(dirname "$0")/.." && pwd -P)"; cd "$root"
pid="$(cat .local-preview/ui.pid 2>/dev/null || :)"
if [[ "$pid" =~ ^[0-9]+$ ]] && /usr/sbin/lsof -a -p "$pid" -d 1 -Fn 2>/dev/null | grep -Fxq "n$root/.local-preview/ui.log"; then kill -TERM "$pid"; fi
rm -f .local-preview/ui.pid
./preview-local/backend.sh stop
