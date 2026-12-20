# 11. 목표와 단어 학습 연결

## 목표를 체크했더니 D-3이 사라졌어요

한국 날짜로 2026년 12월 12일이라고 가정해요. 사이드바의 **목표**를 열고 **새 목표**에 ‘자바 책 1장 읽기’를 써요.
목표 날짜는 12월 15일로 고르고 **목표 만들기**를 눌러요. 오늘부터 13일, 14일, 15일까지 세 번 날짜가 바뀌면 그날이에요.
그래서 처음에는 **D-3**이 보여요. 오늘 미리 읽고 체크하면 **다 했어요**로 바뀌어요. 체크를 풀면 다시 **D-3**이에요.

### 버튼을 누르면 자바에서 무엇을 저장할까요?

파일을 열고 Windows에서는 `Ctrl+F`, Mac에서는 `⌘F`로 가운데 칸을 찾아보세요. 7번은 예시로 받은 목표 번호예요.

| 어디를 열까요? | 찾을 이름 | 어떤 값이 오갈까요? |
| --- | --- | --- |
| [목표 화면](../../frontend/src/GoalsPage.tsx) | `function create` | `title`에 ‘자바 책 1장 읽기’, `targetDate`에 `2026-12-15`를 담아요. `change`를 거쳐 `POST /api/goals`로 새 목표를 만들어 달라고 해요. |
| [자바에서 요청을 받는 곳](../../src/main/java/com/planner/goal/GoalController.java) | `validate` | 이름이 비었는지, 30자가 넘는지, 글자나 숫자가 있는지 확인해요. 날짜는 비워도 돼요. |
| [목표 규칙](../../src/main/java/com/planner/goal/GoalService.java) | `create` | `lockUser`로 같은 회원의 저장을 순서대로 처리해요. 내 목표가 20개 미만이고 같은 이름이 없어야 만들어요. |
| [목표 화면](../../frontend/src/GoalsPage.tsx) | `function change` | 성공하면 서버가 돌려준 내 목록 전체를 화면에 놓아요. 새 목표 입력 칸은 `create`가 성공을 확인하고 비워요. |
| [목표 화면](../../frontend/src/GoalsPage.tsx) | `function toggle` | `!goal.done`의 `!`는 참과 거짓을 뒤집어요. 미완료인 `false`가 `true`로 바뀌어 `PUT /api/goals/7/done`으로 가요. |
| [목표 한 건](../../src/main/java/com/planner/goal/Goal.java) | `changeDone`, `isDone` | 처음 체크하면 완료 시각을 `doneAt`에 넣어요. 풀면 ‘값이 없음’을 뜻하는 `null`로 돌려요. 목표 날짜는 그대로 둬요. |

### 12월 12일을 기준으로 날짜를 바꿔 봐요

[날짜와 순서 계산](../../frontend/src/goals.ts)의 `dDayText`는 [날짜 계산 코드](../../frontend/src/koreaTime.ts)의 `daysBetween`으로 두 날짜의 차이를 구해요.
계산 결과를 담는 이름이 `diff`예요. 미완료 목표라면 화면이 이렇게 달라져요.

| 목표 날짜 | `diff` | 화면에 나오는 글 |
| --- | --- | --- |
| 12월 15일 | 3 | `D-3` |
| 12월 12일 | 0 | `D-day` |
| 12월 9일 | -3 | `3일 지남` |
| 비워 둠 | 계산을 건너뜀 | `날짜 없음` |

- `sortGoals`는 미완료를 위에, 완료를 아래에 놓아요. 각 묶음에서는 이른 날짜부터 보이고 날짜 없는 목표가 맨 뒤예요. 체크한 목표가 안 보이면 아래쪽을 살펴봐요.
- 목표 화면의 `msUntilNextSeoulMidnight`는 다음 한국 자정까지 남은 시간을 구해요. 자정 1초 뒤에 오늘 날짜를 다시 읽도록 예약하고, 다른 탭에서 돌아올 때도 확인해요.

### 목표를 만들 수 없거나 단어 학습이 안 보인다면

