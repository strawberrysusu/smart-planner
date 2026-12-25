<div align="center">
  <img src="frontend/public/icon-192.png" width="72" height="72" alt="">
  <h1>pentask · 펜타스크</h1>
  <p><strong>내 일정과 팀의 약속을 한눈에</strong></p>
  <p>
    <a href="https://pentask.duckdns.org/calendar"><strong>펜타스크 열기</strong></a> ·
    <a href="#로컬-실행">로컬 실행</a> ·
    <a href="#개발-가이드">개발 가이드</a>
  </p>
</div>

펜타스크는 **개인 일정과 할 일을 관리하고 팀원과 약속을 공유하는 웹 플래너**입니다. 금요일 발표 시간은 팀 달력에 공유하고, 목요일까지 끝낼 자료 검토는 내 할 일로 관리할 수 있습니다.

## 주요 화면

<table>
  <tr>
    <th width="50%">내 달력</th>
    <th width="50%">팀 달력</th>
  </tr>
  <tr>
    <td valign="top">
      <a href="docs/screenshots/calendar.png"><img src="docs/screenshots/calendar.png" alt="12월 월간 달력에 수업, 팀 회의, 수영 일정과 마감일이 있는 할 일이 표시된 모습" width="100%"></a>
      <br>색으로 일정을 구분하고 할 일의 마감일을 함께 봅니다.
    </td>
    <td valign="top">
      <a href="docs/screenshots/team-week.png"><img src="docs/screenshots/team-week.png" alt="졸업 프로젝트 팀의 주간 시간표와 선택한 날짜의 팀원별 일정 및 고정 메모" width="100%"></a>
      <br>팀원별로 빈 시간을 비교하고 공지는 팀 메모에 남깁니다.
    </td>
  </tr>
  <tr>
    <th>할 일</th>
    <th>이끼풀 키우기</th>
  </tr>
  <tr>
    <td valign="top">
      <a href="docs/screenshots/tasks.png"><img src="docs/screenshots/tasks.png" alt="프로젝트, 취업 준비, 일상으로 나눈 할 일 목록과 남은 일수, 세부 단계, 완료율" width="100%"></a>
      <br>큰 일을 단계별로 나누고 목록마다 진행률을 확인합니다.
    </td>
    <td valign="top">
      <a href="docs/screenshots/kokedama.png"><img src="docs/screenshots/kokedama.png" alt="새싹을 모아 키운 이끼풀과 색상, 장식, 화분을 고르는 화면" width="100%"></a>
      <br>하루 활동 목표에 맞춰 새싹을 모으고 이끼풀을 키웁니다.
    </td>
  </tr>
</table>

### 모바일 · 다크 모드

<table>
  <tr>
    <th width="33%">일정 목록</th>
    <th width="33%">할 일과 마감일</th>
    <th width="33%">이끼풀</th>
  </tr>
  <tr>
    <td><a href="docs/screenshots/mobile-agenda.png"><img src="docs/screenshots/mobile-agenda.png" width="100%" alt="휴대폰에서 시간순으로 본 오늘과 다음 날의 일정"></a></td>
    <td><a href="docs/screenshots/mobile-tasks.png"><img src="docs/screenshots/mobile-tasks.png" width="100%" alt="휴대폰에서 확인하는 발표 자료 검토 단계와 마감일"></a></td>
    <td><a href="docs/screenshots/mobile-kokedama.png"><img src="docs/screenshots/mobile-kokedama.png" width="100%" alt="다크 모드에서 본 이끼풀과 오늘의 활동 균형"></a></td>
  </tr>
</table>

<sub>실제 앱에 예시 데이터를 넣어 캡처했습니다. 이미지를 누르면 크게 볼 수 있습니다.</sub>

## 처음 사용하는 방법

