# smart-planner

날짜마다 라벨을 채우는 개인 캘린더와, 초대 코드로 모인 팀의 캘린더를 만드는 중입니다.

지금 되는 것: 회원가입·로그인, 처음 한 번 하는 설문(상황, 혼자·팀), 상황별 기본 라벨, 내 캘린더(날짜마다 라벨 하나와 시간이 있는 일정), 팀(초대 코드로 만들기·들어가기·나가기, 팀 캘린더), 일정 알림(오른쪽 위 종 버튼, 켜 두면 이메일도), 일정 고치기, 설정(닉네임·비밀번호·상황·쓰는 방식 바꾸기, 라벨 이름·색·순서 바꾸기와 만들기·지우기, 이메일 알림 켜기). 휴대폰에서는 아래 메뉴, PC에서는 왼쪽 메뉴로 보입니다.

서버는 Spring Boot, 화면은 React(Vite), DB는 MySQL입니다.

## 필요한 것

- JDK 17
- Node.js
- MySQL 8.0 과 MySQL Workbench

## 처음 한 번만 하는 일

1. MySQL Workbench 에 root 로 접속해서 `docs/db/01_create_database.sql` 을 실행합니다. 실행하기 전에 파일 안의 `change-this-password` 를 자기가 정한 비밀번호로 바꾸고, 바꾼 채로 저장하지는 않습니다.
2. `config/secret.properties.example` 을 같은 폴더에 `secret.properties` 라는 이름으로 복사하고, 1번에서 정한 비밀번호를 적습니다. 이 파일은 깃허브에 올라가지 않습니다. 알림 메일을 보내고 싶으면 같은 파일 아래쪽의 메일 설정도 채웁니다(없어도 서버는 켜지고, 메일만 안 갑니다).
3. `frontend` 폴더에서 `npm install` 을 실행합니다.

## 켜는 법

두 개를 모두 켜야 합니다.

- 서버: IntelliJ 에서 `SmartPlannerApplication` 을 열고 main 왼쪽의 초록색 세모 버튼 (8080)
- 화면: 터미널에서 `frontend` 폴더로 들어가 `npm run dev` (5173)

그다음 브라우저에서 `http://localhost:5173` 을 엽니다.

`build.gradle` 이 바뀐 뒤에는 IntelliJ 오른쪽의 Gradle 창에서 새로고침을 한 번 누르고 서버를 다시 켭니다.

## 테스트

```
gradlew test
```

테스트는 MySQL 대신 메모리 속 DB를 쓰기 때문에 MySQL 이 꺼져 있어도 돌아갑니다.

## 설명 문서

기능을 하나 만들 때마다 어떤 파일의 어느 줄을 지나가는지 적어 둡니다.

- [01. 버튼을 누르면 서버 답이 화면에 뜨기까지](docs/explain/01-request-flow.md)
- [02. 가입하고 로그인하기](docs/explain/02-auth.md)
- [03. 설문과 상황별 기본 라벨](docs/explain/03-survey-labels.md)
- [04. 내 캘린더와 팀 캘린더](docs/explain/04-calendar-team.md)
- [05. 일정 알림 (종 버튼과 이메일)](docs/explain/05-notifications.md)
- [06. 설정과 일정 고치기](docs/explain/06-settings.md)