- 이름이 `!!!`뿐이면 글자나 숫자가 없어 `400`으로 거절돼요. 이미 같은 이름이 있거나 20개를 채운 상태에서 생성 요청을 보내면 `409`가 와요. 완료한 목표도 개수에 들어가요.
- 다른 탭에서 지운 목표를 체크하면 `404`가 와요. 바꿀 대상을 찾을 수 없다는 뜻이에요. 화면이 목록을 다시 읽어 이미 지운 항목을 정리해요.
- **일본어 단어 학습**은 [설정](../../frontend/src/SettingsPage.tsx)에서 다른 사이트를 새 탭으로 여는 링크예요. [앱](../../frontend/src/PlannerApp.tsx)이 배포용 화면을 만드는 과정인 빌드 때 `VITE_VOCA_URL`에서 주소를 읽어요.
- [주소 확인](../../frontend/src/links.ts)의 `safeExternalUrl`은 웹 주소로 해석할 수 있고 `http`나 `https`를 쓰는지 확인해요. 주소가 없거나 검사에 실패하면 `vocaUrl`이 빈 글이라 메뉴를 숨겨요. 상대 사이트가 실제로 열리는지는 별도로 확인해야 해요.

### 오늘 바로 확인해요

1. 내 연습용 목표를 두 개 만들어요. 하나는 내일로 잡고 하나는 날짜를 비워요. 내일 목표를 체크했다 풀면서 `D-1`과 **다 했어요**, 두 목표의 순서가 함께 바뀌는지 봐요.
2. IntelliJ에서 [GoalApiTests](../../src/test/java/com/planner/goal/GoalApiTests.java)의 `createMarkDoneAndDeleteGoals` 옆 ▶를 눌러요. 같은 이름을 두 번 보낼 때는 `sameTitleTwiceIsRejected`, 20개 제한은 `atMostTwentyGoals`가 검사해요.
3. `frontend` 폴더에서 `node --test tests/goals.test.ts tests/links.test.ts`를 실행해요. [날짜 시험](../../frontend/tests/goals.test.ts)에서는 한국 자정 전후의 값을, [링크 시험](../../frontend/tests/links.test.ts)에서는 어떤 주소를 거르는지 비교해요.

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

사이드바에는 팀 관리, 목표, 추천, 설정이 있습니다. 설정의 학습 메뉴에 면접 연습, 일본어 단어 학습, 자바 체험 학습이 있습니다.

목표는 이루고 싶은 것(예: "토익 900점")을 적고, 날짜를 정해 두면 며칠 남았는지 보여 주는 화면입니다. 날짜까지 12일 남았으면 "D-12", 그날이면 "D-day", 사흘 지났으면 "3일 지남"이 보입니다. 다 하면 체크하고, 필요 없으면 지웁니다. 날짜는 없어도 됩니다. 목표는 한 사람 20개까지입니다.

단어 학습은 일본어 단어 학습 사이트(예: VocaMaster)를 새 탭으로 여는 링크 하나입니다. 주소는 저장소에 적지 않고 화면을 빌드할 때 넣습니다. 넣지 않으면 메뉴에 보이지 않습니다.

파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드를 볼 수 있습니다. 같은 파일도 설명마다 버전이 다를 수 있습니다.

## 파일 지도

서버 쪽 (`src/main/java/com/planner/`)

| 파일 | 하는 일 |
|---|---|
| `goal/Goal.java` | 회원 한 명의 목표 하나 (이름, 목표 날짜, 다 한 시각) |
| `goal/GoalService.java` | 목표 읽기, 만들기, 다 했음·안 했음, 지우기 |
| `goal/GoalController.java` | 목표 화면의 요청을 받는 곳 |
| `goal/GoalResponses.java` | 화면과 주고받는 값의 모양 |

화면 쪽 (`frontend/src/`)

| 파일 | 하는 일 |
|---|---|
| `SidebarContent.tsx`, `SettingsPage.tsx` | 사이드바의 목표와 설정의 일본어 단어 학습 항목 |
| `GoalsPage.tsx` | 목표 화면 |
| `goals.ts` | D-day 글자, D-day 색 이름, 목표 날짜 글자, 정렬 |
| `koreaTime.ts` | 한국 날짜 계산 (09번 글의 추천과 같이 씀) |
| `links.ts` | 단어 학습 주소 검사 |

## 새로 생긴 표

| 표 | 한 줄의 뜻 | 코드 |
|---|---|---|
| `goals` | 회원 한 명의 목표 하나 | `goal/Goal.java` |

