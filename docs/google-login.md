# Google 로그인 배포 가이드 (선택)

**기본값은 꺼짐입니다.** `GOOGLE_CLIENT_ID`가 없거나 비어 있으면 기존 이메일 가입·로그인을 사용합니다. 아래 명령은 향후 운영자가 실행할 절차입니다. 저장소의 예제를 수정하거나 새 jar를 올렸다고 운영 설정까지 바뀌지는 않습니다.

## 무엇을 준비하나요?

Google Auth Platform의 **웹 애플리케이션** 유형 OAuth 클라이언트 한 개에서 나온 **클라이언트 ID**만 필요합니다. 이 값은 브라우저와 서버가 같은 앱을 식별하는 공개 값입니다.

- **승인된 JavaScript 원본:** `https://smart-planner.duckdns.org`를 정확히 등록합니다. 경로·와일드카드·서버 내부 주소를 넣지 않습니다. 로컬 시험이 필요하면 별도의 개발용 웹 클라이언트에 실제 개발 페이지의 `http://localhost:포트`를 등록합니다.
- **리디렉션 URI:** 이 흐름에서는 등록하지 않습니다. Google Identity Services(GIS) 버튼의 팝업이 자바스크립트 콜백에 **ID 토큰**을 돌려주고, 브라우저가 플래너의 같은 원본 API에 전달합니다. 인증 코드 교환, client secret, API 키, 서비스 계정 JSON, refresh token은 필요하지 않습니다.
- Google에서 로그인 화면의 앱 이름·대상 사용자 설정을 확인합니다. 테스트 상태면 허용된 테스트 사용자로만 시험하고, 일반 공개는 프로젝트의 게시·검토 요건을 별도로 확인합니다. 로그인용 기본 신원·이메일 확인 외에 **Gmail·Drive 권한이나 API 사용 설정은 필요 없습니다.** `PLANNER_MAIL_ENABLED`와 SMTP 설정은 별개의 메일 발송 기능입니다.

## 회원에게 달라지는 점

