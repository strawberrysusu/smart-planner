# 07. 인터넷에 올리기 (배포 준비)

## 내 PC에서 고친 버튼이 팀원 화면에 보이기까지

**저장**, **커밋**, **푸시**, **배포**는 각각 다른 일이에요. 로그인 제목 한 글자를 내 컴퓨터에서 바꿨다고 생각해 봐요. 파일을 저장하면 내 개발 화면에서만 볼 수 있어요. Git으로 변경을 기록하면 커밋이 생기고, 푸시하면 그 기록이 GitHub의 해당 브랜치에 올라가요. 팀원이 사이트에서 보려면 새 버전이 실제 서버에서 실행돼야 해요.

### 두 환경을 비교해요

| 구분 | 내 PC에서 개발할 때 | 실제 사이트에서 |
| --- | --- | --- |
| 브라우저가 여는 곳 | Vite가 알려 준 주소, 보통 `localhost:5173` | [스마트 플래너](https://smart-planner.duckdns.org) |
| 화면 파일을 주는 곳 | [Vite](../../frontend/vite.config.ts)가 개발 중인 화면을 보여 줘요. | nginx가 요청을 전달하고 스프링이 배포 파일에 들어 있는 화면을 보내 줘요. |
| 저장 요청 | Vite가 `/api`를 `localhost:8080`으로 넘겨요. | nginx가 같은 사이트의 요청을 서버 안쪽 `127.0.0.1:8090`으로 넘겨요. [Compose](../../deploy/compose.yml)가 앱 컨테이너의 8080번과 연결해요. |
| 저장되는 곳 | 내 PC에서 준비한 MySQL | 전용 서버의 MySQL 컨테이너 |

도커는 앱과 실행 환경을 컨테이너라는 단위로 나누어 돌리는 도구예요. 도커 데스크톱을 켜는 것만으로 이 저장소의 앱과 DB가 자동으로 시작되지는 않아요. [자바 실습](../team/practice/README.md)이나 서버 자동 테스트에는 운영용 도커 설정이 필요 없어요.

### 자동 검사는 어디서 돌까요?

[deploy.yml](../../.github/workflows/deploy.yml)을 열고 아래 영문 이름을 차례로 검색하세요. yml은 들여쓰기로 어느 단계에 속하는지 표현하는 설정 파일이에요. `needs`는 앞 단계가 성공해야 다음 일을 할 수 있다는 뜻이에요.

1. **test**. 코드를 합쳐 달라는 요청(PR)이 올라오면 서버 테스트, 화면 테스트, 화면 빌드 확인을 해요. 화면의 문법과 타입까지 검사해요. 린트는 흔한 실수를 찾는 도구예요. 이 설정에서는 린트만 실패해도 뒤 단계가 계속될 수 있어요.
2. **build**. 앱 변경이 `main`에 들어가면 검사 뒤 [build.gradle](../../build.gradle)의 `bootJar`를 실행해요. 화면을 빌드해서 자바 실행 파일인 `smart-planner.jar`에 함께 담아요. 완성본과 버전 정보를 GitHub의 `live` 릴리스에 올려요.
3. **서버에서 받기**. [타이머](../../deploy/systemd/planner-autodeploy.timer)가 정기적으로 [자동 배포 스크립트](../../deploy/auto-deploy.sh)를 실행해요. 서버는 새 버전을 확인하고 파일이 온전히 도착했는지 확인한 뒤 백업과 교체를 진행해요.
4. **confirm**. 사이트가 어떤 버전으로 답하는지와 서버가 교체를 끝냈다고 기록했는지 함께 봐요. 검사까지 자동화하는 과정을 CI, 통과한 앱을 실제 서버까지 보내는 과정을 여기서는 CD라고 불러요.

`docs/`, `deploy/`, 마크다운 파일만 바뀌었다면 자동 실행이 생략돼요. 반대로 자바나 화면 파일에 설명 주석만 달아도 파일 경로가 검사 대상이면 작업이 시작될 수 있어요.

### 배포하지 않고 직접 확인하기

- [실행 목록](https://github.com/strawberrysusu/smart-planner/actions)에서 `main`에 반영한 앱 변경을 골라요. 테스트만 성공한 PR과 실제 배포 실행을 구별해요.
- [현재 버전](https://smart-planner.duckdns.org/version.json)의 `short`는 실행 중인 커밋의 앞자리, `run`은 빌드 번호예요. [서버의 배포 기록](https://smart-planner.duckdns.org/deploy-status.json)과 같은 커밋인지, `state`가 `ok`인지 비교해요.
- 빌드 전 테스트가 실패했다면 새 실행 파일을 만들지 않아요. 마지막 사이트 확인에서 실패했다면 실제 반영 상태가 다를 수 있어요. 위 두 주소와 실패한 단계의 안내를 먼저 살펴보세요.

**연습 중에는 ‘DB 새로 만들기’를 선택하지 마세요.** 실제 회원과 일정을 지우는 운영 작업이에요. 복구나 서버 관리가 필요할 때는 [운영 문서](../deploy.md)에서 담당자가 확인할 수 있어요.

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

지금까지는 내 PC에서 서버(8080)와 화면(5173)을 따로 켜고 `localhost`로 열었습니다. 9단계에서는 다른 사람도 `https://smart-planner.duckdns.org`로 들어올 수 있게 올릴 준비를 했습니다. 이 글은 무엇을 왜 그렇게 했는지 설명합니다. 실제로 서버에서 치는 명령은 [docs/deploy.md](../deploy.md)에 따로 모아 두었습니다.

파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드를 볼 수 있습니다. 같은 파일도 설명마다 버전이 다를 수 있습니다.

## 플래너 전용 서버

처음(2026-12-09)에는 VocaMaster(단어 학습 사이트)가 돌고 있는 서버에 같이 올렸습니다. 2026-12-11 에 플래너만 쓰는 서버를 따로 빌려 옮겼습니다. 팀원이 `main` 에 올린 코드가 곧바로 서버에서 돌게 되면서(아래 "main 에 올리면 사이트에 반영"), 플래너에서 무슨 일이 생겨도 VocaMaster 에는 닿을 수 없게 하려는 것입니다. 지금은 DB, 네트워크, nginx, 서버 열쇠까지 아무것도 같이 쓰지 않습니다.

이 서버는 AWS Lightsail 의 메모리 1GB, CPU 2개짜리 컴퓨터 한 대입니다(Lightsail 인스턴스 이름 `planner-prod`).

```
브라우저 ──https──▶ nginx (서버 입구, 80·443번 문)
                     ├─ smart-planner.duckdns.org ───▶ 스마트 플래너 상자 (서버 안 8090)
                     └─ 그 밖의 이름, IP로 바로 접속 ──▶ 거절

스마트 플래너 상자 ──▶ 플래너 전용 MySQL 상자 안의 smart_planner DB
```

서버 안의 프로그램은 컨테이너(Docker)라는 상자에 하나씩 담겨 돕니다. 상자는 앱 상자와 DB 상자 둘입니다. 메모리가 1GB 밖에 없어서 상자마다 상한을 걸었습니다. 앱은 메모리 512MB(실제로는 250MB 안팎), CPU 코어 1.5개까지이고, DB 는 메모리 384MB, CPU 코어 1개까지입니다. 둘을 합치면 메모리가 거의 다 차므로 디스크의 2GB 를 스왑(메모리가 모자랄 때 디스크를 대신 쓰는 것)으로 두었습니다. 서버 전체 메모리가 모자라면 DB 보다 앱이 먼저 꺼지고, 도커가 앱을 다시 켭니다.

상자를 어떻게 켤지는 `deploy/compose.yml` 한 파일에 적었습니다.

| 줄 | 뜻 |
|---|---|
| 15 | 묶음 이름 `smart-planner` |
| 19~20 | DB 상자: MySQL 8.0.46 공식 이미지, 상자 이름 `smart-planner-mysql` |
| 24 | DB 도 처음부터 mysql 사용자(999)로 켭니다. 관리자(root)로 켜졌다가 넘어가는 단계가 없어서 리눅스 특별 권한을 하나도 주지 않아도 됩니다 |
| 27 | 메모리가 작은 서버에 맞춘 MySQL 설정(버퍼 96MB, 동시 접속 30개 등) |
| 29 | DB 관리자 비밀번호가 든 `mysql.env` 를 읽음 |
| 34 | DB 파일은 도커 볼륨 `mysql-data` 에 둡니다. 상자를 지우고 다시 만들어도 남습니다 |
| 36~51 | DB 상자의 상한: 파일은 읽기만(쓰는 곳은 볼륨과 임시 폴더), 특별 권한 없음, 스레드 수, CPU 1개, 메모리 384MB, 메모리가 모자라도 나중에 꺼짐, 끌 때 1분까지 기다림 |
| 67 | 앱 상자: 자바 실행기만 든 공식 이미지(`eclipse-temurin:17-jre`). 서버에서 이미지를 새로 만들지 않습니다 |
| 70~72 | DB 상자가 준비된 뒤에 켬 |
| 74 | 관리자(root)가 아닌 일반 사용자로 실행 |
| 79 | 자바에게 줄 메모리(힙) 256MB와 그 밖의 메모리 상한, 메모리가 모자라면 바로 끝내기, 시간대 한국 |
| 81 | DB 주소·계정·비밀번호가 든 `planner.env` 를 읽음 |
| 87 | jar 파일이 든 폴더를 상자 안 `/app` 으로 보여 줌(읽기만) |
| 91 | 서버 안(127.0.0.1)의 8090번으로만 열림. 인터넷에서는 nginx 를 거쳐야만 들어옴 |
| 94~95 | 메모리 상한 512MB, 스왑까지 합쳐도 512MB(= 앱은 스왑 안 씀) |
| 97 | 서버 메모리가 모자라면 이 상자가 먼저 꺼짐 |
| 99 | CPU 코어 1.5개까지 |
| 101~110 | 스레드 수 상한, 상자 안 파일은 읽기만(쓸 곳은 `/tmp` 하나), 리눅스 특별 권한 없음 |
| 124~126 | 이 묶음만 쓰는 네트워크. 앱이 DB 를 `mysql` 이라는 이름으로 찾아갑니다 |

서버 자체에도 몇 가지를 해 두었습니다(`deploy/setup-server.sh`). 쓰지 않는 상주 프로그램을 꺼서 메모리를 돌려받고, 보안 업데이트를 새벽 4시쯤 깔고, 다시 켜야 하는 업데이트면 새벽 5시에 스스로 다시 켭니다. 다시 켜도 상자 둘과 nginx 는 스스로 올라옵니다(2026-12-11 에 실제로 다시 켜서 확인했습니다). 상자 안의 코드가 서버의 AWS 임시 열쇠를 받아 가지 못하게 메타데이터 주소(169.254.169.254)도 막았습니다.

## 이름이 맞는 요청만 받기

서버 입구의 nginx 는 "어느 이름으로 찾아왔는지"를 보고 받을지 정합니다. 브라우저는 요청을 보낼 때 `smart-planner.duckdns.org` 처럼 찾아온 이름을 같이 보내기 때문에 가능한 일입니다. 우리 이름이 아니거나 IP 로 바로 들어온 요청은 `deploy/nginx/00-reject.conf` 가 대답 없이 끊습니다(443번은 인증서도 보여 주지 않습니다). 인터넷에는 아무 서버에나 IP 로 들어와 보는 프로그램이 많아서, 그런 요청이 앱까지 가지 않게 하려는 것입니다.

`deploy/nginx/smart-planner.conf` 가 스마트 플래너 몫입니다.

| 줄 | 뜻 |
|---|---|
| 15 | 가입·로그인 요청 수 세기: 접속 주소 하나당 1분에 60번. 비밀번호 계산이 무거워서, 한 사람이 쏟아부어 서버 CPU를 다 쓰는 일을 막습니다 |
| 18~26 | 80번(http)으로 오면 같은 주소의 https로 보냅니다(301) |
| 29~32 | 443번(https)으로 `smart-planner.duckdns.org`를 찾아온 요청만 받습니다 |
| 35~36 | 이 이름의 인증서 |
| 50~52 | 주소에 `;` 가 든 요청은 400 으로 돌려보냅니다. 스프링은 `/api/auth/signup;x=1` 도 가입으로 처리하는데, 아래 요청 수 제한은 주소가 정확히 `/api/auth/signup` 일 때만 걸려서 `;` 를 붙이면 제한을 건너뛸 수 있었습니다(2026-12-11 점검에서 찾음) |
| 62 | `X-Forwarded-For`: 실제로 접속한 사람의 주소. 사용자가 이 머리글을 직접 넣어 보내도 nginx가 자기가 본 주소로 덮어씁니다 |
| 65 | `X-Forwarded-Proto`: https로 들어왔다는 표시 |
| 67~71 | 앱이 쓰지 않는 전달 머리글은 지워서 넘깁니다 |
| 77~87 | 로그인·가입만 15줄의 요청 수 제한을 겁니다(넘치면 429) |
| 91~93 | 스프링의 기본 오류 주소 `/error` 를 바깥에서 부르면 404 |
| 97~104 | 자동 배포 결과 파일 `/deploy-status.json` (아래 "main 에 올리면 사이트에 반영") |
| 106~108 | 그 밖의 요청을 서버 안의 127.0.0.1:8090(스마트 플래너 상자)으로 넘깁니다 |

## https와 인증서

https는 브라우저와 서버 사이의 내용을 남이 엿보거나 바꾸지 못하게 암호로 싸는 방식입니다. 그러려면 "이 이름의 주인이 맞다"는 인증서가 필요하고, 무료로 주는 Let's Encrypt에서 받습니다. 받는 도구(certbot)가 90일마다 자동으로 새로 받고, 새로 받은 뒤 nginx 를 다시 읽게 합니다. 2026-12-11 에 새로 받는 연습(`certbot renew --dry-run`)을 해서 통과했습니다.

암호를 푸는 일은 nginx가 합니다. 그래서 스마트 플래너 상자에는 암호가 풀린 http 요청이 들어옵니다. 앱은 nginx가 붙여 준 `X-Forwarded-Proto: https`를 보고 "원래는 https로 들어온 요청"이라고 알아챕니다. 이 머리글을 믿으라는 설정이 [`application-prod.properties` 35줄](https://github.com/strawberrysusu/smart-planner/blob/11f2e24eb400873d11bb643898786d565918d449/src/main/resources/application-prod.properties#L35)입니다. 머리글은 nginx처럼 같은 서버 안(127.x, 172.16~31.x 같은 내부 주소)에서 온 요청일 때만 믿습니다.

## jar 하나에 화면 넣기

개발할 때는 화면 서버(Vite, 5173)가 화면 파일을 주고, `/api` 요청만 스프링 서버(8080)로 넘겼습니다. 운영 서버에서는 화면 서버를 따로 띄우지 않습니다. 화면을 미리 빌드해서 스프링 jar 파일 안에 넣고, 스프링이 화면 파일과 API를 둘 다 줍니다. 주소가 하나라서 로그인 쿠키도 그대로 쓰입니다.

[`build.gradle` 53~90줄](https://github.com/strawberrysusu/smart-planner/blob/11f2e24eb400873d11bb643898786d565918d449/build.gradle#L53-L90)입니다.

1. `./gradlew bootJar`를 하면 먼저 55~63줄의 `npmInstall`이 `frontend` 폴더에서 `npm ci`를 합니다. `package-lock.json`에 적힌 판 그대로 설치합니다.
2. 65~76줄의 `npmBuild`가 `npm run build`를 합니다. TypeScript 검사를 하고 `frontend/dist`에 화면 파일(`index.html`, `assets/index-….js`, `assets/index-….css`)을 만듭니다.
3. 78~85줄: `dist` 안의 파일을 jar 안의 `static` 폴더에 넣고, jar 이름을 `smart-planner.jar`로 정합니다.
4. 스프링은 `static` 폴더의 파일을 그대로 보내 줍니다. 주소가 `/`이면 `static/index.html`을 줍니다.

이 일은 `bootJar`에만 걸려 있습니다. `./gradlew test`나 IntelliJ에서 서버를 켤 때는 npm을 돌리지 않으므로 개발할 때는 지금처럼 `npm run dev`를 따로 켭니다. 입력 파일이 그대로면 Gradle이 1·2번을 건너뜁니다.

우리 화면에는 주소별로 화면을 바꾸는 기능(라우터)이 없습니다. 모든 화면이 `/` 한 주소 안에서 바뀝니다. 그래서 `/calendar` 같은 주소를 위해 `index.html`을 대신 돌려주는 설정은 필요 없고, 없는 주소는 404가 맞습니다. jar를 켜서 확인했습니다.

브라우저가 화면 파일을 얼마나 오래 저장해 두고 쓸지도 정했습니다.

| 파일 | 머리글 | 어디서 |
|---|---|---|
| `/assets/index-….js`, `.css` | `max-age=31536000, public, immutable` (1년 동안 다시 묻지 않음) | [`WebConfig.java` 67~71줄](https://github.com/strawberrysusu/smart-planner/blob/ca69262eaf70079087b90a63dbff6a77faeb5424/src/main/java/com/planner/config/WebConfig.java#L67-L71) |
| `index.html`, `favicon.svg` | `no-cache` (쓸 때마다 바뀌었는지 물음), 파일 시각(`Last-Modified`)은 붙이지 않음 | [`application.properties` 24줄](https://github.com/strawberrysusu/smart-planner/blob/ca69262eaf70079087b90a63dbff6a77faeb5424/src/main/resources/application.properties#L24), 28줄 |
| `/api/...`의 모든 답 | `no-store` (브라우저가 저장하지 않음) | [`SecurityHeadersFilter.java` 52줄](https://github.com/strawberrysusu/smart-planner/blob/ca69262eaf70079087b90a63dbff6a77faeb5424/src/main/java/com/planner/config/SecurityHeadersFilter.java#L52) |

`assets` 파일은 이름에 내용의 지문이 붙어서 내용이 바뀌면 이름도 바뀝니다. 새 버전을 올리면 새 `index.html`이 새 이름을 가리키므로 오래 저장해도 됩니다. 반대로 `index.html`을 오래 저장하면 새 버전을 올린 뒤에도 예전 화면이 뜨거나, 지워진 예전 파일을 찾다가 빈 화면이 될 수 있어서 매번 묻게 했습니다.

처음에는 "바뀌었나요?"에 파일 시각(`Last-Modified`)으로 답했습니다. 그런데 jar 안의 화면 파일 시각은 jar 파일의 시각이라서, 문제가 생겨 예전 jar로 되돌리면(파일 시각이 더 이름) 새 버전의 `index.html`을 가진 브라우저가 "안 바뀌었다"(304)는 답을 받고 새 버전 화면을 계속 썼습니다(독립 리뷰 F4). 지금은 파일 시각을 쓰지 않아서 `index.html`은 언제나 새로 받습니다. 운영 설정으로 진짜 톰캣을 띄운 테스트(`ProdProfileServerTests`)에서 고치기 전에는 2100년 날짜로 물어도 304였고, 고친 뒤에는 200과 지금 파일입니다.

API의 답(내 일정, 이메일, 팀원 일정)에는 `Cache-Control: no-store`를 붙입니다(독립 리뷰 A8·D14). 학원 PC처럼 여럿이 쓰는 컴퓨터에서 로그아웃한 뒤에도 브라우저의 디스크 캐시에 남지 않게 하려는 것입니다.

## 운영 설정과 비밀번호

내 PC용 설정(`application.properties`)은 그대로 두고, 운영 서버에서만 덧씌우는 파일 `application-prod.properties`를 만들었습니다. 서버를 켤 때 `SPRING_PROFILES_ACTIVE=prod`를 주면 이 파일도 읽습니다.

| 줄 | 설정 | 이유 |
|---|---|---|
| 20 | `ddl-auto=update` | 아래 "표 자동 고치기" 참고 |
| 23~24 | SQL 출력 끔 | 알림 작업이 1분마다 SELECT를 해서 켜 두면 기록이 금방 쌓입니다 |
| 27 | 로그인 쿠키에 `Secure` | 쿠키가 https로만 오갑니다. 누가 같은 와이파이에서 엿봐도 번호표를 훔칠 수 없습니다 |
| 35 | nginx가 붙인 머리글 믿기 | 위 "https와 인증서" 참고 |
| 39~42 | 오류 답에 내부 사정 넣지 않음 | 오류가 나도 코드 위치, 예외 이름 같은 것이 답에 실리지 않습니다 |
| 46, 48 | 일꾼 수 40, DB 연결 5개 | 메모리 1GB 서버이고, 플래너 전용 MySQL 이 연결을 30개까지만 받기 때문입니다 |

비밀번호는 이 파일에도 적지 않습니다. 서버에만 있는 `planner.env` 파일(주인만 읽을 수 있게 `chmod 600`)에 적고, 스프링이 그 값을 환경변수로 받습니다. 스프링은 설정 이름을 대문자로 쓰고 점(`.`)을 밑줄(`_`)로 바꾼 환경변수를 같은 설정으로 읽습니다. 그래서 `spring.datasource.password`는 `SPRING_DATASOURCE_PASSWORD`로 줍니다. 견본은 `deploy/planner.env.example`에 있고, 진짜 비밀번호는 서버에서 무작위로 만들어 화면에 띄우지 않고 바로 파일에 넣습니다. 그래서 `config/secret.properties`가 없어도 서버가 켜집니다.

### 표 자동 고치기는 그대로 update

운영에서도 `ddl-auto=update`를 씁니다. 서버가 켜질 때 자바 클래스(`@Entity`)를 보고 없는 표와 열만 더합니다. 10~12단계에서 표가 더 생기는 동안은 SQL을 손으로 쓰는 것보다 실수가 적기 때문입니다. 대신 이렇게 지킵니다.

- 새 열은 NULL 허용으로 만듭니다. 이미 있는 줄에도 들어가고, 예전 버전으로 되돌려도 돕니다.
- 열 이름이나 종류를 바꾸지 않습니다. `update`는 바꾼 것을 "새 열"로 보고 하나 더 만들 뿐입니다.
- 새 버전을 올리기 직전에 자동 배포가 DB 를 백업합니다. 매일 새벽 4시 10분에도 백업합니다. 백업은 `deploy/backup-db.sh` 가 합니다. 끝까지 된 백업만 정식 이름을 받고, 실패한 백업은 남기지 않습니다(실패한 파일이 "최근 60개"에 끼면 좋은 백업이 밀려나기 때문입니다).
- 백업으로 되돌릴 때는 `deploy/restore-db.sh`만 씁니다. 플래너를 멈추고, 지금 DB를 한 번 더 백업하고, DB를 비운 다음에 읽어 들이고, 확인한 뒤에만 다시 켭니다. 비우지 않고 읽으면 백업 뒤에 생긴 표가 남아서, 같은 회원 번호를 다시 받은 새 회원에게 남의 목표·면접 답이 붙을 수 있습니다.

[`application.properties` 16줄](https://github.com/strawberrysusu/smart-planner/blob/11f2e24eb400873d11bb643898786d565918d449/src/main/resources/application.properties#L16)도 더했습니다. "중복 금지" 약속(유일 키)을 없을 때만 만들라는 설정입니다. 이 줄이 없으면 Hibernate의 기본 방식은 키를 한 번 지웠다가 다시 만드는 것이라, 그사이 약속을 어기는 데이터가 있으면 키가 조용히 빠질 수 있습니다. 이 PC의 MySQL에서는 기본 방식으로도 켤 때 지우는 일이 일어나지 않았지만, 지우는 길 자체를 없애 두었습니다. 표가 다 자리 잡으면(12단계 뒤) 손으로 쓴 SQL로 표를 바꾸는 방식(Flyway 같은 도구)으로 옮길지 다시 정합니다.

## 로그인 시도 제한

남의 이메일로 비밀번호를 수천 번 넣어 보는 공격을 늦추는 장치입니다.

| 규칙 | 값 |
|---|---|
| 같은 이메일 | 15분 안에 5번 시도하면, 첫 시도에서 15분이 지날 때까지 막음 |
| 같은 IP(접속한 곳의 주소) | 15분 안에 100번 시도하면 막음. 이메일을 바꿔 가며 넣어 보는 경우를 막습니다 |
| 로그인 성공 | 그 이메일의 기록을 지우고, IP 기록에서는 이번 한 번을 뺌 |
| 막혀 있는 동안 | 비밀번호를 비교하지 않고 바로 돌려보냄. 횟수도 늘지 않음 |

학원처럼 여러 사람이 같은 IP로 나가면, 성공한 로그인은 IP 횟수에서 빠지지만 여러 사람의 틀린 시도(오타, 가입하기 전에 로그인해 보기)는 한데 쌓입니다. 처음에는 IP 기준이 20번이라 반 전체의 오타만으로도 그 IP의 모든 사람이 맞는 비밀번호로도 15분 동안 로그인하지 못했습니다(독립 리뷰 A3·D7). 그래서 100번으로 넉넉히 올렸습니다. 한 사람이 쏟아붓는 것은 nginx가 IP 하나당 1분에 60번으로 먼저 막습니다.

가입은 영문·숫자로 된 이메일만 받으므로, 로그인할 때도 그 모양이 아닌 이메일은 DB를 찾아보지 않고 "이메일 또는 비밀번호가 올바르지 않습니다."로 답합니다([`AuthService.java` 61줄](https://github.com/strawberrysusu/smart-planner/blob/0f9b709dc4eaf779080cb054b320273c50f069c4/src/main/java/com/planner/auth/AuthService.java#L61), 독립 리뷰 A2·D4·E2). 운영 MySQL은 이메일을 비교할 때 `kím@…`(악센트), `ｋim@…`(전각 글자), 보이지 않는 글자가 끼어든 이메일을 모두 `kim@…`과 같은 이메일로 찾아 줍니다. 시도 횟수는 보낸 글자 그대로 세므로, 예전에는 이렇게 바꿔 쓴 이메일마다 5번씩 새로 넣어 볼 수 있었습니다. 내 PC의 MySQL에서 다섯 번 틀려 막힌 계정에 세 가지 바꿔 쓴 이메일로 모두 로그인되는 것을 확인했고, 고친 뒤에는 셋 다 401입니다. 없는 이메일과 똑같이 가짜 값으로 비밀번호 비교를 한 번 해서 걸리는 시간도 같습니다.

로그인 버튼을 누르면 이렇게 지나갑니다.

1. [`LoginForm.tsx` 38줄](https://github.com/strawberrysusu/smart-planner/blob/11f2e24eb400873d11bb643898786d565918d449/frontend/src/LoginForm.tsx#L38)의 `onSubmit={submit}` 때문에 17줄의 `submit`이 실행되고, 23줄에서 `POST /api/auth/login`을 보냅니다.
2. [`AuthController.java` 78줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/auth/AuthController.java#L78)에서 접속한 곳의 주소를 꺼내고, 79줄에서 `LoginAttemptLimiter`에게 "이 이메일, 이 주소로 해 봐도 되나?"를 묻습니다.
3. [`LoginAttemptLimiter.java` 52줄](https://github.com/strawberrysusu/smart-planner/blob/0f9b709dc4eaf779080cb054b320273c50f069c4/src/main/java/com/planner/auth/LoginAttemptLimiter.java#L52) `checkAndCount`: 막혀 있으면 풀릴 때까지 남은 시간을 돌려주고(60줄), 아니면 이번 시도를 한 번 셉니다(63줄). 규칙의 숫자는 27~29줄에 있습니다.
4. 막혀 있으면 [`AuthController.java` 81줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/auth/AuthController.java#L81)에서 [`TooManyAttempts.java` 19줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/common/TooManyAttempts.java#L19)의 `answer`로 갑니다. 상태 코드 429(요청이 너무 많음)와 "로그인 시도가 너무 많습니다. 15분 뒤에 다시 시도해 주세요." 같은 문장, 몇 초 뒤에 다시 하면 되는지 적은 `Retry-After` 머리글을 돌려줍니다. 비밀번호 바꾸기와 초대 코드의 시도 제한도 같은 `answer`로 429를 만듭니다.
5. 막혀 있지 않으면 85줄에서 지금까지처럼 비밀번호를 비교하고, 맞으면 91줄에서 기록을 정리한 뒤 로그인시킵니다.
6. 화면은 [`api.ts` 194줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/frontend/src/api.ts#L194)의 `pickMessage`가 서버 문장을 꺼내고, [`LoginForm.tsx` 29줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/frontend/src/LoginForm.tsx#L29)이 그 문장을 빨간 글씨로 보여 줍니다. 화면 코드는 고치지 않았습니다.

운영 서버에서 "접속한 곳의 주소"는 nginx가 `X-Forwarded-For`에 적어 준 실제 주소입니다(위 "이름이 맞는 요청만 받기" 62줄). 내 PC의 Docker에서 nginx를 거쳐 가짜 주소를 매번 바꿔 넣어 보내 봤는데, nginx가 덮어써서 같은 주소로 세어졌고 그때 기준인 20번째에서 막혔습니다(지금 기준은 100번).

기록은 서버 메모리에만 있습니다. 서버가 한 대라서 이것으로 충분하고, 서버를 다시 켜면 지워집니다. 아주 많은 주소에서 몰려와도 메모리가 끝없이 늘지 않도록 기록이 1만 개를 넘으면 시간이 지난 것을 지웁니다(107줄). 이메일은 앞 100자만 기록합니다(35줄).

이 방식의 약점도 있습니다. 누가 내 이메일로 일부러 다섯 번 틀리면 나도 15분 동안 로그인하지 못합니다. 그리고 같은 IP를 쓰는 누군가가 일부러 100번을 틀리면(nginx 제한으로 2분쯤 걸림) 그 IP의 다른 사람들도 15분 동안 로그인하지 못합니다. 15분이 지나면 풀리고, 급하면 운영자가 서버를 다시 켜면 풀립니다.

## 보안 머리글

모든 답에 "브라우저야, 이렇게 조심해 줘" 하는 머리글을 붙입니다. 화면 파일이든 API든 오류 화면이든 같은 서버가 보내므로 `config/SecurityHeadersFilter.java` 한 곳에서 붙입니다. 18줄의 `@Order`로 다른 어떤 처리보다 먼저 돌고, 68줄 덕분에 오류 화면을 다시 만들 때도 붙습니다.

| 머리글 | 줄 | 뜻 |
|---|---|---|
| `X-Content-Type-Options: nosniff` | 42 | 브라우저가 파일 종류를 짐작하지 않음. 글자 파일을 스크립트로 실행하는 일을 막습니다 |
| `X-Frame-Options: DENY` | 44 | 다른 사이트가 우리 화면을 자기 화면 안에 투명하게 겹쳐 놓고 클릭을 가로채는 일을 막습니다 |
| `Referrer-Policy: strict-origin-when-cross-origin` | 46 | 다른 사이트로 넘어갈 때 우리 주소 전체가 아니라 사이트 이름만 알려 줍니다 |
| `Content-Security-Policy` | `contentPolicy` | 기본값은 우리 서버 중심입니다. Google 로그인을 켜면 [GIS에 필요한 경로만](../google-login.md) 추가합니다 |
| `Cross-Origin-Opener-Policy` | `doFilterInternal` | Google 로그인 사용 시 `same-origin-allow-popups`로 설정해 로그인 팝업과의 통신을 허용합니다 |
| `Strict-Transport-Security: max-age=31536000` | 36, 52~54 | https로 들어온 요청에만. 1년 동안 이 주소는 https로만 열라는 뜻입니다 |

마지막 줄을 https에만 붙이는 이유는, 내 PC의 `http://localhost`에 붙이면 브라우저가 localhost를 https로만 열려고 해서 개발이 막히기 때문입니다.

`Content-Security-Policy`를 켜면 화면이 깨질 수 있어서 jar로 켜고 브라우저에서 가입부터 설정까지 다 눌러 봤습니다. 라벨 색은 화면 코드가 `style={{ background: ... }}`로 칠하는데, 이 방식은 CSP에 걸리지 않아서 색이 그대로 나왔고 콘솔에도 막혔다는 기록이 없었습니다.

## 한국 시간으로 고정

운영 서버 컴퓨터의 시간대는 영국 기준(UTC)입니다. 그대로 두면 가입 시각 같은 값이 9시간 어긋나게 저장됩니다. 그래서 세 곳에서 한국 시간으로 정했습니다.

1. [`SmartPlannerApplication.java` 17줄](https://github.com/strawberrysusu/smart-planner/blob/11f2e24eb400873d11bb643898786d565918d449/src/main/java/com/planner/SmartPlannerApplication.java#L17): 프로그램이 켜지자마자 기본 시간대를 한국 시간으로 정합니다. 어떻게 켜든 이 줄이 돌기 때문에 이것만으로도 충분합니다.
2. [`deploy/compose.yml` 79줄](https://github.com/strawberrysusu/smart-planner/blob/a36033d9d38757fcd8277e810a5b0d88e790fce7/deploy/compose.yml#L79)의 `-Duser.timezone=Asia/Seoul`과 84줄의 `TZ`: 상자 설정에도 같은 값을 적었습니다. DB 상자도 31줄에서 한국 시간입니다.
3. 서버를 켤 때 [`TimeConfig.java` 30줄](https://github.com/strawberrysusu/smart-planner/blob/11f2e24eb400873d11bb643898786d565918d449/src/main/java/com/planner/config/TimeConfig.java#L30)이 "JVM 기본 시간대: Asia/Seoul"을 기록에 남깁니다. 운영 서버에서 이 줄을 보면 확인됩니다.

확인할 때는 일부러 자바를 UTC로 켰는데도 기록에 `Asia/Seoul`이 찍혔고, 가입 시각과 알림 시각이 한국 시간으로 저장됐습니다.

## DB는 플래너 전용 MySQL 상자

DB 는 앱 상자 옆의 MySQL 상자(`smart-planner-mysql`) 하나입니다. 처음에는 메모리를 아끼려고 VocaMaster 가 쓰는 MySQL 안에 우리 DB 만 만들어 썼는데, 2026-12-11 에 서버를 옮기면서 전용 상자로 바꿨습니다. 그 안에 우리 DB(`smart_planner`)와 앱이 쓰는 계정(`planner`)을 `deploy/create-db.sh` 가 만듭니다.

- 50줄: DB를 utf8mb4로 만듭니다(내 PC와 같음).
- 53~57줄: `planner` 계정을 만들고 `smart_planner` 안에서만 일할 권한을 줍니다. 표를 통째로 지우는 `DROP` 권한은 주지 않았습니다.
- 49줄: MySQL 관리자 비밀번호는 MySQL 상자 안의 환경변수를 상자 안에서 바로 씁니다. 그래서 비밀번호가 화면이나 서버 기록에 나오지 않습니다. 관리자 비밀번호는 서버의 `mysql.env` 에 있습니다.
- 27줄: `planner` 비밀번호는 `planner.env`에서 읽습니다. 두 파일 모두 서버에만 있고 주인만 읽을 수 있습니다(`chmod 600`).

MySQL의 문(3306)은 서버 바깥에 열려 있지 않습니다. 스마트 플래너 상자는 같은 도커 네트워크 안에서 `mysql`이라는 이름으로 찾아갑니다.

## main 에 올리면 사이트에 반영 (자동 배포)

2026-12-11 부터는 누가 `main` 에 올리면 사람 손 없이 사이트가 바뀝니다. 세 군데가 나눠 맡습니다.

1. 깃허브 Actions(`.github/workflows/deploy.yml`): 서버 테스트(`./gradlew test`)와 화면 테스트(`npm test`)를 돌리고, 통과하면 jar 를 만들어 저장소의 릴리스 `live` 에 올립니다. jar 안에는 어느 커밋으로 만들었는지 적은 `version.json` 을 넣습니다(사이트의 `/version.json`).
2. 서버(`deploy/auto-deploy.sh`, 1분마다): 릴리스 `live` 의 `build-info.json` 을 보고 새 빌드가 있으면 jar 를 받아 지문(sha256)을 맞춰 보고, DB 를 백업한 뒤 jar 를 바꿔 끼우고 앱 상자를 새로 만듭니다. 새 버전이 `version.json` 으로 자기 커밋을 대답하면 끝이고, 3분 안에 대답하지 않거나 상자가 두 번 이상 다시 켜지면 이전 jar 로 되돌립니다. 결과는 `/deploy-status.json` 에 적습니다.
3. 다시 깃허브 Actions(같은 파일의 "3. 사이트 확인"): 사이트의 `/version.json` 이 이번 커밋으로 바뀔 때까지 기다립니다. 바뀌면 ✅, 서버가 되돌렸다고 적었거나 12분이 지나면 ❌ 입니다.

깃허브가 서버에 들어가는 것이 아니라, 서버가 깃허브에서 받아 오기만 합니다. 그래서 깃허브에는 서버에 들어갈 열쇠가 없고, 저장소에 글을 쓸 수 있는 사람도 서버에는 들어올 수 없습니다. 자동으로 바뀌는 것은 jar 하나뿐이고, `deploy/` 의 파일(스크립트, nginx 설정)은 서버 관리자가 손으로 올립니다.

되돌릴 때 DB 는 되돌리지 않습니다. 그래서 위 "표 자동 고치기는 그대로 update" 의 약속(새 열은 NULL 허용, 열 이름 바꾸지 않기)을 지켜야 이전 버전으로 돌아가도 돕니다.

2026-12-11 에 일부러 망가진 jar 를 넣어 봤습니다. 서버가 6초 만에 "켜지지 않음"을 알아채고, 16초 뒤 이전 버전으로 돌아와 있었습니다. GitHub의 외부 점검(`.github/workflows/uptime.yml`)은 10시간 구간마다 첫 예약 실행에서 사이트·DB·인증서를 확인합니다. 실패하면 GitHub 알림 설정에 따라 시간표를 마지막으로 고친 사람에게 메일이 갑니다.

## 자동 테스트

| 테스트 | 확인하는 것 |
|---|---|
| `LoginAttemptLimiterTests` | 이메일 5번·IP 100번 규칙, 15분 뒤 풀림, 막힌 동안은 세지 않음, 성공하면 이메일 기록 지움, 한 IP에서 여러 사람이 성공해도 안 막힘, 한 IP에서 20명이 한 번씩 틀려도 다른 사람은 안 막힘, 긴 이메일 |
| `LoginLimitApiTests` | 실제 주소로 429와 한국어 문장, `Retry-After`, 맞는 비밀번호도 막힘, 다른 IP는 됨, 빈 값·헤더 없는 요청은 세지 않음, 한 IP에서 30명이 틀려도 같은 IP의 다른 사람은 로그인됨, 보안 머리글이 401·403 답에도 붙음, https일 때만 HSTS |
| `LoginLookAlikeEmailTests` | MySQL처럼 악센트·전각·보이지 않는 글자를 같게 보는 가짜 회원 창구로, 바꿔 쓴 이메일은 DB를 찾지 않고 401이며 가짜 비교를 한 번 함 |
| `ProdProfileServerTests` | 운영 설정으로 진짜 웹 서버를 띄워서: 쿠키에 `Secure`·`HttpOnly`·`SameSite=Lax`, `X-Forwarded-Proto: https`일 때만 HSTS, `X-Forwarded-For`의 주소로 세기, 오류 답에 내부 사정 없음 |

`ProdProfileServerTests`는 운영 설정 두 줄(쿠키 `Secure`, 머리글 믿기)을 일부러 빼고 돌려서 세 개가 실패하는 것도 확인했습니다. 테스트가 설정을 실제로 잡아낸다는 뜻입니다.

## 직접 해 보기

내 PC에서 "jar 하나로 화면까지 뜨는 것"을 볼 수 있습니다.

1. IntelliJ의 서버(8080)를 끕니다. `npm run dev`도 끕니다.
2. 프로젝트 폴더에서 `gradlew bootJar`를 실행합니다. 처음에는 npm 설치 때문에 1분쯤 걸립니다.
3. 같은 폴더에서 `java -jar build/libs/smart-planner.jar`를 실행합니다. 이 폴더에서 켜야 `config/secret.properties`를 찾습니다.
4. 브라우저에서 `http://localhost:8080`을 엽니다. 5173이 아니라 8080 하나에서 로그인 화면이 뜹니다.
5. F12의 Network 탭에서 아무 요청이나 눌러 Response Headers를 보면 `X-Frame-Options: DENY`, `Content-Security-Policy` 같은 머리글이 있습니다.
6. 없는 이메일로 비밀번호를 다섯 번 틀린 뒤 한 번 더 누르면 "로그인 시도가 너무 많습니다. 15분 뒤에 다시 시도해 주세요."가 보입니다. 서버를 껐다 켜면 풀립니다.

내 PC에서는 운영 설정이 꺼져 있어서 쿠키에 `Secure`가 없고 HSTS도 붙지 않습니다. 둘은 https로 올린 뒤에 보입니다.

## 아직 없는 것

- 서버 바깥의 백업. 매일 새벽 4시 10분과 새 버전을 올리기 직전에 백업하지만, 백업 파일이 DB 와 같은 서버 디스크에 있습니다. 서버째 잃으면 같이 잃습니다(`docs/deploy.md` 의 "백업"에 내 PC 로 내려받는 명령이 있습니다).
- 앱 안에서 가입 수를 세어 막는 것. 지금은 nginx가 접속 주소 하나당 1분에 60번으로 가입·로그인 요청 수를 막습니다(위의 nginx 설정 표). 설정 화면의 "지금 비밀번호" 시도 제한은 생겼습니다(한 회원당 15분에 5번, 06번 글).
- 메일 서버 설정. `planner.env`에 적으면 켜지게 만들어 두었습니다.
- IPv6 주소는 하나씩 따로 셉니다. 지금 주소(DuckDNS)는 IPv4만 씁니다.

</details>
