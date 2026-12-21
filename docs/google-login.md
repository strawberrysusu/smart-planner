# Google 로그인 배포 가이드 (선택)

**기본값은 꺼짐입니다.** `GOOGLE_CLIENT_ID`가 없거나 비어 있으면 기존 이메일 가입·로그인을 사용합니다. 아래 명령은 향후 운영자가 실행할 절차입니다. 저장소의 예제를 수정하거나 새 jar를 올렸다고 운영 설정까지 바뀌지는 않습니다.

## 무엇을 준비하나요?

Google Auth Platform의 **웹 애플리케이션** 유형 OAuth 클라이언트 한 개에서 나온 **클라이언트 ID**만 필요합니다. 이 값은 브라우저와 서버가 같은 앱을 식별하는 공개 값입니다.

- **승인된 JavaScript 원본**에 `https://pentask.duckdns.org`와 `https://smart-planner.duckdns.org`를 각각 등록합니다. 이미 로그인 기능을 사용 중이면 기존 웹 클라이언트에서 기존 주소를 유지하고 새 주소만 추가합니다. 경로·와일드카드·서버 내부 주소를 넣지 않습니다. 로컬 시험이 필요하면 별도의 개발용 웹 클라이언트에 실제 개발 페이지의 `http://localhost:포트`를 등록합니다.
- **리디렉션 URI:** 이 흐름에서는 등록하지 않습니다. Google Identity Services(GIS) 버튼의 팝업이 자바스크립트 콜백에 **ID 토큰**을 돌려주고, 브라우저가 플래너의 같은 원본 API에 전달합니다. 인증 코드 교환, client secret, API 키, 서비스 계정 JSON, refresh token은 필요하지 않습니다.
- Google에서 로그인 화면의 앱 이름·대상 사용자 설정을 확인합니다. 테스트 상태면 허용된 테스트 사용자로만 시험하고, 일반 공개는 프로젝트의 게시·검토 요건을 별도로 확인합니다. 로그인용 기본 신원·이메일 확인 외에 **Gmail·Drive 권한이나 API 사용 설정은 필요 없습니다.** `PLANNER_MAIL_ENABLED`와 SMTP 설정은 별개의 메일 발송 기능입니다.

## 회원에게 달라지는 점

