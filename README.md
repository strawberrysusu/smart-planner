# smart-planner

날짜마다 라벨을 채우는 개인 캘린더와, 초대 코드로 모인 팀의 캘린더를 만드는 중입니다.

지금 되는 것: 회원가입·로그인, 처음 한 번 하는 설문(상황, 혼자·팀), 상황별 기본 라벨, 내 캘린더(날짜마다 라벨 하나와 시간이 있는 일정), 팀(초대 코드로 만들기·들어가기·나가기, 팀 캘린더, 일정마다 "나만 보기"), 일정 알림(오른쪽 위 종 버튼, 켜 두면 이메일도), 일정 고치기, 설정(닉네임·비밀번호·상황·쓰는 방식 바꾸기, 라벨 이름·색·순서 바꾸기와 만들기·지우기, 이메일 알림 켜기), 추천(상황별 목록에서 룰렛으로 하나 고르고 오늘 일정에 넣기, 목록 고치기), 면접 연습(상황별 기본 질문, 시간 재며 연습하고 횟수 남기기, 답 적어 두기), 목표(날짜까지 D-day, 다 했음 체크), 단어 학습 사이트로 가는 링크(주소를 넣었을 때만). 휴대폰에서는 아래 메뉴, PC에서는 왼쪽 메뉴(내 캘린더 · 팀 · 추천 · 메뉴)로 보입니다. 같은 브라우저의 다른 탭에서 계정이 바뀌면 화면이 그 계정으로 다시 맞춰지고, 여러 요청이 동시에 와도 같은 줄은 하나씩 차례로 바뀝니다. 인터넷에 올릴 준비(화면까지 든 jar 하나, 운영 설정, 로그인 시도 제한, 보안 머리글)도 되어 있습니다.

서버는 Spring Boot, 화면은 React(Vite), DB는 MySQL입니다.

## 필요한 것

- JDK 17
- Node.js `20.19` 이상(20번대) 또는 `22.12` 이상. 화면 도구(Vite 8)가 `^20.19.0 || >=22.12.0`을 요구합니다. 팀은 모두 같은 버전을 쓰는 것이 좋고, 화면 테스트까지 돌리려면 만든 사람과 같은 Node 24 를 권합니다. 버전은 터미널에서 `node -v`로 봅니다.
- MySQL 8.0 과 MySQL Workbench
- IntelliJ IDEA (서버를 켜고 코드를 볼 때)

## 처음 한 번만 하는 일

1. MySQL Workbench 에 root 로 접속해서 `docs/db/01_create_database.sql` 을 실행합니다. 실행하기 전에 파일 안의 `change-this-password` 를 자기가 정한 비밀번호로 바꾸고, 바꾼 채로 저장하지는 않습니다.
2. `config/secret.properties.example` 을 같은 폴더에 `secret.properties` 라는 이름으로 복사하고, 1번에서 정한 비밀번호를 적습니다. 이 파일은 깃허브에 올라가지 않습니다. 알림 메일을 보내고 싶으면 같은 파일 아래쪽의 메일 설정도 채웁니다(없어도 서버는 켜지고, 메일만 안 갑니다).
3. `frontend` 폴더에서 `npm install` 을 실행합니다.
4. IntelliJ 에서 File > Open 으로 이 프로젝트 폴더(`smart-planner`)를 엽니다. `build.gradle` 을 알아보고 "Load Gradle Project" 를 물으면 누릅니다. 오른쪽의 Gradle 창에 `smart-planner` 가 보이면 다 불러온 것입니다. JDK 를 물으면 17 을 고릅니다(File > Project Structure > SDK).

각자의 PC 에 있는 MySQL 은 서로 연결되어 있지 않습니다. 내 PC 에서 가입한 계정과 일정은 내 PC 의 DB 에만 있고, 다른 팀원의 PC 에서는 보이지 않습니다.

## 켜는 법

두 개를 모두 켜야 합니다.