- **기존 이메일 회원:** 기존 방식으로 플래너 로그인 → 설정에서 Google 연결 → 동일한 검증된 이메일의 Google 계정 선택. 이미 가입한 이메일로 Google 로그인부터 해도 자동 연결하거나 계정을 합치지 않습니다. 연결이 끝나면 같은 일정·팀·회원 정보로 로그인합니다. 다른 회원의 Google 식별자를 옮기지 않습니다.
- **새 회원:** 미연결 Google 계정이고 플래너에 없는 이메일이면 새 회원을 만듭니다. 이후에는 변경될 수 있는 이메일 주소가 아니라 검증된 Google 사용자 식별자(`sub`)로 같은 회원을 찾습니다.
- **로그인 유지:** Google ID 토큰을 장기간 보관하는 대신 로그인 후에는 다른 회원과 똑같은 플래너 세션과 [로그인 유지 옵션](../README.md#로그인-유지)을 씁니다. 공용 PC에서는 옵션을 끄고 사용 후 플래너에서 로그아웃합니다.

## 순서: 기존 서버에서 안전하게 켜기

1. **꺼진 상태로 앱부터 배포합니다.** 자동 배포의 DB 백업이 성공했는지, `/version.json`과 `/deploy-status.json`의 `commit`·`run`이 의도한 빌드와 같고 후자의 `state`가 `ok`인지 확인합니다. 계정 연결 데이터를 추가하는 일반 업데이트이지 **DB 새로 만들기**가 아닙니다. 아래의 공개 설정 조회가 `enabled:false`이고 이메일 화면이 열려야 합니다. 404나 HTML이면 이전 jar 또는 잘못된 프록시일 수 있습니다.
2. **운영 Nginx 규칙을 반영합니다.** 자동 배포는 jar만 바꾸고 Nginx 파일을 복사하지 않습니다. [배포 순서서의 백업·교체 절차](deploy.md#deploy-파일을-고쳤을-때)에 따라 `deploy/nginx/smart-planner.conf`를 현재 HTTPS 사이트에 반영하고 `sudo nginx -t && sudo systemctl reload nginx`가 성공해야 다음 단계로 갑니다. HTTPS로 전환한 기존 서버에 `*.http-only.conf`를 덮어쓰지 않습니다. 새 규칙은 Google의 `nonce`·`login`·`link`만 기존 인증 IP 제한에 추가합니다. 설정 조회는 제한 대상이 아닙니다.
3. **앱 서비스에만 공개 ID를 전달합니다.** 운영 위치는 `/home/ubuntu/smart-planner`입니다. 이곳의 실제 `compose.yml`에서 `smart-planner` 서비스의 `env_file: ./planner.env` 사용을 확인합니다. 이 구성이라면 Compose 파일 교체 없이 `planner.env`에 `GOOGLE_CLIENT_ID=본인의_공개_웹_클라이언트_ID` 한 줄만 추가·수정하면 됩니다(파일 권한 600 유지). 기존 `planner.env`를 예제로 덮어쓰거나 MySQL 설정·GitHub Secrets·프런트 빌드 변수를 변경하지 않습니다. `environment:`에 같은 키를 빈 값으로 중복 지정하거나 `.env`에만 넣으면 의도한 값이 전달되지 않을 수 있습니다.
4. **앱만 재생성합니다.** 배포·백업·복원이 진행 중이거나 `state/hold`가 있으면 먼저 운영 순서서에 따라 해결합니다. 충돌을 막으려면 서버의 배포 디렉터리에서 기존 작업과 같은 잠금을 사용합니다. 잠금을 얻지 못하면 중단하고 나중에 다시 시도합니다.

   ```bash
   cd /home/ubuntu/smart-planner
   flock -n state/auto-deploy.lock sh -ec '
     test ! -e state/hold && test ! -e state/db-in-progress || exit 1
     sudo docker compose config --quiet
     sudo docker compose up -d --no-deps --force-recreate smart-planner
   '
   ```

   `restart`만 해서는 환경값이 갱신되지 않습니다. 앱 재기동 시 잠시 502가 날 수 있고 메모리 세션은 사라집니다. 로그인 유지 쿠키가 없는 사용자는 다시 로그인해야 할 수 있습니다. DB 컨테이너 재생성이나 `down -v`는 하지 않습니다.

## 적용 확인: 값·계정·토큰을 덤프하지 않고

서버의 배포 디렉터리에서 실행합니다. 아래 `EXPECTED_ID`에는 **공개 웹 클라이언트 ID**만 넣습니다. `docker inspect`, 전체 `env`·`docker compose config`·`planner.env` 출력을 공유하지 않습니다. 공개 설정 API에는 인증·쿠키가 필요하지 않습니다.

```bash
# 1. 앱 컨테이너에 값이 들어갔는지: 비어 있지 않으면 SET만 출력
sudo docker compose exec -T smart-planner sh -c 'test -n "$GOOGLE_CLIENT_ID"' && echo SET

# 2. 실제 활성 설정 파일이 업로드한 HTTPS 설정과 같은지(같으면 MATCH)
sudo cmp -s nginx/smart-planner.conf /etc/nginx/sites-enabled/smart-planner && echo MATCH

# 3. 앱에 직접 도달한 결과와 공개 HTTPS 프록시를 거친 결과 모두 확인 (bash, curl, jq)
EXPECTED_ID='본인의_공개_웹_클라이언트_ID'
set -o pipefail
for base in http://127.0.0.1:8090 https://smart-planner.duckdns.org; do
  if curl -fsS --max-time 10 "$base/api/auth/google/config" |
    jq -e --arg id "$EXPECTED_ID" '.enabled == true and .clientId == $id' >/dev/null; then
    printf 'OK: %s\n' "$base"
  else
    printf '확인 필요: %s\n' "$base" >&2
  fi
done

# 4. 로그인 첫 화면 HTML의 실제 응답 헤더만 확인 (쿠키·본문 제외)
curl -fsS --max-time 10 -D - -o /dev/null https://smart-planner.duckdns.org/ |
  grep -Ei '^(Content-Security-Policy|Cross-Origin-Opener-Policy|X-Frame-Options|Strict-Transport-Security):'
```

- **꺼짐 확인:** 두 주소의 `/api/auth/google/config`가 `enabled:false`이고 ID가 비어 있어야 합니다. 이메일 로그인 아래의 **Google로 로그인** 버튼은 표시되지만 비활성이며, 이메일 로그인을 이용하라는 안내가 보입니다. Google 로그인 스크립트·인증 요청은 없어야 합니다. `SET` 검사 대신 `jq -e '.enabled == false and ((.clientId // "") == "")'`로 공개 JSON을 판정합니다.
- **켜짐 확인:** 헤더의 CSP `script-src`에 `https://accounts.google.com/gsi/client`, `style-src`에 `https://accounts.google.com/gsi/style`, `frame-src`·`connect-src`에 `https://accounts.google.com/gsi/`가 있고, COOP는 `same-origin-allow-popups`여야 합니다. 이 헤더들은 **앱 `SecurityHeadersFilter`의 소관**입니다. Nginx에서 중복 추가하면 두 CSP가 동시에 적용되어 버튼이 막힐 수 있습니다. `unsafe-inline`, `unsafe-eval`, `*.google.com`, 전역 CORS 허용, `frame-ancestors`·`X-Frame-Options` 해제로 해결하지 않습니다. 꺼진 경우에는 기존 self 중심 CSP를 유지합니다.
- **버튼 확인:** 새 브라우저 탭에서 HTTPS 사이트를 열고 이메일 방식도 보이는지, 이메일 로그인 아래 ‘Google로 로그인’을 누른 뒤 나타난 Google 공식 버튼에서 계정 선택 창이 열리는지 확인합니다. 여기까지는 로그인할 필요가 없습니다. 실제 계정 연결·가입·재로그인·로그인 유지 성공 여부는 별도로 허가된 테스트 환경·전용 계정에서 검증해야 합니다. ID 토큰, nonce, 쿠키를 로그·스크린샷에 남기지 않습니다.

## 실패 시와 되돌리기

| 증상 | 먼저 볼 곳 |
| --- | --- |
| 컨테이너는 `SET`인데 서버 설정이 꺼져 있거나 달라요 | `/version.json`의 빌드, 실제 서비스의 `env_file`, 공개 ID 일치 여부를 확인합니다. 서버 설정만 바꾸고 앱을 재생성하지 않았는지도 확인합니다. |
| 설정은 켜졌는데 버튼이나 팝업이 안 열려요 | JavaScript 원본의 스킴·도메인·포트, 브라우저의 팝업·콘텐츠 차단, CSP·COOP 중복을 확인합니다. Google 장애·스크립트 차단 때도 이메일 로그인은 남겨 둡니다. |
| 팝업 이후 인증이 실패해요 | 프런트와 백엔드의 클라이언트 ID 불일치, Google 공개 서명 키를 받을 수 있는 서버의 HTTPS 송신·DNS, 서버 시각을 확인합니다. 서명·발급자·대상·만료·nonce 검증을 끄지 않습니다. 여러 사람이 같은 IP에서 동시에 시도해 429가 나면 잠시 기다립니다. |
| 기존 회원인데 연결이 필요하다고 해요 | 오류로 간주해 DB를 고치지 않습니다. 기존 플래너 계정에 먼저 로그인하고 동일 이메일로 연결합니다. |

**기능만 끄기:** `planner.env`의 `GOOGLE_CLIENT_ID`만 비우거나 지우고 위의 앱 재생성과 꺼짐 확인을 반복합니다. 기존 이메일 방식과 데이터는 삭제되지 않습니다. 단, Google로만 가입해 사용할 비밀번호가 없는 회원은 Google을 끄면 새로 로그인할 수 없으므로 장애 안내·복구 계획을 먼저 준비합니다. jar나 Nginx 자체의 문제라면 [기존 되돌리기 절차](deploy.md#되돌리기)와 보관한 Nginx 설정본을 사용합니다. 연결 정보를 지우거나 DB를 초기화하는 방식으로 되돌리지 않습니다.
