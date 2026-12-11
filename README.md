# 스마트 플래너 (smart-planner)

날짜마다 라벨을 붙이는 내 캘린더와, 초대 코드로 모인 팀의 캘린더예요. 일정 알림, 추천 룰렛, 면접 연습, 목표도 들어 있어요.

지금 돌아가는 사이트: https://smart-planner.duckdns.org

이 글은 IntelliJ(인텔리제이)를 오늘 처음 켜 보는 사람도 따라 할 수 있게 썼어요. Windows와 Mac을 나란히 적었으니 자기 컴퓨터 쪽만 보면 돼요.

## 나는 어디까지 하면 되나요

하려는 일에 따라 준비할 것이 달라요.

| 하려는 일 | 설치할 것 | 볼 곳 |
| --- | --- | --- |
| 사이트를 써 보기만 해요 | 없음 | 위의 사이트 주소로 들어가서 가입하면 돼요 |
| 시안, 문구 표, 써 본 후기 같은 파일을 올려요 | 없음 | [파일만 올리기](#파일만-올리기) |
| 코드를 고치거나 내 컴퓨터에서 켜 봐요 | 프로그램 4개 | [내 컴퓨터에서 켜기](#내-컴퓨터에서-켜기) |

## 먼저 알아 둘 말

| 말 | 뜻 |
| --- | --- |
| 터미널 | 글자로 명령을 적는 창이에요. Windows의 PowerShell, Mac의 터미널, IntelliJ 아래쪽의 `Terminal`(터미널) 탭이 모두 터미널이에요. |
| 서버 | 로그인과 저장을 맡는 프로그램이에요. IntelliJ에서 켜고, 주소 끝 번호는 `8080`이에요. |
| 화면 | 브라우저에 보이는 부분이에요. 터미널에서 켜고, 주소 끝 번호는 `5173`이에요. |
| DB | 계정과 일정을 담아 두는 곳이에요. MySQL이라는 프로그램을 써요. |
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
4. `Load Gradle Project`를 물으면 눌러요. 오른쪽 아래에서 필요한 것을 내려받는데, 처음에는 몇 분 걸려요.
5. 자바를 정해요. `File > Project Structure`(파일 > 프로젝트 구조)를 열고 `SDK` 칸을 눌러요. `17`로 시작하는 것이 있으면 고르고, 없으면 `Download JDK`를 눌러 `Version`을 `17`로 맞춘 뒤 `Download`를 눌러요.

오른쪽의 `Gradle` 창(코끼리 그림)에 `smart-planner`가 보이면 다 불러온 거예요.

### 3. DB 만들기

1. MySQL Workbench를 켜요. 첫 화면의 `Local instance`로 시작하는 상자를 누르고, 1번에서 정한 `root` 비밀번호를 넣어요.
2. `File > Open SQL Script`를 누르고 `smart-planner` 폴더 안의 `docs/db/01_create_database.sql`을 열어요.
3. 열린 글에서 `change-this-password`를 찾아 내가 쓸 비밀번호로 바꿔요. 이 비밀번호는 4번에서 또 써요. `root` 비밀번호와 달라도 돼요.
4. 글 위쪽의 번개 모양 단추를 눌러요. 아래쪽 `Output`에 초록색 체크가 줄줄이 나오면 된 거예요.
5. 창을 닫을 때 저장하겠냐고 물으면 `Don't Save`를 눌러요. 비밀번호가 적힌 채로 저장되면 깃허브에 올라갈 수 있어요.

각자 컴퓨터의 DB는 서로 이어져 있지 않아요. 내 컴퓨터에서 가입한 계정과 일정은 내 컴퓨터에만 있고, 다른 팀원의 컴퓨터에서는 보이지 않아요.

### 4. 비밀번호 파일 만들기

서버가 DB에 들어갈 때 쓸 비밀번호를 적어 두는 파일이에요. 이 파일은 깃허브에 올라가지 않아요.

1. IntelliJ 왼쪽의 프로젝트 창에서 `config` 폴더를 펼쳐요.
2. `secret.properties.example`을 누르고 복사해요. Windows는 `Ctrl+C`, Mac은 `⌘C`예요.
3. `config` 폴더를 누르고 붙여 넣어요. Windows는 `Ctrl+V`, Mac은 `⌘V`예요. 이름을 묻는 칸에 `secret.properties`라고 적고 `OK`를 눌러요.
4. 새로 생긴 `secret.properties`를 열어 `write-your-own-password-here`를 3번에서 정한 비밀번호로 바꿔요.

알림 메일을 보내고 싶으면 같은 파일 아래쪽의 메일 설정도 채워요. 비워 둬도 서버는 켜지고, 메일만 가지 않아요.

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

1. IntelliJ의 `Terminal`(터미널) 탭에서 지금 있는 곳이 `frontend`인지 봐요. 줄 앞에 `smart-planner\frontend`(Mac은 `smart-planner/frontend`)가 보이면 맞아요. 아니면 `cd frontend`를 적어요.
2. 아래를 적고 Enter를 눌러요.

```
npm run dev
```

3. `Local: http://localhost:5173/`가 나오면 켜진 거예요.

**브라우저로 보기**

브라우저 주소 칸에 `http://localhost:5173`을 적어요. 탭 이름이 `스마트 플래너`이고 가운데에 로그인 상자가 보이면 성공이에요. `처음이면 회원가입`을 눌러 가입부터 해 봐요.

**끄기**

- 화면: 터미널을 누르고 `Ctrl+C`를 눌러요. Mac도 `control+C`예요.
- 서버: IntelliJ 아래쪽 `Run` 창의 빨간 네모를 눌러요.

## 자주 막히는 곳

| 보이는 것 | 까닭 | 이렇게 해요 |
| --- | --- | --- |
| IntelliJ에 Git 메뉴가 없어요. | ZIP으로 받았거나 Git이 깔려 있지 않아요. | Git을 설치하고 IntelliJ를 껐다 켜요. ZIP으로 받았다면 2번대로 다시 받아요. |
| 터미널에 `Could not read package.json`이 나와요. | `frontend` 폴더가 아닌 곳에서 `npm`을 적었어요. | `cd frontend`를 적고 다시 해요. |
| 터미널이 `npm`을 찾을 수 없다고 해요. | Node.js가 없거나, 설치한 뒤에 터미널을 새로 열지 않았어요. | Node.js를 설치하고 IntelliJ를 껐다 켜요. |
| 브라우저에 `서버에 연결할 수 없습니다`가 떠요. 터미널에는 `http proxy error`가 나와요. | 화면만 켜져 있고 서버가 꺼져 있어요. | 6번의 "서버 켜기"를 해요. |
| `localhost:8080`을 열었더니 404가 나와요. | 8080은 서버 주소라서 볼 화면이 없어요. | `http://localhost:5173`을 열어요. |
| 브라우저 탭에 Vite 그림이 보여요. | 탭의 작은 그림만 그런 거예요. 고장이 아니에요. | 그대로 쓰면 돼요. |
| 화면 가운데에 `Vite + React`와 `count is 0`이 보여요. | 우리 프로젝트가 아닌 다른 폴더를 켰어요. | 2번에서 받은 `smart-planner` 폴더를 열고 다시 켜요. |
| 서버 창에 `Access denied … (using password: NO)`가 나와요. | 비밀번호 파일이 없거나 이름이 달라요. | 4번을 다시 봐요. 파일 이름은 `secret.properties`예요. |
| 서버 창에 `Access denied … (using password: YES)`가 나와요. | 비밀번호 파일에 적은 것과 3번에서 정한 것이 달라요. | `secret.properties`의 비밀번호를 고쳐요. |
| 서버 창에 `Unknown database 'smart_planner'`가 나와요. | DB를 아직 만들지 않았어요. | 3번을 해요. |
| 서버 창에 `Communications link failure`가 나와요. | MySQL이 꺼져 있어요. | Windows는 `서비스` 앱에서 `MySQL80`을 시작해요. Mac은 `시스템 설정 > MySQL`에서 켜요. |
| 3번을 다시 했더니 `CREATE USER failed`가 나와요. | 계정이 이미 만들어져 있어요. | 넘어가도 돼요. |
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

이렇게 올리면 바로 `main`에 들어가고, 조금 뒤 사이트에 반영돼요.

합치기 전에 테스트 결과부터 보고 싶으면 가지(branch)를 만들어 올려요.

1. IntelliJ 창 위쪽이나 오른쪽 아래의 `main`을 누르고 `New Branch`를 골라 이름을 적어요.
2. 위와 같이 `Commit and Push`를 해요.
3. 깃허브의 저장소 화면에 뜨는 `Compare & pull request`를 누르고 `Create pull request`를 눌러요. 이것을 PR이라고 불러요.
4. 테스트가 초록색이 되면 `Merge pull request`를 눌러요.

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

## main에 올리면 사이트에 반영돼요

`main`에 무언가 올라오면 깃허브가 테스트하고, 묶음 파일(jar)을 만들고, 사이트를 돌리는 서버가 1분 안에 받아 가서 바꿔 끼워요. 직접 올리기, 깃허브 화면에서 올리기, PR 합치기가 모두 같아요. 보통 5~8분 뒤 사이트에서 새로 고침을 하면 보여요.

결과는 저장소의 `Actions` 탭에서 봐요.

| 표시 | 뜻 |
| --- | --- |
| `3. 사이트 확인`까지 초록 체크 | 사이트가 새 버전으로 열리고, 서버도 반영을 끝냈다고 적은 거예요. |
| 빨간 X | 올라가지 않았고 사이트는 이전 버전 그대로예요. 그 실행을 눌러 맨 아래 요약을 보면 어디서 막혔는지 한 줄로 나와요. |
| 회색(Cancelled) | 고장이 아니에요. 바로 뒤에 다른 것이 `main`에 올라와서 앞의 실행을 멈춘 것이고, 앞에 올린 것도 뒤의 실행에 같이 실려 올라가요. |

자기 실행의 초록 체크를 직접 보고 싶으면 앞 실행의 `3. 사이트 확인`이 끝난 뒤(보통 5~8분)에 합쳐요.

알아 두면 좋은 것들이에요.

- 테스트가 하나라도 실패하면 사이트로 가지 않아요. PR을 열면 테스트만 먼저 돌아서, 합치기 전에 초록인지 볼 수 있어요.
- 새 버전이 서버에서 켜지지 않으면 서버가 스스로 이전 버전으로 되돌려요. 올리기 직전에는 DB를 백업해요.
- `docs/`, `deploy/`, `.md` 파일만 바꾼 것은 사이트와 상관없어서 돌지 않아요.
- 릴리스 `live`는 서버가 jar를 받아 가는 곳이에요. 손으로 고치거나 지우는 곳이 아니에요.

### 문구를 바꿀 때

화면이나 서버의 문구를 바꿀 때는, 그 문장을 글자 그대로 확인하는 테스트가 있는지 먼저 봐요. 문구 표(`docs/team/copy`의 01~04)에서 "어디" 칸에 `테스트: 파일 이름`이 붙은 줄이 그런 문구예요. 그 테스트의 같은 문장도 함께 바꿔야 PR의 `1. 테스트`가 통과해요. 방법은 [docs/team/copy/README.md](docs/team/copy/README.md)에 있어요.

### DB의 표를 바꿀 때

- 표나 열을 **더하기만** 하는 변경은 그대로 올리면 돼요. 서버가 없는 표와 열을 스스로 더해요. 새 열은 **비워 둘 수 있게(NULL 허용)** 만들어요. 비울 수 없는 열을 더한 버전에서 이전 버전으로 되돌리면 저장이 실패하기 때문이에요.
- 표의 **구조를 바꾸는** 변경(있던 열의 이름이나 종류를 바꿈, 열을 지움, 중복 금지 약속을 풀거나 바꿈)은 올리는 것만으로는 DB에 반영되지 않아요. 합친 뒤에 아래의 "DB 새로 만들기"를 한 번 실행해요.

### DB 새로 만들기

표의 구조를 바꾼 코드를 올렸을 때 쓰는 스위치예요. 저장소에 쓸 수 있는 사람이면 누구나 직접 눌러요.

1. 구조를 바꾼 PR을 먼저 `main`에 합쳐요.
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
| "아무것도 바꾸지 않았습니다" | 서버가 지우기 전에 멈춘 거예요(앱을 멈추지 못함, DB에 물어보지 못함, 백업하지 못함 등). 사이트와 데이터는 그대로이고, 잠시 뒤 다시 실행하면 돼요. |
| 회색(Cancelled) | 스위치가 도는 5~8분 동안 다른 것이 `main`에 올라온 거예요. 다시 실행하면 돼요. |

### AI 도구로 작업할 때

AI 도구에게 이 두 가지를 같이 시켜요.

- 화면이나 서버의 문구를 바꾸면, 그 문장을 그대로 확인하는 테스트(`src/test`, `frontend/tests`)의 문장도 같이 바꾸기.
- 엔티티(`@Entity`)에 있던 필드의 이름이나 종류를 바꾸거나, 필드를 지우거나, 중복 금지 약속(유일 키)을 바꾸는 변경이면 PR 설명 맨 위에 `DB 새로 만들기 필요`라고 적고, 합친 뒤 위 순서대로 실행해야 한다고 알려 주기. 필드를 더하기만 하는 변경에는 필요 없어요.

## 팀 기능을 한 컴퓨터에서 시험하기

팀 기능은 두 계정이 있어야 시험할 수 있어요. 같은 브라우저 창의 탭들은 로그인을 같이 쓰기 때문에 한 번에 한 계정만 돼요. 탭 B에서 다른 계정으로 로그인하면 탭 A도 그 계정 화면으로 바뀌어요. 일부러 그렇게 만들었어요(설명 문서 08번).

두 계정을 동시에 쓰려면 일반 창과 시크릿 창을 하나씩 열고 각각 다른 계정으로 로그인해요. Chrome에서 시크릿 창은 Windows는 `Ctrl+Shift+N`, Mac은 `⌘⇧N`이에요.

팀원끼리 각자의 컴퓨터로는 서로의 계정이 보이지 않아요. DB가 따로라서 그래요. 팀 기능을 같이 써 보려면 사이트(`https://smart-planner.duckdns.org`)에서 해요.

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

날짜 계산, 알림 값, 서버 답 처리(`api.ts`), 추천 룰렛의 무작위 고르기와 한국 시간 계산, 면접 연습의 시계와 글자 수 계산, 목표의 D-day와 정렬, 단어 학습 주소 검사를 확인해요. Node 24에서 확인했어요. Node 20에는 TypeScript 파일을 바로 읽는 기능이 없어서 이 명령만 돌지 않아요(화면 켜기와 빌드는 돼요). `npx tsc -b`와 `npm run lint`도 통과해야 해요.

## 메뉴의 "단어 학습" 링크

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

## 지금 되는 기능

- 회원가입과 로그인
- 처음 한 번 하는 설문(상황, 혼자 쓰기와 팀으로 쓰기)과 상황별 기본 라벨
- 내 캘린더: 날짜마다 라벨 하나, 시간이 있는 일정 넣기와 고치기
- 팀: 초대 코드로 만들기, 들어가기, 나가기, 팀 캘린더, 일정마다 "나만 보기"
- 일정 알림: 오른쪽 위 종 버튼, 켜 두면 이메일도
- 설정: 닉네임, 비밀번호, 상황, 쓰는 방식 바꾸기, 라벨의 이름·색·순서 바꾸기와 만들기·지우기, 이메일 알림 켜기
- 추천: 상황별 목록에서 룰렛으로 하나 고르고 오늘 일정에 넣기, 목록 고치기
- 면접 연습: 상황별 기본 질문, 시간 재며 연습하고 횟수 남기기, 답 적어 두기
- 목표: 날짜까지 D-day, 다 했음 체크
- 단어 학습 사이트로 가는 링크(주소를 넣었을 때만)

휴대폰에서는 아래 메뉴, PC에서는 왼쪽 메뉴(내 캘린더 · 팀 · 추천 · 메뉴)로 보여요. 같은 브라우저의 다른 탭에서 계정이 바뀌면 화면이 그 계정으로 다시 맞춰지고, 여러 요청이 동시에 와도 같은 줄은 하나씩 차례로 바뀌어요. 인터넷에 올릴 준비(화면까지 든 jar 하나, 운영 설정, 로그인 시도 제한, 보안 머리글)도 되어 있어요.

서버는 Spring Boot, 화면은 React(Vite), DB는 MySQL이에요.

## 설명 문서

기능을 하나 만들 때마다 어떤 파일의 어느 줄을 지나가는지 적어 둔 글이에요. 코드가 궁금할 때 읽어요.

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