- 서버: IntelliJ 에서 `SmartPlannerApplication` 을 열고 main 왼쪽의 초록색 세모 버튼 (8080)
- 화면: 터미널에서 `frontend` 폴더로 들어가 `npm run dev` (5173)

그다음 브라우저에서 `http://localhost:5173` 을 엽니다.

메뉴의 "단어 학습" 링크는 주소를 넣었을 때만 보입니다. `frontend` 폴더에 `.env.local` 파일을 만들어 `VITE_VOCA_URL=https://단어-사이트-주소` 한 줄을 적고 `npm run dev`를 다시 켭니다. 이 파일은 깃허브에 올라가지 않습니다. 운영용 jar 에 넣는 법은 설명 문서 11번에 있습니다.

`build.gradle` 이 바뀐 뒤에는 IntelliJ 오른쪽의 Gradle 창에서 새로고침(동그란 화살표)을 한 번 누르고 서버를 다시 켭니다. `frontend/package.json` 이 바뀐 뒤에는 `frontend` 폴더에서 `npm install` 을 다시 합니다.

### 포트가 이미 쓰일 때

서버를 켤 때 `Port 8080 was already in use` 가 나오면, 이미 켜 둔 서버가 하나 더 있는 것입니다. IntelliJ 아래쪽 Run 창에서 앞서 켠 것을 빨간 네모 버튼으로 끄고 다시 켭니다. 그래도 같으면 PowerShell 에서 어떤 프로그램이 쓰는지 봅니다.

```powershell
Get-NetTCPConnection -LocalPort 8080 -State Listen | Select-Object OwningProcess
```

나온 번호를 작업 관리자의 "세부 정보" 탭 PID 에서 찾아 끕니다. `npm run dev` 는 5173 이 쓰이고 있으면 5174 처럼 다음 번호로 스스로 바꿔 켜집니다. 터미널에 나온 주소로 들어가면 됩니다.

## 팀 기능을 한 PC 에서 시험하기

팀 기능은 두 계정이 있어야 시험할 수 있습니다. 같은 브라우저 창의 탭들은 로그인(쿠키)을 같이 쓰기 때문에 한 번에 한 계정만 됩니다. 탭 B 에서 다른 계정으로 로그인하면 탭 A 도 그 계정 화면으로 바뀝니다(일부러 그렇게 만들었습니다. 08번 글 참고).

두 계정을 동시에 쓰려면 일반 창과 시크릿 창(Chrome: Ctrl+Shift+N)을 하나씩 열고 각각 다른 계정으로 로그인합니다. 시크릿 창은 쿠키를 따로 씁니다. 팀원끼리 각자의 PC 로는 서로의 계정이 보이지 않으므로(DB 가 따로라서), 팀 기능을 같이 써 보려면 운영 서버(`https://smart-planner.duckdns.org`)에 올린 뒤에 씁니다.

## 테스트