| 열 | 뜻 |
|---|---|
| `title` | 목표 이름 (30자까지) |
| `target_date` | 목표 날짜. 없으면 비어 있음 ([`Goal.java` 40줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/Goal.java#L40)) |
| `done_at` | 다 한 시각. 아직 안 했으면 비어 있음 (43줄) |
| `created_at` | 만든 시각 |

"다 했는지"를 참·거짓 칸으로 따로 두지 않고 "다 한 시각"이 있는지로 봅니다. 칸 하나로 두 가지(다 했는지, 언제 했는지)를 알 수 있고, 두 칸이 서로 어긋날 일이 없습니다.

## 주소

| 주소 | 하는 일 |
|---|---|
| `GET /api/goals` | 내 목표 전부 (만든 순서) |
| `POST /api/goals` | 목표 만들기. 예: `{"title":"토익 900점","targetDate":"2027-03-31"}` (날짜는 빼도 됨) |
| `PUT /api/goals/3/done` | 3번 목표를 다 했음/안 했음으로. 예: `{"done":true}` |
| `DELETE /api/goals/3` | 3번 목표 지우기 |

바꾸는 요청은 모두 성공하면 바뀐 뒤의 내 목표 전부를 돌려주고, 화면은 그 목록으로 다시 그립니다(라벨 관리, 추천과 같은 방법).

## 따라가 보기: 목표 만들기

1. 메뉴의 "목표"([`MenuPage.tsx` 75줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/MenuPage.tsx#L75))를 누르면 50줄에서 목표 화면을 그립니다.
2. 이름과 날짜를 넣고 "목표 만들기"를 누르면 [`GoalsPage.tsx` 105줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/GoalsPage.tsx#L105)의 `create`가 82줄의 `change`를 거쳐 `POST /api/goals`를 보냅니다.
3. 서버의 [`GoalController.java` 47줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/GoalController.java#L47)이 받고, 94줄의 `validate`가 검사합니다.
4. [`GoalService.java` 49줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/GoalService.java#L49)의 `create`가 50줄에서 회원 줄을 잠근 뒤, 20개가 넘는지(52줄), 같은 이름이 있는지(57줄) 보고 저장합니다.
5. 화면은 돌려받은 목록을 정렬해서([`GoalsPage.tsx` 132줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/GoalsPage.tsx#L132)) 그립니다.

| 규칙 | 어디서 |
|---|---|
| 이름 1~30자 (사람이 보는 글자로 셈), 글자나 숫자가 하나 이상 | [`GoalController.java` 100줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/GoalController.java#L100), 103줄. 숫자는 [`Goal.java` 25줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/Goal.java#L25) |
| 날짜는 비워도 됨. 적었으면 올바른 날짜여야 함 (2026-13-01, 2027-02-30, "다음 주" 등은 400) | [`GoalController.java` 106줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/GoalController.java#L106), 날짜 읽기는 `calendar/DateTexts.java` |
| 한 사람 20개까지 | [`GoalService.java` 52줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/GoalService.java#L52), 숫자는 [`Goal.java` 22줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/Goal.java#L22) |
| 같은 이름 금지 (대소문자 무시, 다 한 목표와도) | [`GoalService.java` 57줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/GoalService.java#L57), DB 약속은 [`Goal.java` 18줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/Goal.java#L18) |
| 남의 목표 번호는 없는 것처럼 404 | [`GoalService.java` 80줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/src/main/java/com/planner/goal/GoalService.java#L80) `findMine` |

지난 날짜도 받습니다. 지난 일을 목표로 적어 두고 "3일 지남"을 보며 서두를 수도 있으니까요.

## D-day 계산

D-day는 서버가 아니라 화면이 계산합니다([`goals.ts` 25줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/goals.ts#L25) `dDayText`).

1. [`GoalsPage.tsx` 28줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/GoalsPage.tsx#L28)에서 오늘 날짜를 한국 시간으로 구해 둡니다([`koreaTime.ts` 30줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/koreaTime.ts#L30)).
2. 목표 날짜와 오늘 사이가 며칠인지 셉니다([`koreaTime.ts` 42줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/frontend/src/koreaTime.ts#L42) `daysBetween`). 날짜만 비교하므로 몇 시인지는 상관없습니다.
3. 남았으면 "D-12", 0이면 "D-day", 지났으면 "3일 지남"입니다.

화면을 열어 둔 채 한국 자정이 지나면 D-day도 하루 줄어야 합니다. 예전에는 오늘 날짜를 화면을 그릴 때만 구해서, 목표 화면을 띄워 두고 자정을 넘기면 무엇을 누르기 전까지 "D-1"이 그대로였습니다(Codex 3차 검토, 브라우저에서 재현). 지금은 [`GoalsPage.tsx` 34~58줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/GoalsPage.tsx#L34-L58)이 두 길로 오늘 날짜를 다시 구합니다.

- 타이머: 다음 한국 자정 1초 뒤에 한 번 울리고([`goals.ts` 11줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/goals.ts#L11) `msUntilNextSeoulMidnight`), 울린 뒤에는 그다음 자정을 또 예약합니다. 자정 1초 뒤로 잡은 까닭은 타이머가 조금 일찍 울려도 아직 어제로 계산되는 일이 없게 하려는 것입니다.
- 탭으로 돌아올 때(`visibilitychange`)와 창을 다시 누를 때(`focus`): 브라우저는 보이지 않는 탭의 타이머를 늦추고, 컴퓨터가 잠자는 동안에는 타이머가 멈춥니다. 그래서 다시 볼 때도 한 번 더 구합니다. 날짜가 그대로면 React 는 화면을 다시 그리지 않으므로 아무 일도 없습니다.

브라우저 시계를 한국 23:59:56 으로 바꿔 두고 목표 화면을 열어 두기만 했을 때, 예전에는 00:00:05 에도 "D-1"이었고, 지금은 같은 때 "D-day"입니다(타이머는 00:00:01 에 울리도록 잡힙니다). 시계를 23:59 에서 다음 날 00:10 으로 건너뛰게 한 뒤(잠자던 컴퓨터가 깨어난 것처럼) 탭으로 돌아와도 바로 바뀝니다.

"오늘"을 한국 시간으로 세는 까닭은 09번 글과 같습니다. 서버는 날짜를 한국 기준으로 다루고, 컴퓨터의 시간대가 달라도(예: 외국에서 접속) 같은 D-day가 보여야 하기 때문입니다. 테스트(`goals.test.ts`)는 "세계 표준시 14:59(한국 23:59)에는 D-12, 15:00(한국 다음 날 0시)에는 D-11"을 확인합니다.

D-day 칸의 색은 [`goals.ts` 37줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/goals.ts#L37)의 `dDayKind`가 고릅니다. 7일 안이면 주황, 그날이면 파랑 바탕, 지났으면 회색, 다 했으면 초록 "다 했어요"입니다([`App.css` 1353줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/App.css#L1353)부터). 목표 날짜가 올해가 아니면 "2027년 3월 31일 수요일까지"처럼 해를 붙입니다([`goals.ts` 17줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/goals.ts#L17)).

## 정렬

[`goals.ts` 51줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/goals.ts#L51)의 `sortGoals`가 정합니다.

1. 안 한 목표가 위, 다 한 목표가 아래
2. 각각 안에서는 목표 날짜가 이른 것부터 (이미 지난 것이 맨 위로 와서 눈에 띕니다)
3. 날짜가 없는 목표는 날짜가 있는 목표 뒤
4. 그래도 같으면 먼저 만든 것이 위

서버는 만든 순서대로만 보내고, 보여 줄 순서는 화면 한 곳에서만 정합니다. 체크하면 그 목표가 바로 아래로 내려갑니다.

## 다 했음과 지우기

체크 상자를 누르면 [`GoalsPage.tsx` 115줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/GoalsPage.tsx#L115)의 `toggle`이 `PUT /api/goals/3/done`을 보냅니다. 서버([`GoalService.java` 67줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/src/main/java/com/planner/goal/GoalService.java#L67))는 회원 줄을 잠그고 다 한 시각을 적거나 지웁니다([`Goal.java` 89줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/src/main/java/com/planner/goal/Goal.java#L89)). 이미 다 한 목표에 또 "다 했음"을 보내도 처음 시각을 그대로 두어서, 탭 두 개에서 같이 눌러도 결과가 같습니다.

지우기(125줄)는 확인 창으로 한 번 묻습니다.

같은 순간에 한 탭에서 "다 했음", 다른 탭에서 "지우기"를 보내면 회원 줄 잠금 때문에 하나씩 처리됩니다. 지우기가 먼저면 "다 했음"은 404, "다 했음"이 먼저면 둘 다 됩니다. 어느 쪽이든 오류(500)나 이상한 줄이 남지 않습니다. 진짜 MySQL에서 10번 해 봐도 그랬습니다.

다른 탭에서 이미 지운 목표를 체크하거나 지우면 404("목표를 찾을 수 없습니다.")와 함께 목록을 다시 받아 옵니다([`GoalsPage.tsx` 99줄](https://github.com/strawberrysusu/smart-planner/blob/fdceef965ddb6e3d66107fb9cd19c2b1b2d92049/frontend/src/GoalsPage.tsx#L99)). 저장하는 동안에는 체크 상자, 지우기, 입력 칸이 모두 잠깁니다.

## 단어 학습 링크

[`MenuPage.tsx` 17줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/MenuPage.tsx#L17)에서 주소를 정하고, 90~91줄에서 링크를 그립니다.

- 주소는 화면을 빌드할 때 넣는 환경 변수 `VITE_VOCA_URL`에서 옵니다. Vite 는 `VITE_`로 시작하는 환경 변수만 화면 코드에 넣어 줍니다. 저장소에는 주소를 적지 않습니다.
- [`links.ts` 5줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/frontend/src/links.ts#L5)의 `safeExternalUrl`이 `http://`나 `https://`로 시작하는 올바른 주소인지 봅니다. 비었거나 이상하면(예: `javascript:...`) 빈 글자가 되고, 그러면 메뉴에 링크가 보이지 않습니다.
- 링크는 새 탭으로 열리고(`target="_blank"`), `rel="noopener noreferrer"`를 붙였습니다. 새로 열린 사이트가 우리 화면을 건드리거나(`window.opener`) 어디서 왔는지 알지 못하게 하는 표시입니다.

### 주소 넣는 법

내 PC에서 볼 때: `frontend` 폴더에 `.env.local` 파일을 만들고 한 줄을 적은 뒤 `npm run dev`를 다시 켭니다. `.local`로 끝나는 파일은 깃허브에 올라가지 않습니다(`frontend/.gitignore`).

```
VITE_VOCA_URL=https://단어-사이트-주소
```

운영 서버에 올릴 jar 를 만들 때: `.\gradlew.bat bootJar` 전에 같은 줄을 `frontend/.env.production.local`에 적거나, 같은 이름의 환경 변수를 정해 둡니다. 주소를 바꾸면 Gradle 이 화면을 다시 빌드하도록 [`build.gradle` 77~78줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/build.gradle#L77-L78)에 알려 두었습니다(그렇지 않으면 "바뀐 파일이 없다"며 예전 화면을 그대로 씁니다).

## 휴대폰과 PC

목표 한 줄은 [체크 + 이름] [D-day + 날짜] [지우기]입니다. 좁은 휴대폰에서는 D-day와 지우기가 둘째 줄로 내려갑니다([`App.css` 1322줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/frontend/src/App.css#L1322)). 375px 폭에서 가로로 넘치는 곳이 없는 것을 확인했습니다. 단어 학습 링크는 다른 메뉴 항목(버튼)과 같은 모양으로 보이게 밑줄을 없앴습니다(797줄).

## 자동 테스트

| 테스트 | 확인하는 것 |
|---|---|
| `GoalApiTests` (서버, 7개) | 만들기(날짜 있음·없음·빈 글자), 다 했음·안 했음(두 번 보내도 같음, 처음 시각 유지), 지우기, 지운 목표 404, 잘못된 이름·날짜 400, 이모지 30자·지난 날짜는 됨, 같은 이름 409(다 한 목표와도), 20개 제한, 남의 목표 404, 동시에 만들기 4개·같은 이름 2개, "다 했음"과 지우기 동시 10번, 로그인·헤더 |
| `goals.test.ts` (화면) | 목표 날짜 글자(해 붙이기), D-day 글자(해 넘김 포함), 한국 자정 기준, 다음 한국 자정까지 남은 시간(23:59:59 → 1초, 0시 정각 → 24시간, 해 넘김), 타이머가 울리는 때의 D-day, 색 이름, 정렬 |
| `links.test.ts` (화면) | 주소가 없거나 이상하면 빈 글자, http·https 만 |

## 직접 해 보기

1. 메뉴 > 목표에서 오늘 날짜로 목표를 만들면 "D-day", 지난 날짜면 "3일 지남"처럼 보입니다.
2. 체크하면 목록 아래로 내려가고 "다 했어요"가 보입니다. 다시 누르면 돌아옵니다.
3. 같은 이름으로 또 만들면 "이미 같은 목표가 있습니다."가 보입니다.
4. `frontend/.env.local`에 `VITE_VOCA_URL`을 적고 `npm run dev`를 다시 켜면 설정에 "일본어 단어 학습"이 생기고, 누르면 새 탭으로 열립니다. 줄을 지우고 다시 켜면 사라집니다.

## 아직 없는 것

목표 이름·날짜 고치기(지금은 지우고 다시 만듭니다), 목표마다 진행률, 목표를 캘린더에 보여 주기, 목표 날짜 알림은 없습니다. 단어 학습은 링크만 있고, 이 앱과 단어 사이트가 계정이나 기록을 주고받지는 않습니다.

</details>