> **가입 없이 체험하기**<br>[로그인 화면](https://pentask.duckdns.org/calendar)에서 **게스트로 체험하기**를 누르고 날짜를 골라 일정을 추가해 보세요. 휴대폰에서는 **예시 일정 보기**를 먼저 펼치세요. 체험 중 입력한 내용은 저장되지 않습니다.

1. **팀에 모이기** — 한 명이 **팀 관리**에서 팀을 만들고 초대 코드를 전달합니다. 나머지 팀원은 코드로 가입합니다.
2. **약속 공유하기** — 새 일정을 만들 때 공유할 팀을 고릅니다. 개인 약속은 **나만 보기**로 두면 팀 달력에 표시되지 않습니다.
3. **진행 상황 확인하기** — 할 일 목록과 목표는 기본적으로 비공개입니다. 공유할 팀을 선택하면 팀원이 완료 여부를 볼 수 있습니다.

> **첫 팀에 가입하기 전**<br>기존 일정 중 ‘나만 보기’로 설정하지 않은 일정도 첫 팀에 보입니다. 공유 일정의 주소와 회의 링크도 함께 보이므로 가입 전에 확인하세요. 날짜에 붙인 라벨은 모든 소속 팀에 표시됩니다. [공유 범위 자세히 보기](https://pentask.duckdns.org/privacy.html)

## 일정 하나가 저장되는 과정

| 단계 | 하는 일 | 관련 코드 |
| --- | --- | --- |
| 1. 입력 | 날짜와 시간을 고르고 제목을 입력합니다. | [EventModal.tsx](frontend/src/ui/components/EventModal.tsx) |
| 2. 요청 | **일정 추가**를 누르면 화면이 서버에 입력한 내용을 보냅니다. | [usePlannerEvents.ts](frontend/src/usePlannerEvents.ts) |
| 3. 확인 | 서버가 로그인한 회원, 일정 시간, 공유할 팀을 확인합니다. | [CalendarController.java](src/main/java/com/planner/calendar/CalendarController.java) · [CalendarService.java](src/main/java/com/planner/calendar/CalendarService.java) |
| 4. 저장 | JPA를 통해 MySQL의 `schedules` 테이블에 기록합니다. | [Schedule.java](src/main/java/com/planner/calendar/Schedule.java) · [ScheduleRepository.java](src/main/java/com/planner/calendar/ScheduleRepository.java) |

| 구성 | 사용 기술 |
| --- | --- |
| 화면 | React · TypeScript · Vite · Tailwind CSS |
| 서버 | Java 17 · Spring Boot · Spring Data JPA |
| 데이터와 배포 | MySQL 8 · Flyway · Docker Compose · GitHub Actions |

## 로컬 실행

Git, JDK 17, Node.js 24, MySQL 8이 필요합니다. 처음 설치한다면 아래 **설치부터 첫 실행까지**를 펼쳐 보세요.

1. [저장소](https://github.com/strawberrysusu/smart-planner)를 내려받고 프로젝트 폴더 `smart-planner`를 엽니다.
2. 로컬 MySQL에서 [DB 생성 SQL](docs/db/01_create_database.sql)의 `your-password`를 본인이 정한 값으로 바꿔 한 번 실행합니다. 비밀번호를 넣은 SQL 파일은 저장소에 올리지 마세요.
3. [설정 예시](config/secret.properties.example)를 `config/secret.properties`로 복사하고 `spring.datasource.password`에 같은 값을 넣습니다.
4. 프로젝트 폴더에서 터미널을 두 개 열고 아래 명령을 각각 실행합니다.

**터미널 1 · 서버**

```powershell
.\gradlew.bat bootRun
```

macOS와 Linux에서는 `./gradlew bootRun`을 사용합니다.

**터미널 2 · 화면**

```sh
cd frontend
npm ci
npm run dev
```

[localhost:5173](http://localhost:5173)에서 접속합니다. 로컬에서 메일 발송을 설정하지 않았다면 같은 PC의 [개발용 발송함](http://localhost:8080/api/auth/mail-outbox)에서 가입 인증번호를 확인할 수 있습니다.

## 개발 가이드

[화면별 코드 찾기](frontend/README.md) · [요청과 응답 흐름](docs/explain/01-request-flow.md) · [팀 달력](docs/explain/04-calendar-team.md) · [동시 수정 처리](docs/explain/08-concurrency.md) · [배포 안내](docs/deploy.md)

<details>
<summary><strong>설치부터 첫 실행까지 · Windows와 macOS</strong></summary>

## 먼저 알아 둘 말

| 말 | 뜻 |
| --- | --- |
| 터미널 | 글자로 명령을 적는 창이에요. Windows의 PowerShell, Mac의 터미널, IntelliJ 아래쪽의 `Terminal`(터미널) 탭이 모두 터미널이에요. |
| 서버 | 로그인과 저장을 맡는 프로그램이에요. IntelliJ에서 켜고, 주소 끝 번호는 `8080`이에요. |
| 화면 | 브라우저에 보이는 부분이에요. 터미널에서 켜고, 주소 끝 번호는 `5173`이에요. |
| DB | 계정과 일정, 할 일을 담아 두는 곳이에요. MySQL이라는 프로그램을 써요. |
| 저장소 | 깃허브에 있는 이 프로젝트예요. 지금 보고 있는 곳이에요. |

서버와 화면은 따로 켜요. 둘 다 켜져 있어야 내 컴퓨터에서 사이트가 움직여요.

## 내 컴퓨터에서 켜기

1~5번은 처음 한 번만 하고, 6번은 켤 때마다 해요.

IntelliJ 메뉴는 영어 이름으로 적고, 한국어 화면에서 보이는 이름을 괄호 안에 적었어요.

### 1. 프로그램 4개 설치하기

| 프로그램 | Windows | Mac |
| --- | --- | --- |
| Git | https://git-scm.com/download/win 에서 받아 설치해요. 묻는 것은 모두 `Next`로 넘어가면 돼요. | 터미널에 `git --version`을 적고 Enter를 눌러요. 개발자 도구를 설치하겠냐는 창이 뜨면 `설치`를 눌러요. |
| IntelliJ IDEA | https://www.jetbrains.com/idea/download/ 에서 받아 설치해요. | 같은 주소에서 Mac용을 받아요. Apple 칩이면 `Apple Silicon`, 인텔 Mac이면 `Intel`을 골라요. |
| Node.js | https://nodejs.org/ko/download 로 들어가요. 맨 위 문장에서 `v26`처럼 보이는 버전 칸을 눌러 `v24`로 시작하는 것으로 바꾸고, 아래쪽의 `Windows 설치 프로그램 (.msi)`를 눌러 받아 설치해요. | 같은 주소에서 버전을 `v24`로 시작하는 것으로 바꾸고, 아래쪽의 macOS 설치 프로그램(.pkg)을 받아 설치해요. |
| MySQL 8.0 | https://dev.mysql.com/downloads/installer/ 에서 아래쪽 큰 파일을 받아요. 아래 "MySQL 설치할 때"를 같이 봐요. | https://dev.mysql.com/downloads/mysql/ 에서 받아요. 아래 "MySQL 설치할 때"를 같이 봐요. |

터미널을 여는 방법은 이래요.

- Windows: 화면 아래 검색 칸에 `powershell`을 적고 `Windows PowerShell`을 눌러요.
- Mac: `⌘`(command)와 스페이스를 같이 누르고 `터미널`을 적은 뒤 Enter를 눌러요.

내 Mac이 Apple 칩인지는 화면 왼쪽 위 사과 모양 > `이 Mac에 관하여`에서 볼 수 있어요. `칩` 칸에 `Apple M1`처럼 적혀 있으면 Apple 칩이에요.

**MySQL 설치할 때**

- 내려받기 단추를 누르면 로그인하라는 화면이 나와요. 아래쪽의 `No thanks, just start my download.`를 누르면 가입 없이 받아져요.
- Windows: 설치 종류(Setup Type)를 묻는 화면에서 `Full`을 고르면 MySQL 서버와 MySQL Workbench(DB를 들여다보는 프로그램)가 같이 깔려요. 나머지 화면은 `Next`와 `Execute`로 넘어가요.
- Mac: `Select Version`에서 `8.0`으로 시작하는 것을, `Select Operating System`에서 `macOS`를 골라요. Apple 칩이면 `ARM`, 인텔 Mac이면 `x86`이 적힌 `DMG Archive`를 받아 설치해요. MySQL Workbench는 https://dev.mysql.com/downloads/workbench/ 에서 따로 받아요.
- 설치 중에 `root` 비밀번호를 정하는 화면이 나와요. 3번에서 쓰니까 적어 둬요.

**잘 깔렸는지 보기**

터미널을 새로 열고 아래 두 줄을 한 줄씩 적어 봐요.

```
git --version
node -v
```

`git version 2.…`와 `v24.…`처럼 숫자가 나오면 돼요. Node.js는 `20.19` 이상의 20번대나 `22.12` 이상이면 화면이 켜지지만, 팀은 화면 테스트까지 도는 24를 권해요.

자바(JDK 17)는 따로 설치하지 않아도 돼요. 2번에서 IntelliJ가 받아 줘요.

### 2. 코드 받기

깃허브의 초록색 `Code` 단추에 있는 `Download ZIP`으로는 받지 않아요. ZIP으로 받으면 IntelliJ에 Git 메뉴가 뜨지 않고, 나중에 최신 코드를 다시 받을 수도 없어요. 아래처럼 터미널로 받아요.

Windows (PowerShell):

```powershell
mkdir -Force C:\Dev
cd C:\Dev
git clone https://github.com/strawberrysusu/smart-planner.git
```

Mac (터미널):

```bash
mkdir -p ~/Dev
cd ~/Dev
git clone https://github.com/strawberrysusu/smart-planner.git
```

끝나면 `Dev` 폴더 안에 `smart-planner` 폴더가 생겨요. 이 글은 이 위치를 기준으로 적었어요.

이제 IntelliJ에서 열어요.

1. IntelliJ를 켜고 `Open`(열기)을 눌러요. 이미 다른 프로젝트가 열려 있으면 `File > Open`(파일 > 열기)을 눌러요.
2. 방금 받은 `smart-planner` 폴더를 고르고 `OK`를 눌러요. Windows는 `C:\Dev\smart-planner`, Mac은 사용자 폴더 안의 `Dev/smart-planner`예요.
3. 이 프로젝트를 믿겠냐고 물으면 `Trust Project`를 눌러요.
4. 자바를 정해요. `File > Project Structure`(파일 > 프로젝트 구조)를 열고 `SDK` 칸을 눌러요. `17`로 시작하는 것이 있으면 고르고, 없으면 `Download JDK`를 눌러 `Version`을 `17`로 맞춘 뒤 `Download`를 눌러요.
5. `Load Gradle Project`를 물으면 눌러요. 이미 불러오다가 오류가 났으면 오른쪽 `Gradle` 창의 새로 고침을 눌러요. 처음에는 몇 분 걸려요.

오른쪽 `Gradle` 창(코끼리 그림)에 `smart-planner`가 보이고 오류 없이 끝났는지 봐요. 자바 버전 오류가 계속되면 [팀원 안내서](docs/beginner-guide.md)에서 `Gradle JVM`을 검색해 프로젝트와 Gradle이 둘 다 17을 쓰는지 확인해요.

### 3. DB 만들기

1. MySQL Workbench를 켜요. 첫 화면의 `Local instance`로 시작하는 상자를 누르고, 1번에서 정한 `root` 비밀번호를 넣어요.
2. `File > Open SQL Script`를 누르고 `smart-planner` 폴더 안의 `docs/db/01_create_database.sql`을 열어요.
3. `IDENTIFIED BY 'your-password'`에서 작은따옴표 안의 `your-password`만 본인이 정한 비밀번호로 바꿔요. 맨 앞에 `--`가 붙은 줄은 설명이라 바꿔도 적용되지 않아요. `root`와 다른 연습용 비밀번호를 정하고 4번에서도 같은 값을 써요.
4. 글 위쪽의 번개 모양 단추를 눌러요. 아래쪽 `Output`에 초록색 체크가 줄줄이 나오면 된 거예요.
5. 창을 닫을 때 저장하겠냐고 물으면 `Don't Save`를 눌러요. 비밀번호가 적힌 채로 저장되면 깃허브에 올라갈 수 있어요.

각자 컴퓨터의 DB는 서로 이어져 있지 않아요. 내 컴퓨터에서 가입한 계정과 일정, 할 일은 내 컴퓨터에만 있고, 다른 팀원의 컴퓨터에서는 보이지 않아요.

### 4. 비밀번호 파일 만들기

서버가 DB에 들어갈 때 쓸 비밀번호를 적어 두는 파일이에요. 이 파일은 깃허브에 올라가지 않아요.

1. 프로젝트 맨 위의 [config](config/) 폴더를 펼쳐요. `src/main/java/com/planner/config`는 자바 설정 코드가 있는 다른 곳이에요.
2. `secret.properties.example`을 누르고 복사해요. Windows는 `Ctrl+C`, Mac은 `⌘C`예요.
3. `config` 폴더를 누르고 붙여 넣어요. Windows는 `Ctrl+V`, Mac은 `⌘V`예요. 이름을 묻는 칸에 `secret.properties`라고 적고 `OK`를 눌러요.
4. 새로 생긴 `secret.properties`를 열어요. **맨 앞이 `spring.datasource.password=`인 줄**에서 등호 뒤의 `write-your-own-password-here`만 3번에서 정한 비밀번호로 바꿔요. 따옴표를 넣지 않아요. `#`으로 시작하는 설명 줄은 바꿔도 적용되지 않아요.

견본이 없는 버전이라면 프로젝트 맨 위에 `config` 폴더를 만들고 그 안에 `secret.properties`를 직접 만들어요. 아래 한 줄의 등호 뒤를 3번에서 정한 비밀번호로 바꿔요. SQL에서 쓴 작은따옴표는 넣지 않아요. 실제 비밀번호를 채운 파일은 공유하지 않아요.

```properties
spring.datasource.password=write-your-own-password-here
```

알림 메일을 보내고 싶으면 같은 파일 아래쪽의 메일 설정도 채워요. 비워 둬도 서버는 켜지고, 메일만 가지 않아요. 이때 가입 인증번호는 메일 대신 http://localhost:8080/api/auth/mail-outbox 에서 볼 수 있어요.

### 5. 화면에 필요한 것 받기

1. IntelliJ 아래쪽의 `Terminal`(터미널) 탭을 눌러요. 안 보이면 Windows는 `Alt+F12`, Mac은 `⌥F12`를 눌러요.
2. 아래 두 줄을 한 줄씩 적고 Enter를 눌러요.

```
cd frontend
npm install
```

1~2분 걸려요. 끝에 `added … packages`가 나오면 돼요.

### 6. 켜기

**서버 켜기**

1. 프로젝트 창에서 `src > main > java > com > planner`를 차례로 펼치고 `SmartPlannerApplication`을 두 번 눌러 열어요.
2. `main`이 적힌 줄 왼쪽의 초록색 세모를 누르고 `Run`(실행)을 골라요.
3. 아래 창에 `Started SmartPlannerApplication`이 나오면 켜진 거예요. 처음에는 몇 분 걸릴 수 있어요.

**화면 켜기**

1. IntelliJ의 `Terminal`(터미널) 탭에서 지금 있는 곳이 `frontend`인지 봐요. Windows PowerShell이나 Mac 터미널에서 `pwd`로 경로를 확인해요. 맨 끝이 `smart-planner\frontend`(Mac은 `smart-planner/frontend`)면 맞아요. 끝이 `smart-planner`면 `cd frontend`를 적어요.
2. 아래를 적고 Enter를 눌러요.

```
npm run dev
```

3. `Local: http://localhost:5173/`가 나오면 켜진 거예요.

**브라우저로 보기**

터미널의 `Local` 옆 주소를 열어요. 보통 `http://localhost:5173/`이고, 그 번호가 이미 쓰이면 5174처럼 달라져요. 브라우저 탭 제목은 `pentask — 캘린더 & 할 일`이에요. 처음이면 로그인 창의 `회원가입`을 눌러요. 메일 설정을 비워 뒀다면 인증번호는 http://localhost:8080/api/auth/mail-outbox 에서 확인해요. 로그인한 상태라면 설문이나 달력이 바로 열릴 수 있어요.

**끄기**

- 화면: 터미널을 누르고 `Ctrl+C`를 눌러요. Mac도 `control+C`예요.
- 서버: IntelliJ 아래쪽 `Run` 창의 빨간 네모를 눌러요.

</details>

<details>
<summary><strong>실행 오류 해결 · 포트와 DB 연결</strong></summary>

## 자주 막히는 곳

| 보이는 것 | 까닭 | 이렇게 해요 |
| --- | --- | --- |
| IntelliJ에 Git 메뉴가 없어요. | ZIP으로 받았거나 Git이 깔려 있지 않아요. | Git을 설치하고 IntelliJ를 껐다 켜요. ZIP으로 받았다면 2번대로 다시 받아요. |
| 터미널에 `Could not read package.json`이 나와요. | `frontend` 폴더가 아닌 곳에서 `npm`을 적었어요. | `cd frontend`를 적고 다시 해요. |
| 터미널이 `npm`을 찾을 수 없다고 해요. | Node.js가 없거나, 설치한 뒤에 터미널을 새로 열지 않았어요. | Node.js를 설치하고 IntelliJ를 껐다 켜요. |
| 브라우저에 `서버에 연결할 수 없습니다`가 떠요. 터미널에는 `http proxy error`가 나와요. | 화면만 켜져 있고 서버가 꺼져 있어요. | 6번의 "서버 켜기"를 해요. |
| `localhost:8080`을 열었더니 404가 나와요. | IntelliJ에서 서버만 켜면 8080에 화면 파일이 없어요. | `npm run dev`를 켠 터미널의 `Local` 주소를 열어요. 화면을 함께 넣은 jar를 실행한 경우에는 서버 주소에서도 화면이 열려요. |
| 브라우저 탭에 Vite 그림이 보여요. | 탭의 작은 그림만 그런 거예요. 고장이 아니에요. | 그대로 쓰면 돼요. |
| 화면 가운데에 `Vite + React`와 `count is 0`이 보여요. | 우리 프로젝트가 아닌 다른 폴더를 켰어요. | 2번에서 받은 `smart-planner` 폴더를 열고 다시 켜요. |
| 서버 창에 `Access denied … (using password: NO)`가 나와요. | 비밀번호 파일이 없거나 이름이 달라요. | 4번을 다시 봐요. 파일 이름은 `secret.properties`예요. |
| 서버 창에 `Access denied … (using password: YES)`가 나와요. | 비밀번호가 다르거나 `planner` 계정이 없을 수 있어요. | 3번에서 계정 만들기가 성공했는지, 4번의 등호 뒤가 같은 비밀번호인지 확인해요. |
| 서버 창에 `Unknown database 'smart_planner'`가 나와요. | DB를 아직 만들지 않았어요. | 3번을 해요. |
| 서버 창에 `Communications link failure`가 나와요. | MySQL이 꺼져 있어요. | Windows는 `서비스` 앱에서 `MySQL80`을 시작해요. Mac은 `시스템 설정 > MySQL`에서 켜요. |
| 3번을 다시 했더니 `CREATE USER failed`가 나와요. | 계정이 이미 있다면 다시 만들 수 없어요. | 다시 실행해도 기존 비밀번호는 바뀌지 않아요. 처음 정한 값과 `GRANT` 실행 결과를 확인해요. |
| 서버 창에 `Port 8080 was already in use`가 나와요. | 서버가 이미 하나 켜져 있어요. | 아래 "8080이 이미 쓰일 때"를 봐요. |

### 8080이 이미 쓰일 때

IntelliJ 아래쪽 `Run` 창에서 앞서 켠 것을 빨간 네모로 끄고 다시 켜요. 그래도 같으면 어떤 프로그램이 쓰고 있는지 봐요.

Windows (PowerShell):

```powershell
Get-NetTCPConnection -LocalPort 8080 -State Listen | Select-Object OwningProcess
```

나온 번호를 작업 관리자의 `세부 정보` 탭 `PID`에서 찾아 꺼요.

Mac (터미널):

```bash
lsof -i :8080
```

`PID` 칸의 번호를 보고 `kill 번호`를 적어요.

화면은 5173이 쓰이고 있으면 5174처럼 다음 번호로 스스로 바꿔 켜져요. 터미널에 나온 주소로 들어가면 돼요.

</details>

<details>
<summary><strong>테스트 실행과 두 계정으로 팀 기능 확인하기</strong></summary>

## 팀 기능을 한 컴퓨터에서 시험하기

팀 기능은 두 계정이 있어야 시험할 수 있어요. 같은 브라우저 창의 탭들은 로그인을 같이 쓰기 때문에 한 번에 한 계정만 돼요. 탭 B에서 다른 계정으로 로그인하면 탭 A도 그 계정 화면으로 바뀌어요. 일부러 그렇게 만들었어요(설명 문서 08번).

두 계정을 동시에 쓰려면 일반 창과 시크릿 창을 하나씩 열고 각각 다른 계정으로 로그인해요. Chrome에서 시크릿 창은 Windows는 `Ctrl+Shift+N`, Mac은 `⌘⇧N`이에요.

각자 로컬에서 실행하면 PC마다 별도의 DB를 쓰기 때문에 서로의 계정이 보이지 않아요. 팀 기능을 같이 써 보려면 사이트(`https://pentask.duckdns.org`)에서 해요.

## 테스트 돌려 보기

고친 뒤에 다른 곳이 망가지지 않았는지 컴퓨터가 대신 확인해 주는 거예요. 올리면 깃허브가 알아서 돌리니까, 미리 보고 싶을 때만 해요.

서버 테스트는 `smart-planner` 폴더에서 해요.

Windows (PowerShell):

```powershell
.\gradlew.bat test
```

Mac (터미널):

```bash
./gradlew test
```

테스트는 MySQL 대신 메모리 속 DB를 써서 MySQL이 꺼져 있어도 돌아가요. 결과는 `build/reports/tests/test/index.html`을 브라우저로 열면 볼 수 있어요.

화면 테스트는 `frontend` 폴더에서 해요. Windows와 Mac이 같아요.

```
npm test
```

날짜 계산, 알림 값, 서버 답 처리(`api.ts`), 추천 룰렛의 무작위 선택, 한국 시간 계산, 면접 연습의 시계와 글자 수 계산, 목표의 D-day와 정렬, 단어 학습 주소 검사를 확인해요. Node 24에서 확인했어요. Node 20에는 TypeScript 파일을 바로 읽는 기능이 없어서 이 명령만 돌지 않아요(화면 켜기와 빌드는 돼요). `npm run build`로 타입 검사와 화면 빌드도 확인하세요. `npm run lint`는 흔한 실수를 알려 줘요. [현재 자동 검사](.github/workflows/deploy.yml)는 lint가 실패해도 다음 단계로 진행하므로 경고는 따로 읽어 보세요.

</details>

<details>
<summary><strong>코드 받기 · 브랜치와 PR · 파일 올리기</strong></summary>

## 최신 코드 받기

다른 사람이 올린 것을 내 컴퓨터로 받아 오는 일이에요.

1. IntelliJ에서 Windows는 `Ctrl+T`, Mac은 `⌘T`를 눌러요. 메뉴로는 `Git > Update Project`예요.
2. 뜨는 창에서 `OK`를 눌러요.

받은 뒤에는 서버와 화면을 껐다 켜요. 이럴 때는 하나를 더 해요.

- `frontend/package.json`이 바뀌었으면 터미널의 `frontend` 폴더에서 `npm install`을 다시 해요.
- `build.gradle`이 바뀌었으면 오른쪽 `Gradle` 창의 새로 고침(동그란 화살표)을 누르고 서버를 다시 켜요.

## 고친 것 올리기

저장소에 올리려면 저장소 주인이 내 깃허브 계정을 초대해 줘야 해요. 초대 메일에서 수락을 눌러요.

1. IntelliJ에서 Windows는 `Ctrl+K`, Mac은 `⌘K`를 눌러요. 내가 바꾼 파일 목록이 보여요.
2. 올릴 파일에 체크하고, 아래 칸에 무엇을 바꿨는지 한 줄 적어요.
3. `Commit and Push`를 누르고, 다음 창에서 `Push`를 눌러요.
4. 처음에는 이름과 이메일을 묻거나 깃허브에 로그인하라는 창이 떠요. 깃허브에 가입한 이름과 이메일을 적고, 로그인은 `Log In via GitHub`를 눌러 브라우저에서 해요.

푸시한 브랜치에 올라가요. 현재 브랜치가 `main`이면 앱 코드를 올리는 순간 자동 배포 검사가 시작돼요. 혼자 해 보는 실습 내용은 올리지 않아도 돼요.

팀과 함께 고칠 때는 **고치기 전**에 가지(branch)를 만들어 두면 합치기 전에 시험해 볼 수 있어요.

1. IntelliJ 창 위쪽이나 오른쪽 아래의 `main`을 누르고 `New Branch`를 골라 이름을 적어요.
2. 위와 같이 `Commit and Push`를 해요.
3. 깃허브의 저장소 화면에 뜨는 `Compare & pull request`를 누르고 `Create pull request`를 눌러요. 이것을 PR이라고 불러요.
4. 바뀐 파일과 검사 결과를 확인하고 팀과 합치기로 했을 때 `Merge pull request`를 눌러요. 문서만 바꾼 PR에는 검사가 뜨지 않을 수도 있어요.

## 파일만 올리기

코드가 아닌 파일은 깃허브 화면에서 바로 올릴 수 있어요. 아무것도 설치하지 않아도 돼요.

| 폴더 | 올리는 것 |
| --- | --- |
| [docs/team/design](docs/team/design) | 화면 시안, 디자인 기준, 시안 링크 |
| [docs/team/copy](docs/team/copy) | 화면 문구 표, 아이콘 표 |
| [docs/team/review](docs/team/review) | 사이트를 써 보고 찾은 고칠 점 |
| [docs/team/backend](docs/team/backend) | 서버 쪽에서 정리한 것 |
| [docs/team/practice](docs/team/practice) | 자바 연습 여덟 개. 올리는 곳이 아니라 받아 가는 곳이에요. |

1. 깃허브에 로그인하고 올릴 폴더로 들어가요.
2. 오른쪽 위의 `Add file`을 누르고 `Upload files`를 골라요.
3. 파일을 끌어다 놓고 아래의 초록색 `Commit changes`를 눌러요.

올린 사람 이름으로 기록이 남아요. `docs` 폴더와 `.md` 파일만 바꾼 것은 사이트와 상관없어서, 올려도 사이트는 그대로예요.

</details>

<details>
<summary><strong>운영 배포와 DB 변경 시 주의 사항</strong></summary>

## main에 올리면 사이트에 반영돼요

`main`에 앱 변경이 들어오면 깃허브가 테스트하고 묶음 파일(jar)을 만들어요. 서버가 주기적으로 새 파일을 확인해서 바꿔 끼워요. `docs/`, `deploy/` 아래 파일과 `.md` 파일만 바꾸면 이 과정이 생략돼요. 자바 파일 안의 주석은 코드와 같은 파일에 있으므로 검사 대상이에요. [배포 순서와 확인 방법](docs/explain/07-deploy.md)을 참고하세요.

결과는 저장소의 `Actions` 탭에서 봐요.

| 표시 | 뜻 |
| --- | --- |
| `3. 사이트 확인`까지 초록 체크 | 사이트가 새 버전으로 열리고, 서버도 반영을 끝냈다고 적은 거예요. |
| 빨간 X | 실패한 단계를 확인해요. 테스트에서 멈추면 배포되지 않아요. 사이트 확인 단계에서 실패했다면 [현재 버전](https://pentask.duckdns.org/version.json)과 [배포 결과](https://pentask.duckdns.org/deploy-status.json)도 비교해요. |
| 회색(Cancelled) | 실행이 중단됐어요. 뒤에 새 커밋이 올라와 앞 실행을 취소한 경우라면 최신 실행에서 결과를 확인해요. |

자기 실행의 초록 체크를 직접 보고 싶으면 앞 실행의 `3. 사이트 확인`이 끝난 뒤(보통 5~8분)에 합쳐요.

알아 두면 좋은 것들이에요.

- 테스트가 하나라도 실패하면 사이트로 가지 않아요. PR을 열면 테스트만 먼저 돌아서, 합치기 전에 초록인지 볼 수 있어요.
- 새 버전이 서버에서 켜지지 않으면 서버가 스스로 이전 버전으로 되돌려요. 올리기 직전에는 DB를 백업해요.
- `docs/`, `deploy/`, `.md` 파일만 바꾼 것은 사이트와 상관없어서 돌지 않아요.
- 릴리스 `live`는 서버가 jar를 받아 가는 곳이에요. 손으로 고치거나 지우는 곳이 아니에요.

### 문구를 바꿀 때

[화면 문구 안내](docs/team/copy/README.md)에서 지금 쓰는 파일을 찾아요. 이전 문장으로 `src/test`와 `frontend/tests`도 검색해요. 팀이 바꾸려던 문장인지, 버튼이나 오류 안내 자체가 사라진 건지 확인하세요. 의도한 문장 변경일 때만 그 글자를 그대로 검사하는 테스트의 기대 문구를 맞추고 다시 실행해요.

### DB의 표를 바꿀 때

- 표나 열을 더하거나 바꿀 때는 엔티티와 함께 `src/main/resources/db/migration`에 **다음 번호의 SQL 파일**(예: `V14__add_something.sql`)을 넣어요. 운영 서버는 켜질 때 이 파일로만 표를 바꿔요. 새 표나 열의 SQL 파일을 빠뜨리면 자동 검사에서 막혀요. 글자 수, 빈 값 허용, 정해진 값 목록(enum)만 바꾼 것은 검사가 찾지 못하니 SQL 파일을 넣었는지 직접 확인해요. 새 열은 **비워 둘 수 있게(NULL 허용)** 만들어요. 비울 수 없는 열을 더한 버전에서 이전 버전으로 되돌리면 저장이 실패하기 때문이에요.
- 쓰던 열은 한 번에 이름을 바꾸거나 지우지 않아요. 새 버전이 켜지지 않으면 이전 버전으로 돌아가지만 DB는 돌아가지 않아서, 이전 버전까지 켜지지 않을 수 있어요. 새 열을 더해 자료를 옮기고, 예전 열은 비워 둘 수 있게(NULL 허용)만 바꿔 둔 뒤 다음 배포에서 지워요. 예전 열을 비울 수 없는 채로 두면 새 버전의 저장이 실패해요. 어떤 데이터가 영향을 받는지 PR에 적어요. 이미 올린 SQL 파일은 고치지 말고 새 번호로 더해요. 자세한 내용은 [운영 MySQL 스키마 변경](deploy/README.md)에 있어요.
- **표를 바꿨다고 아래의 ‘DB 새로 만들기’를 누르지 않아요.** 합치기만 하면 SQL 파일이 적용돼요. 새로 만들면 모든 회원과 일정이 지워져요.

**기간 일정 기능을 올릴 때는 아래의 ‘DB 새로 만들기’를 선택하지 마세요.** 종료 날짜를 담는 빈 열 하나와, 기간 일정을 찾는 데 쓰는 색인을 추가해요. 기존 계정과 일정은 그대로 두며, 예전 일정을 날짜별로 복사하거나 종료 날짜를 채울 필요도 없어요. [운영 설정 근거와 롤백 주의점](docs/schedule-date-ranges.md)을 참고하세요.

### DB 새로 만들기

**처음 설치하거나 공부할 때는 선택하지 마세요. 운영 사이트의 계정과 일정이 모두 지워져요.** 내 PC에 연습용 DB를 만드는 과정은 [3번](#3-db-만들기)이에요. 아래 내용은 팀과 데이터 삭제를 결정하고 복구 방법을 확인한 담당자를 위한 절차예요.

1. 모든 데이터를 지우기로 팀이 정했는지 다시 확인해요.
2. 저장소의 `Actions` 탭 왼쪽 목록에서 `테스트·빌드·사이트 반영`을 눌러요.
3. 오른쪽의 `Run workflow`를 누르고, `DB 새로 만들기`에 체크한 뒤 초록색 `Run workflow`를 눌러요.
4. 5~8분 뒤 `3. 사이트 확인`이 초록이 되면 끝이에요. 사이트에서 가입부터 다시 해요.

누르면 이렇게 돼요.

- 가입한 계정, 일정, 라벨, 팀이 **모두 지워져요.** 처음부터 들어 있는 기본 내용(상황별 라벨, 룰렛 목록, 면접 질문)은 서버가 다시 넣어요.
- 지우기 전에 서버가 앱을 멈추고 DB를 백업해요. 새 버전이 켜지지 않으면 이전 버전과 **이전 데이터**로 스스로 되돌려요. 백업하지 못하면 지우지 않아요.
- 평소처럼 올린 것(PR 합치기, 직접 올리기)은 DB를 지우지 않아요. 이 체크 칸으로 실행했을 때만 지워요.
- 발표나 시연 직전에는 누르지 않아요. 누르기 전에 단톡에 한 줄 남기면 다른 사람이 넣어 둔 것을 미리 챙길 수 있어요.

결과가 평소와 다를 때는 이렇게 읽어요.

| 보이는 것 | 뜻 |
| --- | --- |
| `3. 사이트 확인`이 빨간색 | 그 화면에 까닭이 한 줄로 나와요. |
| "사이트를 멈춰 두었습니다" | 서버가 스스로 되돌리지 못한 거예요. 그 화면 주소를 서버 관리자에게 보내요. |
| "아무것도 바꾸지 않았습니다" | 서버가 지우기 전에 멈춘 거예요(앱을 멈추지 못함, DB에 물어보지 못함, 백업하지 못함 등). 실패 이유와 현재 서비스 상태를 확인한 뒤 재실행 여부를 정해요. |
| 회색(Cancelled) | 실행이 중단됐어요. 뒤에 새 커밋이 올라와 앞 실행을 취소한 경우라면 최신 실행에서 결과를 확인해요. |

### AI 도구로 작업할 때

AI 도구에게 이 두 가지를 같이 시켜요.

- 화면이나 서버의 문구를 바꾸면 `src/test`와 `frontend/tests`에서 그 문장을 확인하는 테스트를 찾고, 의도한 변경인지 확인한 뒤 검사하기. 실패한 테스트를 없애거나 검사 조건을 줄이지 않기.
- 엔티티(`@Entity`)에 있던 필드의 이름이나 종류를 바꾸거나, 필드를 지우거나, 중복 금지 약속(유일 키)을 바꾸는 변경이면 PR에 기존 데이터 영향, 데이터를 유지하는 방법, 실패했을 때 되돌리는 방법을 적기. 실습 중에 운영 DB를 초기화하지 않기.

</details>

<details>
<summary><strong>선택 기능 설정과 배포 파일 만들기</strong></summary>

## 설정의 "일본어 단어 학습" 링크

이 링크는 주소를 넣었을 때만 보여요. `frontend` 폴더에 `.env.local` 파일을 만들어 `VITE_VOCA_URL=https://단어-사이트-주소` 한 줄을 적고 `npm run dev`를 다시 켜요. 이 파일은 깃허브에 올라가지 않아요. 사이트에 넣는 법은 설명 문서 11번에 있어요.

## 사이트에 올릴 묶음 파일 직접 만들기

평소에는 `main`에 올리면 깃허브가 대신 만들어요. 손으로 만들어야 할 때만 봐요.

Windows (PowerShell):

```powershell
.\gradlew.bat bootJar
```

Mac (터미널):

```bash
./gradlew bootJar
```

화면(React)을 빌드해서 jar 안에 같이 넣어요. 결과는 `build/libs/smart-planner.jar` 하나이고, 이 파일만 켜도 `/`에서 화면이, `/api`에서 서버가 답해요. 처음에는 `frontend`에서 `npm ci`를 하므로 Node.js가 있어야 해요. Windows에서는 `npm run dev`를 끄고 실행해요. 켜 둔 채로 하면 설치 중인 파일이 잠겨서 실패할 수 있어요. 테스트와 IntelliJ 실행은 npm을 돌리지 않아요.

사이트를 돌리는 서버는 플래너 전용 AWS Lightsail 서버예요. 서버를 처음부터 세우는 순서와 운영 명령은 [docs/deploy.md](docs/deploy.md)에, 서버에 놓는 파일은 [deploy](deploy/) 폴더에 있어요. 왜 그렇게 했는지는 설명 문서 07번에 있어요.

## 달력 개선 및 작업 기록

- [12월 11~12일 달력 작업과 검증 기록](docs/worklog/2026-12-11-calendar.md)
- [검토자가 직접 확인할 기능·데이터 보호 체크리스트](docs/calendar-review-guide.md)

</details>

<details>
<summary><strong>여러 날 일정 · 공휴일 · 로그인과 계정 연결</strong></summary>

## 여러 날에 걸친 일정 넣기

예를 들어 **12월 11일~13일 여행**은 하루씩 세 번 넣지 않아도 돼요. 내 캘린더에서 일정을 추가하고, 제목을 ‘여행’, 시작 날짜를 **12/11**, 종료 날짜를 **12/13**으로 고른 뒤 **하루 종일**로 저장하세요. 11일, 12일, 13일 모두에 같은 여행이 보여요. 하루짜리 일정이라면 종료 날짜를 따로 고를 필요가 없어요.

- **시간을 정한 일정**은 실제로 시간이 걸치는 날에만 보여요. 12/11 밤 10시에 시작해서 12/13 **오전 0시**에 끝나면 11일과 12일에만, 13일 **오전 7시**에 끝나면 13일에도 보여요.
- 기간은 시작일과 종료일을 포함해 최대 **366일**이에요. 여러 날에 보여도 일정은 하나예요. 제목이나 기간을 고치면 전체 일정에 적용되고, 지우면 모든 날짜에서 사라져요. 알림은 매일 울리는 것이 아니라 **원본의 시작 시각**을 기준으로 해요. 기본 알림을 고른 뒤, `일정 도구 → 추가 알림`에서 다른 시점도 선택할 수 있어요.

## 나라별 공휴일(빨간 날짜)

토요일과 일요일은 빨간 글씨예요. **공휴일 표시**를 켜면 평일 공휴일과 대체공휴일도 빨갛게 표시돼요. 이 옵션을 꺼도 주말 색은 남고, 내 일정이나 팀원이 지정한 라벨 색은 바뀌지 않아요.

어느 나라의 공휴일을 표시할지는 **설정**에서 골라요. **한국(KR), 일본(JP), 미국(US)** 중에서 고를 수 있고 처음에는 한국이에요. 화면은 고른 나라를 `GET /api/holidays?country=KR&fromYear=2025&toYear=2027` 처럼 보내고, 이때 서버는 접속 위치를 확인하지 않아요.

`country` 가 없거나 지원하지 않는 값이면 서버가 접속한 IP 를 무료 위치 서비스(ipwho.is)에 물어 나라를 정해요. 이때 접속 IP 가 ipwho.is 로 전송돼요. 서버는 IP 를 DB 에 저장하지 않고, 로그인한 회원의 응답에만 담아 돌려줘요. 같은 IP 는 24시간 동안 기억해서 외부에 다시 묻지 않아요. 나라를 모르거나 지원하지 않는 나라(예: GB)이면 한국을 기본으로 써요.

- **한국:** 2024~2027년의 음력 명절·대체공휴일·선거일·임시공휴일을 반영했어요. 그 밖의 연도에는 주말과 지원되는 양력 고정일만 표시하므로 음력 명절·대체·임시공휴일은 빠질 수 있어요. 임시공휴일이 새로 지정되면 날짜 자료도 갱신해야 해요.
- **일본:** 성인식·바다의 날처럼 몇 번째 월요일인 공휴일, 춘분·추분, 일요일과 겹친 공휴일의 대체휴일(振替休日), 공휴일 사이에 낀 국민의 휴일(国民の休日)을 계산해요.
- **미국:** 연방 공휴일과, 토·일요일과 겹칠 때 앞뒤 평일로 옮긴 observed 날을 함께 표시해요. 주마다 다른 공휴일과 취임식 날은 넣지 않았어요.

IP 위치 조회를 끄거나 기본 나라를 바꾸려면 `src/main/resources/application.properties` 의 `planner.geo.enabled`, `planner.geo.default-country` 를 고쳐요. 사내망·개발 PC처럼 사설 IP 에서는 외부로 나가지 않고 기본 나라를 써요.

## 로그인 방법

이메일 가입·로그인은 Google 설정 없이도 쓸 수 있어요. 로그인 화면 아래쪽에는 카카오·네이버·Google 로그인 버튼이 있어요. 관리자가 설정한 버튼만 보이고, 카카오와 네이버 버튼은 https://pentask.duckdns.org 에서만 보여요. Google 버튼을 누르면 Google 계정을 선택할 수 있어요.

- **카카오·네이버로 처음 로그인할 때:** 이메일 인증을 한 번 해요. 펜타스크에 가입한 이메일을 입력하면 기존 계정에 연결되고, 가입한 적 없는 이메일이면 새 계정이 생겨요. 새 계정의 이름은 ‘플래너 회원 1234’처럼 임시로 정해지니 **설정 → 계정 및 달력 설정**에서 바꿔 주세요. 연결 해제도 같은 화면의 **연결된 간편 로그인**에서 할 수 있어요.
- **기존 회원:** Google에서 확인한 이메일이 기존 계정과 같으면 처음 연결할 때 **기존 플래너 비밀번호**를 한 번 입력하세요. 확인되면 바로 연결과 로그인이 끝나고 기존 일정과 팀을 그대로 쓸 수 있어요. 평소처럼 로그인한 뒤 계정 설정에서 직접 연결해도 돼요.
- **이미 연결된 계정:** 기존 연결은 그대로 유지돼요. 서로 다른 이메일로 따로 가입한 계정은 자동으로 합치지 않아요.
- **네이버 등 다른 이메일로 가입했다면:** 기존 회원으로 로그인한 뒤 **설정 → 계정 및 달력 설정 → Google 계정 연결하기**에서 아직 펜타스크에 가입하지 않은 Google 계정을 선택하세요. 기존 **펜타스크 비밀번호**를 확인하면 연결돼요. 로그인 화면에서 먼저 Google을 선택했다면 **기존 아이디에 Google 연결**에서 가입 이메일과 펜타스크 비밀번호를 입력해도 돼요. 네이버나 Google의 비밀번호는 입력하지 마세요. 기존 가입 주소·일정·팀은 바뀌지 않으며 다음부터 Google로 바로 로그인할 수 있어요.
- **새 회원:** 가입한 적 없는 이메일을 고르면 아직 가입되지 않아요. 표시된 이메일을 확인하고 **새 계정 만들기**를 선택해야 별도 계정이 생겨요. Google 비밀번호는 플래너에 입력하지 않아요.
- **일정이 보이지 않을 때:** 프로필이나 첫 설문에서 **기존 일정이 안 보이나요?**를 열면 현재 로그인 이메일·전체 개인 일정 수(휴지통 제외)·Google 연결 상태를 볼 수 있어요. 같은 계정이라면 내 달력에서 월과 라벨도 확인하세요.
- **이미 다른 주소로 Google 가입을 마쳤다면:** 모든 탭의 작업을 저장한 뒤 **설정 → 계정 및 달력 설정 → Google 계정 연결 → 다른 아이디와 연동하기**를 선택하세요. Google 로그인 직후 첫 설문이나 **기존 일정이 안 보이나요?**에서도 시작할 수 있어요. 가입에 쓴 본인 Google 계정을 다시 확인하고, 기존 펜타스크 이메일과 비밀번호를 입력한 뒤 **연동하고 기존 일정 열기**를 누르면 원래 계정으로 이동해요. 다음 Google 로그인에서는 **기존 아이디로 로그인** 또는 **Google 가입 계정으로 로그인**을 선택해요. 두 계정의 일정과 팀은 합쳐지지 않아요.
- **연동 해제:** 같은 메뉴에서 연동된 이메일을 확인하고 **연동 해제 → 연동 해제 확인**을 선택하세요. 기존 이메일 계정은 모든 기기에서 로그아웃돼요. 두 계정의 자료와 원래 로그인 방법은 그대로 남아요.
- **공용 기기:** Google로 로그인해도 아래의 **이 기기에서 로그인 유지** 선택이 적용돼요. 플래너 로그아웃과 Google 계정 로그아웃은 별개예요.

Google 로그인은 본인 확인에 사용합니다. Google 캘린더에서 일정을 가져올 때는 별도로 권한을 요청합니다. Gmail·Drive 접근 권한은 요청하지 않아요. 운영자는 [Google 로그인 설정 및 확인](docs/google-login.md)을 참고하세요.

## 로그인 유지

개인 기기에서는 로그인할 때 **이 기기에서 로그인 유지**를 켜 두세요(처음에는 꺼져 있어요). 같은 브라우저로 다시 열면 30분이 지나거나 서버가 재시작돼도 비밀번호를 다시 입력하지 않아도 돼요. 계속 사용하는 개인 기기에는 별도의 30분·90일 자동 로그아웃이 없어요. 기기 인증은 최대 400일이며 실제 사용 시 갱신돼요. 장기간 쓰지 않아 인증이 만료되거나, 브라우저가 쿠키를 지우거나, 직접 로그아웃하면 다시 로그인해야 해요. 비밀번호를 바꾸면 기존에 로그인을 유지하던 기기에서도 새 비밀번호로 다시 로그인해야 해요.

공용 PC에서는 이 옵션을 끄고, 사용이 끝나면 **로그아웃**하세요. 옵션을 꺼도 화면을 조작하는 동안에는 로그인 시간을 갱신하지만, 30분간 사용하지 않으면 다시 로그인해야 해요. 업데이트 전에 이미 열려 있던 계정에는 장기 로그인이 자동으로 추가되지 않아요. 적용하려면 새 로그인 화면에서 한 번 로그인하세요.

</details>

<details>
<summary><strong>처음 코드를 읽는 팀원을 위한 연습</strong></summary>

## 오늘 처음이라면

**첫 목표는 ‘제목을 공백으로 두면 왜 저장할 수 없을까?’를 내 말로 설명하는 거예요.** 전부 설치하기 전에 원하는 줄에서 시작하세요. 실제 화면에는 `pentask`라는 이름이 보여요.

| 지금 할 일 | 필요한 것 | 따라갈 곳 |
| --- | --- | --- |
| 한 줄씩 실행해 보기 | 브라우저 | [자바 체험 학습](https://pentask.duckdns.org/java-practice.html)을 로그인 없이 열고 ‘공백 3칸’에서 **다음 줄** 누르기 |
| 버튼 눌러 보기 | 브라우저 | [플래너](https://pentask.duckdns.org)에서 로그인하고 **새 일정** 열기. 제목에 공백만 넣었다가 ‘치과 예약’으로 바꿀 때 창 아래 **일정 추가** 버튼이 켜지는지 보기 |
| 자바 한 파일 실행하기 | JDK 17 | [IntelliJ를 처음 여는 단계부터](docs/team/practice/README.md) · [연습 1 완성본](docs/team/practice/answers/Answer1TitleCheck.java) |
| 기호부터 읽기 | 설치 없이 가능 | [자바 첫 수업](docs/java-first.md)에서 점·괄호·세미콜론, 변수와 메서드를 한 줄씩 읽기 |
| 창을 띄우는 파일 찾기 | 코드만 열어도 돼요 | [화면별 길잡이](frontend/README.md) · [버튼에서 서버까지](docs/explain/01-request-flow.md) |
| 내 PC에서 전체 사이트 켜기 | 아래 프로그램 4개와 JDK 17 | [설치와 실행](#내-컴퓨터에서-켜기) · [막혔을 때 찾아보는 팀원 안내서](docs/beginner-guide.md) |
| 고친 내용 확인하기 | 바꾼 부분에 따라 달라요 | [테스트 방법](#테스트-돌려-보기) · [팀에 공유하기](#고친-것-올리기) |

처음 가입하면 이메일로 로그인한 뒤 상황 하나와 ‘혼자 쓰기’를 고르고 **시작하기**를 눌러요. 버튼 변화만 볼 때는 저장하지 않고 창을 닫아도 돼요.

### 코드에서 길을 잃었을 때

1. IntelliJ에서 Shift를 두 번 누르고 [EventModal.tsx](frontend/src/ui/components/EventModal.tsx)를 찾아요. Ctrl+F(맥은 ⌘F)로 `!title.trim()`을 검색해요. 공백만 넣으면 이 조건 때문에 버튼이 꺼져요. 아직 서버에 요청이 가지 않아요. [CalendarController.java](src/main/java/com/planner/calendar/CalendarController.java)에서 `일정 제목을 입력해 주세요`도 찾아보세요. 다른 방식으로 빈 제목이 서버까지 왔을 때를 대비한 두 번째 검사예요.
2. [버튼에서 서버까지](docs/explain/01-request-flow.md)에서 일정 제목이 어떤 파일을 거쳐 저장되는지 따라가요. 파일 이름이 낯설면 [코드 읽는 법](docs/beginner-guide.md#9-코드-읽는-법)을 참고하세요.
3. [기능별 설명 11편](#설명-문서)에서 궁금한 화면을 골라요. 관련 테스트에서 어떤 값을 넣고 어떤 결과를 기대하는지도 살펴보세요.

> 공용 PC에서는 **이 기기에서 로그인 유지**를 끄고 사용 후 로그아웃하세요. 일정은 계정에 저장돼요. 초대로 들어온 팀원은 서로의 공개 일정을 볼 수 있어요. ‘나만 보기’ 일정은 팀 달력에 보이지 않고, 일정 메모는 공개를 선택한 경우에만 공유해요.
>
> **서버에 저장된 할 일과 목록**은 두 주소에서 함께 볼 수 있어요. **고정 메모와 일부 보기 설정**은 브라우저가 주소마다 따로 보관해요. 기존 주소에서 필요한 메모를 복사하고 새 주소에 할 일이 모두 보이는지 확인하세요. 사이트 데이터를 지우면 브라우저에만 남은 자료는 복구할 수 없어요. [저장 방식과 공용 PC 주의 사항](frontend/README.md#이-기기의-개인-자료)을 확인하세요.

## 나는 어디까지 하면 되나요

하려는 일에 따라 준비할 것이 달라요.

| 하려는 일 | 설치할 것 | 볼 곳 |
| --- | --- | --- |
| 사이트를 써 보기만 해요 | 없음 | 위의 사이트 주소로 들어가서 가입하면 돼요 |
| 시안, 문구 표, 써 본 후기 같은 파일을 올려요 | 없음 | [파일만 올리기](#파일만-올리기) |
| 코드를 고치거나 내 컴퓨터에서 켜 봐요 | 프로그램 4개 | [내 컴퓨터에서 켜기](#내-컴퓨터에서-켜기) |

</details>

<details>
<summary><strong>전체 기능 목록과 주제별 설명 문서 11편</strong></summary>

## 지금 되는 기능

- 회원가입과 로그인(이메일, 카카오, 네이버, Google)
- 처음 한 번 하는 설문(상황, 혼자 쓰기와 팀으로 쓰기)과 상황별 기본 라벨
- 내 캘린더: 날짜마다 라벨 하나, 하루 또는 여러 날에 걸친 종일·시간 일정 넣기와 고치기
- 달력 보기: 월간·주간·3일·2일·일간·스케줄(일정 목록) 보기, 일정과 할 일 검색, 하루 일정이 얼마나 찼는지 보여 주는 막대, 고정 메모
- 팀: 초대 코드로 만들기, 들어가기, 나가기, 팀 캘린더, 일정마다 "나만 보기", 할 일 목록과 목표를 팀원에게 공유 켜기·끄기, 팀 고정 메모, 팀원과 함께 비는 시간 찾기(팀은 10개까지, 한 팀에 12명까지)
- 일정·할 일 마감 알림: 오른쪽 위 종 버튼, 켜 두면 이메일도
- 할 일: 목록·중요 보기, 마감 D-Day 그라데이션 배지, 마감이 지나거나 다 한 일은 보관함으로 이동(복원 가능), D-Day 숨기기
- 이끼풀: 라벨이 붙은 일정을 완료해 하루 활동 목표를 맞추면 새싹이 모여 아이·학생·성인 단계로 자람, 색과 꽃 바꾸기
- 상점과 진열장: 활동 균형을 꾸준히 지켜 받은 이슬로 안경·장식·받침·화분 사기(꾸민 것은 매월 1일에 초기화), 달마다 키운 이끼풀의 마지막 모습 모아 보기
- Google 캘린더 가져오기: 내 기본 캘린더를 읽어 고른 일정만 "나만 보기"로 복사, Google 원본은 그대로
- 설정: 닉네임, 비밀번호, 상황, 라벨의 이름·색·순서 바꾸기와 만들기·지우기, 이메일 알림 켜기
- 화면 바꾸기: 다크 모드, 한국어·영어·일본어, 달력 배경 이미지, 표시 시간대 5곳(서울·도쿄·뉴욕·로스앤젤레스·런던)
- 회원 탈퇴: 설정에서 본인 확인 후 신청, 15일 안에 다시 로그인해 복구를 선택하면 개인 자료 복원
- [추천 룰렛](docs/explain/09-recommend.md): ‘인기 메뉴’(기본 10종)와 기존 맞춤 목록에서 항목 편집, 12시 방향 포인터는 고정하고 룰렛 칸을 돌려 하나 뽑기
- 회복 미션: 룰렛을 두 번 돌려 나온 쉬는 활동 중 하나를 골라 할 일에 추가
- 면접 연습: 상황별 기본 질문, 시간 재며 연습하고 횟수 남기기, 답 적어 두기
- 목표: 날짜까지 D-day, 다 했음 체크
- 단어 학습 사이트로 가는 링크(주소를 넣었을 때만)

로그인 후 달력과 기능 선택은 `PlannerApp.tsx`에서 관리해요. 작은 화면에서는 접힌 메뉴도 열어 보세요. 일정 도구로 반복·추가 알림·팀 약속·휴지통·일정 파일 기능을 쓸 수 있어요. 일정 하나의 색과 날짜 전체 라벨은 별개예요. [실습 전 확인할 사항](docs/calendar-review-guide.md)도 참고하세요.

서버는 Spring Boot, 화면은 React(Vite), DB는 MySQL이에요.

## 설명 문서

각 글 앞에 현재 화면에서 찾아볼 파일과 검색어, 정상 동작과 실패 예시를 적었어요. 뒤쪽의 옛 구현 기록은 과거에 왜 바꿨는지 궁금할 때만 펼쳐 보세요.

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

</details>

[기존 서비스 주소](https://smart-planner.duckdns.org) · [개인정보 처리 안내](https://pentask.duckdns.org/privacy.html) · [이용약관](https://pentask.duckdns.org/terms.html)