- **기존 이메일 회원:** 미연결 Google 계정의 검증된 이메일이 기존 회원과 같으면 `POST /api/auth/google/login`이 `409 GOOGLE_LINK_REQUIRED`와 `linkTicket`을 반환합니다. 기존 **플래너 비밀번호**를 한 번 확인하면 즉시 연결하고 해당 회원으로 로그인합니다.
- **확인 요청:** `POST /api/auth/google/confirm`에 JSON 본문 `{linkTicket, password, rememberMe}`와 `X-Requested-With: fetch` 헤더를 보냅니다. 확인권은 발급받은 익명 세션에서만 5분간 유효하며 성공 후 재사용할 수 없습니다.
- **수동 연결:** 기존 방식으로 로그인한 뒤 설정에서 같은 이메일의 Google 계정을 바로 연결할 수도 있습니다. 다른 주소는 아래와 같이 기존 비밀번호도 확인합니다. 기존 연결은 유지하며, 서로 다른 이메일로 따로 가입한 회원을 자동 통합하거나 연결을 옮기지 않습니다.
- **새 회원:** 미연결 Google 계정이고 플래너에 없는 이메일이면 `409 GOOGLE_SIGNUP_REQUIRED`를 반환합니다. 계정 선택만으로는 가입하지 않습니다. 표시된 주소를 확인하고 기존 아이디에 연결하거나, 이메일 로그인으로 돌아가거나, Google 계정을 다시 선택할 수 있습니다. **새 계정 만들기**를 명시적으로 선택한 경우에만 `POST /api/auth/google/signup`에 `{signupTicket, rememberMe}`를 보냅니다. 미가입 확인권은 같은 익명 세션에서 5분간 유효하며, 새 가입 또는 다른 이메일의 기존 회원 직접 연결 중 하나에만 사용할 수 있습니다. 같은 이메일 연결·설정 연결·두 아이디 선택 확인권과는 호환되지 않습니다. 새 로그인을 시작하거나 가입을 완료하면 이전 확인권은 폐기됩니다. 확인 중에 이메일이나 Google 연결이 선점되면 거절합니다. 이후에는 변경될 수 있는 이메일 주소가 아니라 검증된 Google 사용자 식별자(`sub`)로 같은 회원을 찾습니다.
- **로그인 유지:** Google ID 토큰을 장기간 보관하는 대신 로그인 후에는 다른 회원과 똑같은 플래너 세션과 [로그인 유지 옵션](../README.md#로그인-유지)을 씁니다. 공용 PC에서는 옵션을 끄고 사용 후 플래너에서 로그아웃합니다.

## 순서: 기존 서버에서 안전하게 켜기

1. **꺼진 상태로 앱부터 배포합니다.** 자동 배포의 DB 백업이 성공했는지, `/version.json`과 `/deploy-status.json`의 `commit`·`run`이 의도한 빌드와 같고 후자의 `state`가 `ok`인지 확인합니다. 계정 연결 데이터를 추가하는 일반 업데이트이지 **DB 새로 만들기**가 아닙니다. 아래의 공개 설정 조회가 `enabled:false`이고 이메일 화면이 열려야 합니다. 404나 HTML이면 이전 jar 또는 잘못된 프록시일 수 있습니다.
2. **운영 Nginx 규칙을 반영합니다.** 자동 배포는 jar만 바꾸고 Nginx 파일을 복사하지 않습니다. [배포 순서서의 백업·교체 절차](deploy.md#deploy-파일을-고쳤을-때)에 따라 `deploy/nginx/smart-planner.conf`를 현재 HTTPS 사이트에 반영하고 `sudo nginx -t && sudo systemctl reload nginx`가 성공해야 다음 단계로 갑니다. HTTPS로 전환한 기존 서버에 `*.http-only.conf`를 덮어쓰지 않습니다. Google의 `nonce`·`login`·`confirm`·`signup`·`connect`·`link`·`link/confirm`·`pair`·`unpair`·`choose` 모두 기존 인증 IP 제한에 포함되는지 확인합니다. 설정 조회는 제한 대상이 아닙니다.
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
for base in http://127.0.0.1:8090 https://pentask.duckdns.org https://smart-planner.duckdns.org; do
  if curl -fsS --max-time 10 "$base/api/auth/google/config" |
    jq -e --arg id "$EXPECTED_ID" '.enabled == true and .clientId == $id' >/dev/null; then
    printf 'OK: %s\n' "$base"
  else
    printf '확인 필요: %s\n' "$base" >&2
  fi
done

# 4. 로그인 첫 화면 HTML의 실제 응답 헤더만 확인 (쿠키·본문 제외)
for base in https://pentask.duckdns.org https://smart-planner.duckdns.org; do
  echo "$base"
  curl -fsS --max-time 10 -D - -o /dev/null "$base/" |
    grep -Ei '^(Content-Security-Policy|Cross-Origin-Opener-Policy|X-Frame-Options|Strict-Transport-Security):'
done
```

- **꺼짐 확인:** 앱과 두 공개 주소에서 `/api/auth/google/config`가 `enabled:false`이고 ID가 비어 있어야 합니다. Google 버튼은 숨기고 이메일 로그인은 유지합니다. Google 로그인 스크립트·인증 요청은 없어야 합니다. `SET` 검사 대신 `jq -e '.enabled == false and ((.clientId // "") == "")'`로 공개 JSON을 판정합니다.
- **켜짐 확인:** 공식 버튼을 미리 준비합니다. 첫 클릭은 준비용이 아니라 Google 팝업 호출로 이어져야 합니다. 설정 조회 실패 시에는 재확인 안내가 표시됩니다. 모의 SDK 호출 검사는 실제 계정 선택 창이나 브라우저의 팝업 허용 여부를 보장하지 않습니다.
- **켜짐 확인:** 헤더의 CSP `script-src`에 `https://accounts.google.com/gsi/client`, `style-src`에 `https://accounts.google.com/gsi/style`, `frame-src`·`connect-src`에 `https://accounts.google.com/gsi/`가 있고, COOP는 `same-origin-allow-popups`여야 합니다. 이 헤더들은 **앱 `SecurityHeadersFilter`의 소관**입니다. Nginx에서 중복 추가하면 두 CSP가 동시에 적용되어 버튼이 막힐 수 있습니다. `unsafe-inline`, `unsafe-eval`, `*.google.com`, 전역 CORS 허용, `frame-ancestors`·`X-Frame-Options` 해제로 해결하지 않습니다. 꺼진 경우에는 기존 self 중심 CSP를 유지합니다.
- **운영**에서는 두 공개 주소를 각각 열어 이메일 로그인과 Google 버튼이 보이고 계정 선택 창이 열리는지 확인합니다. 계정은 선택하지 않습니다. 공개 설정이 같아도 Google에 등록하지 않은 주소에서는 팝업이 차단될 수 있습니다.
- **허가된 테스트 환경·전용 계정:** 가입·연결·재로그인·로그인 유지, 오입력 제한, 만료·다른 세션·재사용 거부를 검증합니다.
- **공통:** 비밀번호, `linkTicket`, `signupTicket`, `choiceTicket`, ID 토큰, nonce, 쿠키를 URL·로그·스크린샷에 남기지 않습니다.

## 일정이 보이지 않는 경우

- Google 로그인 직후 달력 상단, 첫 설문 또는 프로필에서 **기존 일정이 안 보이나요?**를 엽니다. 도움말을 열었을 때만 `GET /api/calendar/account-summary`로 로그인 회원의 휴지통 제외 개인 일정 수와 Google 연결 여부를 조회합니다. 다른 회원의 이메일·일정·팀을 검색하지 않습니다.
- 전체 일정 수는 특정 월의 표시 건수가 아닙니다. 주소가 일치하면 내 달력의 월·라벨·휴지통을 확인합니다. 이미 다른 주소로 가입했다면 아래 방법으로 연동하거나, 연동을 원치 않으면 미저장 내용을 보관한 뒤 기존 이메일로 다시 로그인합니다. 별도 계정의 일정을 복사하거나 회원·Google 식별자를 이전하지 않습니다.

## 네이버 등 기존 가입 주소와 다른 Google 계정 직접 연결

펜타스크에 아직 가입하지 않은 Google 계정이라면 **새 계정 만들기**를 누르지 않습니다. 네이버 로그인 API나 메일함 권한은 쓰지 않습니다. 기존 회원 한 명에 Google 로그인 방법만 추가하므로 다음부터 별도 선택 없이 원래 일정과 팀이 열립니다. 원래 가입 주소와 비밀번호로도 계속 로그인할 수 있습니다.

- **기존 회원으로 로그인한 상태**: 설정 → 계정 및 달력 설정 → Google 계정 연결하기 → Google 선택 → 기존 펜타스크 비밀번호 → Google 연결 완료. `/link`에서 다른 주소의 미등록 Google을 확인하면 `409 GOOGLE_DIFFERENT_EMAIL`로 확인권과 Google 이메일을 반환합니다. `POST /api/auth/google/link/confirm`은 발급 당시 세션·화면 회원·현재 비밀번호를 확인하고 세션 변경 없이 204를 반환합니다. 대상 회원은 요청 본문이 아닌 세션으로 정합니다.
- **로그인 화면부터 시작**: Google로 로그인 → 기존 아이디에 Google 연결 → 가입 이메일·펜타스크 비밀번호 → 연결하고 로그인. `POST /api/auth/google/connect`가 같은 익명 세션의 미가입 확인권(`signupTicket`)과 기존 회원 정보를 확인하고 그 회원으로 로그인합니다. 가입과 직접 연결 중 한 가지가 완료되면 확인권을 다시 쓸 수 없습니다.
- 5분 제한, 비밀번호 시도 제한과 이미 연결된 Google·기존 회원 선점 검사를 적용합니다. 이미 두 회원으로 나뉜 경우에는 아래 별도 연동을 사용합니다.

## 이미 생성된 두 아이디 연동

1. 모든 탭의 작업을 저장합니다. Google로 이미 로그인했다면 **설정 → 계정 및 달력 설정 → Google 계정 연결 → 다른 아이디와 연동하기**를 누릅니다. Google로 로그인한 직후 첫 설문에서도 직접 들어갈 수 있습니다. 기존 이메일로 로그인한 경우 **기존 일정이 안 보이나요? → 다른 아이디와 연동하기**를 열거나, 설정에서 이미 등록된 Google 계정을 선택했을 때 나타나는 연동 버튼을 사용합니다. 가입해 둔 본인의 Google 계정을 다시 선택하고 기존 펜타스크 이메일·비밀번호로 확인합니다. **연동하고 기존 일정 열기**를 누르면 기존 이메일 회원으로 전환됩니다. Google 비밀번호는 받지 않습니다.
2. Google 로그인에 성공하면 **기존 아이디로 로그인**과 **Google 가입 계정으로 로그인** 중 하나를 선택합니다. 각각 원래의 회원 번호, 일정과 팀을 사용합니다. 하나의 연동에 참여한 회원은 다른 연동에 중복 참여할 수 없습니다.
3. 같은 메뉴에서 상대 주소를 확인하고 **연동 해제 → 연동 해제 확인**을 선택하면 추가 로그인 권한만 사라집니다. 기존 이메일 회원의 모든 세션과 로그인 유지가 무효화되며, 원래 비밀번호와 기존 Google 연결은 그대로입니다. Google 로그인을 꺼도 기존 이메일로 로그인해 해제할 수 있습니다.

- 운영 프로필에서는 Hibernate가 테이블을 갱신한 뒤 연동 테이블과 각 회원 열의 단일 UNIQUE 및 users(id) 외래 키를 검사합니다. 누락되면 기동하지 않습니다. 이전 버전으로 복구된 경우 관리자에게 제약 조건과 서버 로그 확인을 요청하고, 데이터 초기화 없이 원인을 해결합니다.
- 앱은 IP별로 발급·연동 상태 조회(분당 60회)와 Google 인증 제출·연동 변경(분당 30회)을 별도로 제한합니다. 이미 Google을 사용 중인 서버에서도 적용됩니다. Nginx의 추가 제한은 앱 배포로 갱신되지 않으므로 관리자가 위 운영 절차에 따라 확인합니다.
- 기존 테이블을 초기화하지 않습니다. 배포 전 백업을 확인하고 기존 스키마 업데이트 과정에서 `google_account_pairs` 테이블, 두 회원 외래 키 및 열별 고유 제약이 생성되는지 확인합니다. 양쪽 회원을 회원 번호 순서로 잠그고 역할이 다른 중복도 검사합니다. 일정을 옮기거나 `google_identities` 소유자를 바꾸지 않습니다.
- `GET /api/auth/google/pair`는 로그인한 당사자의 연동만 보여 줍니다. 새 연동에는 로그인 회원에 묶인 `pair` 전용 nonce로 발급된 Google 인증과 기존 로그인 비밀번호 확인이 모두 필요합니다. `POST /api/auth/google/pair` 및 `/unpair`, 상태 조회는 화면의 회원 번호가 세션과 일치해야 합니다. 해제 시 현재 연동 번호도 일치해야 합니다.
- 연동된 Google 원소유자의 로그인은 `409 GOOGLE_ACCOUNT_CHOICE`로 두 이메일과 선택권을 돌려줍니다. 같은 익명 세션에서 5분 안에 `POST /api/auth/google/choose`로 `{choiceTicket, account, rememberMe}`를 보냅니다. `account`는 `primary` 또는 `alternate`만 받습니다. 연동을 해제한 뒤 다시 만들어도 이전 선택권은 사용할 수 없습니다.

## 실패 시와 되돌리기

| 증상 | 먼저 볼 곳 |
| --- | --- |
| 컨테이너는 `SET`인데 서버 설정이 꺼져 있거나 달라요 | `/version.json`의 빌드, 실제 서비스의 `env_file`, 공개 ID 일치 여부를 확인합니다. 서버 설정만 바꾸고 앱을 재생성하지 않았는지도 확인합니다. |
| 설정은 켜졌는데 버튼이나 팝업이 안 열려요 | JavaScript 원본의 스킴·도메인·포트, 브라우저의 팝업·콘텐츠 차단, CSP·COOP 중복을 확인합니다. Google 장애·스크립트 차단 때도 이메일 로그인은 남겨 둡니다. |
| 팝업 이후 인증이 실패해요 | 프런트와 백엔드의 클라이언트 ID 불일치, Google 공개 서명 키를 받을 수 있는 서버의 HTTPS 송신·DNS, 서버 시각을 확인합니다. 서명·발급자·대상·만료·nonce 검증을 끄지 않습니다. 여러 사람이 같은 IP에서 동시에 시도해 429가 나면 잠시 기다립니다. |
| 연결 확인에 실패해요 | Google 비밀번호가 아닌 기존 플래너 비밀번호로 다시 시도합니다. 오입력 제한(429)이 걸리면 안내 시간만큼 기다리고, 확인권이 만료되거나 세션이 바뀌면 Google 로그인부터 다시 시작합니다. |

**기능만 끄기:** `planner.env`의 `GOOGLE_CLIENT_ID`만 비우거나 지우고 위의 앱 재생성과 꺼짐 확인을 반복합니다. 기존 이메일 방식과 데이터는 삭제되지 않습니다. 단, Google로만 가입해 사용할 비밀번호가 없는 회원은 Google을 끄면 새로 로그인할 수 없으므로 장애 안내·복구 계획을 먼저 준비합니다. jar나 Nginx 자체의 문제라면 [기존 되돌리기 절차](deploy.md#되돌리기)와 보관한 Nginx 설정본을 사용합니다. 연결 정보를 지우거나 DB를 초기화하는 방식으로 되돌리지 않습니다.
