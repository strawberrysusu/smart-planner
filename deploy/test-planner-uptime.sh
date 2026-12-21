#!/usr/bin/env bash
# 실제 사이트나 DB를 멈추지 않고, 점검 명령이 줄 수 있는 답을 대신 넣어 봐요.
set -euo pipefail
script="$(dirname "$0")/planner-uptime.sh"
curl() {
  case "$1" in --silent) ;; *) return 2 ;; esac
  if [[ "$case_id" == timeout ]]; then return 28; fi
  case "${!#}" in
    https://pentask.duckdns.org/)
      if [[ "$case_id" == page ]]; then printf 502; else printf 200; fi ;;
    https://smart-planner.duckdns.org/)
      if [[ "$case_id" == legacy ]]; then printf 301; else printf 200; fi ;;
    https://pentask.duckdns.org/api/auth/me)
      if [[ "$case_id" == api ]]; then printf 200; else printf 401; fi ;;
    *) return 2 ;;
  esac
}
# 실제 시간 초과 도구, sudo, Docker, openssl 호출은 하지 않아요.
timeout() {
  if [[ "$2" == sudo ]]; then
    case "$case_id" in
      db) return 1 ;;
      wrong) echo 0 ;;
      *) echo 1 ;;
    esac
  elif [[ "$2" == openssl ]]; then
    [[ "$*" == *'-connect pentask.duckdns.org:443 -servername pentask.duckdns.org' ]] || return 2
    if [[ "$case_id" == tls ]]; then return 1; fi
    echo cert
  else
    return 1
  fi
}
openssl() {
  [[ "$*" == 'x509 -checkend 1209600 -noout' && "$case_id" != expiry ]] && grep -q cert
}
export -f curl timeout openssl
check() {
  export case_id="$1"
  local output status=0
  output="$(bash "$script" 2>&1)" || status=$?
  if [[ "$status" != "$2" || "$output" != *"$3"* ]]; then
    printf 'FAILED %s status=%s\n%s\n' "$case_id" "$status" "$output"
    exit 1
  fi
  echo "PASS $case_id"
}
check normal 0 'OK MySQL'
check page 1 'FAIL GET / 502 (expected 200, pentask.duckdns.org)'
check legacy 1 'FAIL GET / 301 (expected 200, smart-planner.duckdns.org)'
check api 1 'FAIL GET /api/auth/me 200'
check timeout 1 'FAIL HTTPS /'
check db 1 'FAIL MySQL'
check wrong 1 'FAIL MySQL'
check tls 1 'FAIL TLS'
check expiry 1 'FAIL TLS'