서버 테스트 (Windows PowerShell 에서는 앞에 `.\` 를 붙입니다):

```powershell
.\gradlew.bat test
```

Git Bash 나 맥에서는 `./gradlew test` 입니다. 테스트는 MySQL 대신 메모리 속 DB를 쓰기 때문에 MySQL 이 꺼져 있어도 돌아갑니다. 결과는 `build/reports/tests/test/index.html` 을 브라우저로 열면 볼 수 있습니다.

화면 테스트 (`frontend` 폴더에서):

```powershell
npm test
```

날짜 계산, 알림 값, 서버 답 처리(`api.ts`), 추천 룰렛의 무작위 고르기와 한국 시간 계산, 면접 연습의 시계·글자 수 계산, 목표의 D-day·정렬, 단어 학습 주소 검사를 확인합니다. 새 도구를 설치하지 않고 Node 에 들어 있는 테스트 기능과, TypeScript 파일을 바로 읽는 Node 의 기능을 씁니다. Node 24 에서 확인했습니다. Node 20 에는 TypeScript 파일을 바로 읽는 기능이 없어서 이 명령만 돌지 않습니다(화면 켜기와 빌드는 됩니다). 그래서 팀은 Node 24 를 권합니다. `npx tsc -b` 와 `npm run lint` 도 통과해야 합니다.

## 운영 서버에 올리기

```powershell
.\gradlew.bat bootJar
```

화면(React)을 빌드해서 jar 안에 같이 넣습니다. 결과는 `build/libs/smart-planner.jar` 하나이고, 이 파일만 켜도 `/`에서 화면이, `/api`에서 서버가 답합니다. 처음에는 `frontend`에서 `npm ci`를 하므로 Node.js가 있어야 하고, Windows 에서는 `npm run dev`를 끄고 실행합니다(켜 둔 채로 하면 설치 중인 파일이 잠겨서 실패할 수 있습니다). 테스트와 IntelliJ 실행은 npm을 돌리지 않습니다.

운영 서버는 플래너 전용 AWS Lightsail 서버(`https://smart-planner.duckdns.org`)입니다. 서버를 처음부터 세우는 순서와 운영 명령은 [docs/deploy.md](docs/deploy.md), 서버에 놓는 파일은 [deploy](deploy/) 폴더에 있습니다. 왜 그렇게 했는지는 설명 문서 07번에 있습니다.

## main 에 올리면 사이트에 반영됩니다

`main` 에 커밋이 올라오면(직접 올리기, 웹에서 파일 올리기, PR 합치기 모두) 깃허브가 테스트하고 jar 를 만들고, 서버가 1분 안에 받아 가서 바꿔 끼웁니다. 보통 5~8분 뒤 사이트에서 새로 고침하면 보입니다.

- 결과는 저장소의 **Actions** 탭에서 봅니다. 초록 체크(✅)면 사이트에 올라간 것이고, 빨간 X(❌)면 올라가지 않았고 사이트는 이전 버전 그대로입니다. 그 실행을 눌러 맨 아래 요약을 보면 어디서 막혔는지 나옵니다.
- 테스트(`./gradlew test`, `frontend` 의 `npm test`와 `npm run build`)가 하나라도 실패하면 사이트로 가지 않습니다. PR 을 열면 테스트만 먼저 돌아서, 합치기 전에 초록인지 볼 수 있습니다.
- 새 버전이 서버에서 켜지지 않으면 서버가 스스로 이전 버전으로 되돌립니다. 올리기 직전에 DB 를 백업합니다.
- 표에 열을 더할 때는 **비워 둘 수 있는 열(NULL 허용)** 로 만듭니다. 서버는 없는 표·열을 스스로 더하지만, 비울 수 없는 열을 더한 버전에서 이전 버전으로 되돌리면 저장이 실패합니다. 열 이름을 바꾸거나 지우지 않습니다.
- `docs/`, `deploy/`, `.md` 파일만 바꾼 커밋은 사이트와 상관없어서 돌지 않습니다.
- 릴리스 `live` 는 서버가 jar 를 받아 가는 곳입니다. 손으로 고치거나 지우지 않습니다.

## 설명 문서

기능을 하나 만들 때마다 어떤 파일의 어느 줄을 지나가는지 적어 둡니다.

- [01. 버튼을 누르면 서버 답이 화면에 뜨기까지](docs/explain/01-request-flow.md)
- [02. 가입하고 로그인하기](docs/explain/02-auth.md)
- [03. 설문과 상황별 기본 라벨](docs/explain/03-survey-labels.md)
- [04. 내 캘린더와 팀 캘린더](docs/explain/04-calendar-team.md)
- [05. 일정 알림 (종 버튼과 이메일)](docs/explain/05-notifications.md)
- [06. 설정과 일정 고치기](docs/explain/06-settings.md)
- [07. 인터넷에 올리기 (배포 준비)](docs/explain/07-deploy.md)
- [08. 동시에 일어나는 일 — 잠금과 늦은 응답](docs/explain/08-concurrency.md)
- [09. 추천 (룰렛)](docs/explain/09-recommend.md)
- [10. 면접 연습 (쉬운 판)](docs/explain/10-interview.md)
- [11. 목표와 단어 학습 연결](docs/explain/11-goals.md)
