# frontend

브라우저에 보이는 화면의 코드가 들어 있는 폴더예요. React와 TypeScript로 쓰고, Vite라는 도구로 켜요.

처음 켜는 순서는 저장소 첫 화면의 [README](../README.md)에 있어요. 여기에는 이 폴더에서 쓰는 명령만 모아 뒀어요.

## 자바 체험 학습을 열려면

로그인 화면 또는 달력 메뉴의 **자바 체험 학습**을 누르세요. [실습 주소](https://pentask.duckdns.org/java-practice.html)로 바로 가도 돼요. 개발 중에는 `npm run dev`가 알려 준 주소 뒤에 `/java-practice.html`을 붙여요.

이 페이지는 브라우저 안에서만 동작해요. [HTML](public/java-practice.html)에서 줄 번호를, [CSS](public/java-practice.css)에서 현재 줄의 색을, [자바스크립트](public/java-practice.js)에서 `prepare`와 `show`를 찾아보세요. `prepare`는 선택한 값이 지나갈 줄을 정하고 `show`는 그중 한 단계만 보여 줘요. [실제 자바 완성본](../docs/team/practice/answers/Answer1TitleCheck.java)도 함께 비교해 보세요.

## 처음 화면이 뜨는 순서

1. [index.html](index.html)의 `<div id="root">`는 처음엔 비어 있어요. [main.tsx](src/main.tsx)의 `createRoot`가 바로 그 자리를 찾아요.
2. [App.tsx](src/App.tsx)는 `GET /api/auth/me`를 요청해요. 기다릴 때는 확인 중, 로그인 전에는 로그인 창, 첫 로그인 후에는 설문, 설문까지 마친 회원에게는 달력을 보여 줘요. 이때 `401`은 아직 로그인하지 않은 방문자에게도 올 수 있어요.
3. [PlannerApp.tsx](src/PlannerApp.tsx)가 이번 달 일정을 읽고 날짜를 클릭하거나 창을 열었을 때 필요한 부품을 골라요. 이런 화면 조각을 React **컴포넌트**라고 해요.

### 첫날은 로그인 화면 한 줄부터

내 컴퓨터에서 서버와 화면을 켜고 `npm run dev`를 실행한 터미널의 `Local` 주소를 열어요. 달력이 바로 보이면 시크릿 창에서 같은 주소를 열거나 로그아웃해요. 로그인 창이 보이면 [LoginForm.tsx](src/LoginForm.tsx)의 `<h1>pentask</h1>`를 검색해요. 연습용 복사본에서 가운데 글자만 바꾸고 저장하면 Vite를 켜 둔 브라우저에서 로그인 화면의 제목이 달라져요. 브라우저 탭의 글자는 `index.html`에 있어서 같이 바뀌지 않아요. 결과를 확인한 뒤 방금 바꾼 글자만 되돌려요.

```tsx
const [email, setEmail] = useState('')
```

`email`은 현재 입력값, `setEmail`은 값을 바꿔 달라고 요청하는 함수예요. `''`는 시작할 때 빈칸이라는 뜻이에요. 아래 `onChange`에서 `setEmail`을 찾아보세요. 입력할 때마다 새 값으로 다시 그려요. **상태(state)**는 다음에 그릴 때도 기억할 값이에요. 로그인 버튼을 눌러 제출하는 동작은 `submit`에 따로 있어요.

| 자주 보이는 모양 | 여기서는 이렇게 읽어요 |
| --- | --- |
| `import … from './api'` | 같은 폴더의 [api.ts](src/api.ts)에서 필요한 도구를 가져와요. `export`는 다른 파일에서 가져갈 수 있게 해요. |
| `<LoginForm onLoggedIn={…} />` | 부모가 자식에게 로그인 성공 후 실행할 함수를 건네요. 이렇게 넘기는 입력을 props라고 해요. |
| `useEffect(…)` | 화면을 반영한 뒤 외부와 연결할 때 써요. 예를 들어 서버 조회나 탭 활동 감시예요. 돌려주는 정리 함수는 이전 감시 등을 해제해요. |
| `useRef(…)`, `.current` | 화면을 다시 그려도 남겨 둘 값을 보관해요. 변경해도 그 자체로는 다시 그리지 않아요. |
| `async`, `await` | 결과를 나중에 받는 함수와 그 안에서 결과를 기다리는 표시예요. 다른 탭에서 계정이 바뀌는 등 기다리는 동안에도 일이 생겨요. |
| `type`, `?`, `null` | [types.ts](src/types.ts)에서 자료 모양을 설명해요. `memo?`는 메모 칸 자체가 빠져도 된다는 뜻이에요. `null`은 그 칸의 값이 비었다는 뜻이에요. |
| `className` | 꾸미는 규칙을 찾을 이름이에요. [index.css](src/index.css)는 공통 글꼴·색과 Tailwind 설정, [App.css](src/App.css)는 로그인과 여러 기능 패널 모양을 정해요. |

## 화면별로 파일 찾기

한 행을 골라 왼쪽부터 차례로 열어 보세요. 줄 번호가 달라져도 Ctrl+F(맥은 ⌘F)로 함수 이름이나 주소를 찾으면 돼요.

| 화면에서 해 볼 일 | 처음 열 파일 | 다음으로 찾아볼 곳 |
| --- | --- | --- |
| 가입과 로그인 | [SignupForm](src/SignupForm.tsx) · [LoginForm](src/LoginForm.tsx) | [api.ts](src/api.ts)에서 `function login` → [로그인 수업](../docs/explain/02-auth.md) |
| Google 사용 가능 여부 | [GoogleAuth](src/GoogleAuth.tsx) | [버튼과 안내](src/GoogleLoginEntry.tsx) · [Google 도구 로드](src/googleIdentity.ts). 서버가 꺼 둔 경우와 조회 실패를 비교해요. |
| 처음 상황 선택 | [SurveyForm](src/SurveyForm.tsx) | [설문 수업](../docs/explain/03-survey-labels.md)에서 `STUDENT`가 어디에 쓰이는지 봐요. |
| 날짜 이동, 메뉴와 보기 전환 | [TopBar](src/ui/components/TopBar.tsx) · [SidebarContent](src/ui/components/SidebarContent.tsx) | [PlannerApp](src/PlannerApp.tsx)의 `selectedDate`와 `viewMode`를 찾아요. |
| 한 일정을 다른 형태로 보기 | [월간](src/ui/components/MonthView.tsx) · [주간](src/ui/components/WeekTimeGrid.tsx) · [모바일 하루](src/ui/components/MobileDayView.tsx) | [eventDay.ts](src/ui/utils/eventDay.ts)에서 자정에 끝나는 날을 확인해요. |
| 새 일정 저장과 상세 보기 | [EventModal](src/ui/components/EventModal.tsx) · [InspectorDrawer](src/ui/components/InspectorDrawer.tsx) | [버튼에서 자바까지](../docs/explain/01-request-flow.md)에서 `handleSaveEvent`를 따라가요. |
| 검색, 반복, 휴지통, 팀 약속, 파일 | [SearchModal](src/ui/components/SearchModal.tsx) · [CalendarTools](src/review/CalendarTools.tsx) | [기능별 요청 경로](../docs/explain/04-calendar-team.md)에서 궁금한 도구를 골라요. |
| 팀에 가입하고 공유 범위 확인 | [TeamPage](src/TeamPage.tsx) | [/api/teams를 받는 코드](../src/main/java/com/planner/team/TeamController.java)와 [팀 약속 패널](src/review/TeamToolsPanel.tsx)을 비교해요. |
| 할 일 추가와 완료 체크 | [TaskModal](src/ui/components/TaskModal.tsx) · [TasksView](src/ui/components/TasksView.tsx) | `handleSaveTask`가 바꾼 값을 [plannerStorage.ts](src/plannerStorage.ts)의 `save`까지 따라가요. |
| 프로필과 하루 기준량 | [ProfileModal](src/ui/components/ProfileModal.tsx) · [하단 표시](src/ui/components/BottomCapacityDock.tsx) | [calendarUtils](src/ui/utils/calendarUtils.ts)의 계산과 화면에 표시한 결과를 비교해요. |
| 알림과 읽음 표시 | [NotificationBell](src/NotificationBell.tsx) · [추가 알림](src/review/RemindersPanel.tsx) | [알림 수업](../docs/explain/05-notifications.md)에서 1시간 전과 10분 전을 비교해요. |
| 설정, 언어, 비밀번호, 라벨 | [SettingsPage](src/SettingsPage.tsx) · [CalendarPreferences](src/CalendarPreferences.tsx) · [settingsI18n](src/settingsI18n.ts) · [LabelSettings](src/LabelSettings.tsx) | [설정 수업](../docs/explain/06-settings.md)에서 닉네임 변경을 따라가고, 언어·달력·알림 선택은 [settingsPreferences.ts](src/settingsPreferences.ts)에서 봐요. |
| 추천 룰렛 | [RecommendPage](src/RecommendPage.tsx) · [roulette.ts](src/roulette.ts) | [추천 수업](../docs/explain/09-recommend.md)에서 추첨과 달력 저장을 구분해요. |
| 면접 답과 연습 시간 | [InterviewPage](src/InterviewPage.tsx) · [InterviewPractice](src/InterviewPractice.tsx) | [면접 수업](../docs/explain/10-interview.md)에서 초안과 저장본을 비교해요. |
| 목표와 단어 학습 | [GoalsPage](src/GoalsPage.tsx) · [links.ts](src/links.ts) | [목표 수업](../docs/explain/11-goals.md)에서 오늘과 목표일 차이를 봐요. |

### 새로고침해도 남아 있다면 모두 서버에 저장된 걸까요?

- **일정과 일정에 저장한 메모**는 서버가 관리해요. `/api/schedules/range`로 저장한 뒤 `/api/calendar`로 다시 받아요.
- **할 일과 목록**은 [useLocalTasks.ts](src/useLocalTasks.ts)에서 `/api/tasks`로 서버와 동기화해요. 브라우저의 `localStorage`에는 할 일·목록의 사본과 **고정 메모**를 계정별로 암호화해서 보관해요. 팀에 가입해도 팀 달력에 올라가지 않아요.
- **면접 답 초안**은 [drafts.ts](src/drafts.ts)에서 탭과 회원별로 구분해요. 저장 완료와 로그아웃 시 처리도 함께 보세요.
- **언어·달력·알림·접근성 선택**은 [settingsPreferences.ts](src/settingsPreferences.ts)가 이 브라우저에 보관해요. 고른 언어의 단어와 국기는 [settingsI18n.ts](src/settingsI18n.ts)가 골라요.
- **시안의 레이어·산책 예시와 할 일**은 [seedEvents](src/ui/data/seedEvents.ts)와 [seedTasks](src/ui/data/seedTasks.ts)에서 볼 수 있어요. 실제로 저장한 일정을 찾을 땐 [serverEvents](src/ui/data/serverEvents.ts)와 조회 응답을 먼저 확인해요.

### 이 기기의 개인 자료

같은 브라우저에서도 `pentask.duckdns.org`와 `smart-planner.duckdns.org`의 저장 공간은 달라요. 고정 메모나 아직 서버에 올라가지 않은 할 일은 작성한 주소에서 확인하세요.

같은 주소에서 지우가 고정 메모를 쓰고 로그아웃한 다음, 민수가 자기 계정으로 로그인한다고 해 볼게요.

1. [PlannerApp](src/PlannerApp.tsx)이 `GET /api/auth/local-key`로 지금 로그인한 회원의 열쇠를 받아요. [서버](../src/main/java/com/planner/auth/AuthController.java)는 세션과 화면 회원 번호가 일치하는지 검사해요. DB의 `users.local_key`가 비어 있다면 첫 요청 때 채워요.
2. [plannerStorage](src/plannerStorage.ts)는 회원 번호와 그 열쇠의 지문으로 저장 위치를 구별해요. 민수가 로그인하면 민수의 자료를 열어요. 지우가 같은 브라우저에서 그 주소로 다시 로그인하면 자기 고정 메모를 볼 수 있어요.
3. 할 일과 목록, 고정 메모, 산책 추가 표시, 하루 기준량, 공휴일 표시, 밝은 화면·어두운 화면 설정은 묶어서 암호화해요. 암호화에는 브라우저의 Web Crypto 기능이 필요해요. 개발 중에는 `localhost`, 배포 환경에서는 HTTPS로 열어요.
4. 저장 공간이 부족하거나 다른 탭에서 먼저 수정했다면 경고가 떠요. 창을 닫기 전에 필요한 내용을 따로 복사하세요. 고정 메모는 입력을 잠시 멈추면 자동 저장돼요. 모두 지우면 빈 메모로 저장됩니다. 창을 닫기 전에 ‘저장됨’을 확인하세요. PC에서는 일정과 메모 사이를 끌거나 위아래 화살표로 높이를 조절할 수 있어요. 기기에는 높이 비율만 별도 저장하며 메모는 계속 암호화합니다.

**이전 버전에 쓴 글이 안 보일 때** 예전 브라우저 기록에는 작성자 표시가 없어요. 다음에 로그인한 사람에게 넘기지 않도록, 예전 할 일·목록·고정 메모·기기 전용 일정 메모를 자동으로 읽거나 서버로 보내지 않아요. 원본은 기존 브라우저에 평문으로 남아 있어요. 필요한 자료가 있다면 사이트 데이터를 지우기 전에 작성자와 보관 여부를 확인해 주세요. 서버에 저장된 일정과 메모는 계속 열 수 있어요.

**공용 PC**에서는 로그인 유지를 끄고, 사용 후 로그아웃하고 창을 닫으세요. 로그인이 유지된 화면이나 이미 열린 개발자 도구의 통신 기록까지 보호할 수는 없어요. 브라우저에만 저장한 자료는 사이트 데이터나 서버의 열쇠를 지우면 복구할 수 없어요. DB 초기화에 특히 주의하세요.

### 같은 기능처럼 보이는 파일이 두 개 있을 때

[CalendarPage](https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/CalendarPage.tsx), [ScheduleForm](https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/ScheduleForm.tsx), [MenuPage](https://github.com/strawberrysusu/smart-planner/blob/4041200ba750ead60907851ef8deb9d75a284114/frontend/src/MenuPage.tsx)는 예전 화면을 공부할 때 참고해요. 지금 첫 달력에서 새 일정을 눌렀다면 `App → PlannerApp → EventModal` 순서로 찾아야 맞아요. 공통 부품은 다른 화면에서 계속 쓸 수 있으니 파일 이름만 보고 지우지 마세요.

### Material Symbols 아이콘 추가와 폰트 재생성

`frontend`에서 `npm ci` 후 `node scripts/material-symbols.mjs`를 실행하세요. `names`는 소스에서 찾은 이름, `missing`은 배포 WOFF2에서 한 개의 아이콘 글리프로 합쳐지지 않는 이름, `unlisted`는 [보존 목록](scripts/material-symbols.txt)에 없는 이름입니다. 보존 목록에는 아직 쓰지 않는 별칭도 있습니다. `npm test`에서도 같은 검사를 실행합니다. 평소 검사에는 Python, 인터넷, Git 이력이 필요 없습니다.

검사 범위는 화면 소스·번역·상수·정적 HTML/CSS와 서버 `src/main`입니다. JSX, `icon` 속성, 객체·튜플, 조건식과 색상별 라벨 매핑을 읽습니다. 서버는 현재 라벨 색을 보내고 `calendarConfig.ts`가 아이콘을 정합니다. 임의의 서버 문자열이나 조합한 문자열을 아이콘으로 바로 쓰지 말고 가능한 이름을 명시한 매핑을 사용하세요. 새 동적 표현 방식은 `scripts/material-symbols.mjs`와 `tests/materialSymbols.test.ts`에 함께 추가하세요.

1. 새 이름을 `scripts/material-symbols.txt`에 한 줄씩 추가하세요. 기존 별칭을 지우지 마세요.
2. [고정 원본](https://github.com/strawberrysusu/smart-planner/blob/4041200ba750ead60907851ef8deb9d75a284114/frontend/public/fonts/material-symbols-outlined.woff2)이 있는 Git 이력과 Python 3.10 이상이 필요합니다. 얕은 복제라면 먼저 원본 커밋까지 이력을 가져오세요. 아래는 macOS/Linux 예시입니다.

```sh
python3 -m venv /tmp/planner-font
/tmp/planner-font/bin/python -m pip install fonttools==4.69.1 brotli==1.2.1
/tmp/planner-font/bin/python scripts/subset-material-symbols.py
node scripts/material-symbols.mjs
node --test tests/materialSymbols.test.ts
```

생성기는 원본 SHA-256을 확인한 뒤 선택한 글리프와 같은 글리프를 가리키는 별칭까지 유지합니다. 기본 출력은 `src/assets/fonts/material-symbols-outlined.woff2`입니다. 덮어쓰지 않고 비교하려면 생성 명령 끝에 `/tmp/rebuilt.woff2`를 붙이고 `cmp /tmp/rebuilt.woff2 src/assets/fonts/material-symbols-outlined.woff2`로 확인하세요.

## 이 폴더에서 쓰는 명령

터미널에서 이 폴더(`frontend`)로 들어온 뒤에 적어요. Windows와 Mac이 같아요.

| 명령 | 하는 일 | 언제 |
| --- | --- | --- |
| `npm install` | 화면에 필요한 것을 내려받아요. | 처음 한 번, 그리고 `package.json`이 바뀐 뒤 |
| `npm run dev` | 화면을 켜요. `Local` 옆 주소를 열어요. 보통 `http://localhost:5173`이고 이미 쓰이는 번호라면 5174 등으로 바뀌어요. | 화면을 볼 때마다 |
| `npm test` | 화면 테스트를 돌려요. | 고친 뒤에 확인하고 싶을 때 |
| `npm run lint` | 코드에 흔한 실수가 있는지 봐요. | 올리기 전에 |
| `npm run build` | 사이트에 올릴 화면 파일을 만들어요. | 평소에는 깃허브가 대신 해요 |

`npm run dev`는 화면만 켜요. 로그인과 저장은 서버가 맡으니까 서버(8080)도 켜져 있어야 해요. 서버가 꺼져 있으면 화면에 `서버에 연결할 수 없습니다`가 나와요.

## 폴더 안에 있는 것

| 이름 | 들어 있는 것 |
| --- | --- |
| `src` | 화면 코드. `main.tsx`부터 시작해서 여러 부품이 화면 하나를 구성해요. |
| `tests` | 화면 테스트 |
| `public` | 브라우저 탭의 작은 그림 같은 파일 |
| `index.html` | 브라우저가 가장 먼저 여는 파일 |
| `package.json` | 필요한 도구 목록과 위 명령들이 적힌 파일 |
| `vite.config.ts` | 화면이 `/api`로 보낸 요청을 서버(8080)로 넘겨 주는 설정 |
