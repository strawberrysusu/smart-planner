#!/usr/bin/env bash
# 서버 안에서 실제 HTTPS 주소와 DB를 읽기만 해요. 한 항목이라도 실패하면 종료값 1로 systemd에 알려요.
# 스크립트만 실행하면 한 번 검사해요. 정기 실행은 planner-uptime.timer가 맡아요.
set -uo pipefail
host=pentask.duckdns.org
legacy_host=smart-planner.duckdns.org
failed=0
fail() {
  printf 'FAIL %s\n' "$1" >&2
  failed=1
}

# 첫 화면은 200, 로그인하지 않은 내 정보 요청은 401을 받아야 해요. 429나 5xx는 정상으로 치지 않아요.
check_http() {
  local domain=$1 path=$2 expected=$3 status
  if ! status="$(curl --silent --show-error --max-time 10 --connect-timeout 5 --output /dev/null \
      --write-out '%{http_code}' "https://$domain$path")"; then
    fail "HTTPS $path ($domain)"
  elif [[ "$status" != "$expected" ]]; then
    fail "GET $path $status (expected $expected, $domain)"
  else
    printf 'OK GET %s %s (%s)\n' "$path" "$status" "$domain"
  fi
}
check_http "$host" / 200
check_http "$legacy_host" / 200
check_http "$host" /api/auth/me 401

# 매번 로그인할 필요 없이 DB에 숫자 1을 요청해요. 회원 자료를 읽지 않아요.
# 환경 변수는 DB 컨테이너 안에서만 해석해요. 비밀번호를 명령 인수나 출력에 쓰지 않아요.
if result="$(timeout 12s sudo -n docker exec smart-planner-mysql sh -ec '
  MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --batch --skip-column-names \
    --connect-timeout=5 smart_planner -e "SELECT 1"
')" && [[ "$result" == 1 ]]; then
  echo "OK MySQL"
else
  fail "MySQL"
fi

# curl도 HTTPS 인증서를 확인해요. 여기서는 만료가 14일 안으로 다가왔는지도 따로 봐요.
if timeout 12s openssl s_client -connect "$host:443" -servername "$host" </dev/null 2>/dev/null \
    | openssl x509 -checkend 1209600 -noout >/dev/null; then
  echo "OK TLS > 14 days"
else
  fail "TLS certificate check or expiry within 14 days"
fi
exit "$failed"
