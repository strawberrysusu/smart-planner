# 06. 설정 (메뉴 > 설정)과 일정 고치기

> 이 글의 `CalendarPage.tsx`·`MonthGrid.tsx`·`MonthNav.tsx`·`Schedule*.tsx`·`addForm.ts` 와 `src/` 바로 아래의 `DayLabelPicker.tsx` 는 앱에서 쓰지 않는 예전 화면이라 지웠어요(`ui/components/DayLabelPicker.tsx` 는 지금 화면의 다른 부품이에요). [CalendarPage.tsx 의 마지막 코드](https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/CalendarPage.tsx)에서 시작해 볼 수 있고, 아래 개발 기록의 줄 번호 링크는 각 설명을 쓸 때의 코드를 가리켜요. 지금 달력은 `PlannerApp.tsx` 에서 시작해요.

## 화면에서 닉네임을 바꾸면 어디에 저장될까요?

메뉴에서 **설정**을 열고 닉네임을 ‘라떼’에서 ‘모카’로 고쳐 봐요. 입력하는 순간에는 이 칸의 글만 달라져요.
**닉네임 저장**을 누르고 성공 안내가 뜨면 설정을 닫았다가 다시 열어도 ‘모카’가 보여야 해요.
이번에는 버튼을 누르기 전의 값, 요청으로 보낸 값, 서버가 저장한 값을 따라가 볼게요.

### 입력 칸을 찾고 저장 버튼까지 따라가요

[SettingsPage.tsx](../../frontend/src/SettingsPage.tsx)를 열고 `NicknameForm`을 검색해요.
이름이 대문자로 시작하는 이 함수는 닉네임을 쓰는 칸과 버튼을 한 묶음으로 그려요. 이렇게 화면 한 부분을 맡은 함수를 **컴포넌트**라고 해요.

| 찾아볼 글자 | 실제로 하는 일 |
| --- | --- |
| `useState(user.nickname)` | 서버에서 받은 이름으로 입력 칸을 시작해요. React가 화면에 기억해 두는 값을 ‘상태’라고 해요. |
| `setNickname` | ‘모카’를 입력하면 그 상태를 바꿔요. 아직 서버 요청은 없어요. |
| `onSubmit={submit}` | 저장 버튼을 누르거나 입력 폼을 제출하면 `submit` 함수를 불러요. |
| `/api/settings/nickname` | 서버가 닉네임 저장 요청을 받는 주소예요. `PUT`은 지정한 대상을 새 값으로 고쳐 달라는 뜻이에요. |
| `patchUser` | 성공하면 이 화면과 앱이 가진 회원 정보에서 닉네임 칸만 바꿔요. 다른 설정을 옛 값으로 되돌리지 않아요. |

### 서버는 누구의 이름을 바꿀지 어떻게 알까요?

1. [SettingsController.java](../../src/main/java/com/planner/settings/SettingsController.java)의 `nickname`을 찾아요. 컨트롤러는 브라우저가 보낸 요청을 받아서 결과를 돌려주는 입구예요.
2. `request.nickname()`에는 입력한 이름이 들어와요. [SignupValidator](../../src/main/java/com/planner/auth/SignupValidator.java)의 `nicknameError`가 가입할 때와 같은 규칙으로 검사해요.
3. 빈칸뿐이면 `400`과 이유를 보내고 여기서 끝내요. 새 이름이 올바르면 앞뒤 빈칸을 뗀 뒤 `LoginSession.getUserId`로 이번 요청에서 확인한 회원 번호를 꺼내요.
4. [SettingsService.java](../../src/main/java/com/planner/settings/SettingsService.java)의 `changeNickname`이 해당 회원을 읽어 닉네임을 바꿔요. `lockUser`는 같은 회원을 동시에 바꿀 때 하나씩 처리하게 해요.
5. `save`라는 줄이 안 보여도 저장돼요. 자바 객체와 DB 표를 연결하는 JPA가 작업 중에 읽은 객체의 변경을 확인하고 작업이 정상적으로 끝날 때 반영해요.
6. 성공한 서버는 `200`과 바뀐 회원 정보를 보내요. 만약 그사이 입력 칸에 ‘코코’를 더 썼다면 `now === sent`가 거짓이라 새로 쓴 글은 그대로 둬요.

### 다른 저장 버튼은 무엇이 다를까요?

- **비밀번호**는 `PasswordForm`에서 새 값과 확인 값이 일치해야 보내요. 서버의 `password`는 지금 비밀번호를 확인해요. ‘이 기기에서 로그인 유지’를 썼다면 변경 성공 후 이 기기도 다시 로그인해야 해요.
- **라벨**은 [LabelSettings.tsx](../../frontend/src/LabelSettings.tsx)의 `saveEdit`을 봐요. ‘운동’을 ‘헬스’로 고칠 때 처음 보았던 이름과 색도 보내요. 다른 탭이 먼저 고쳤다면 최신 값을 다시 보여 줘요.
- **혼자 쓰기**를 골라도 이미 들어간 팀에서 탈퇴하지 않아요. 내가 속한 팀과 쓰는 방식은 별개의 값이에요.
- **일정 고치기**는 달력에서 기존 일정을 열어 시작해요. [PlannerApp.tsx](../../frontend/src/PlannerApp.tsx)의 `openEditModal`이 현재 판 번호를 기억하고 `handleSaveEvent`가 고친 내용과 함께 보내요.
- [CalendarService.java](../../src/main/java/com/planner/calendar/CalendarService.java)의 `updateSchedule`은 다른 곳에서 먼저 바꾼 일정이면 `409`로 멈춰요. 자세한 예시는 [두 탭으로 일정 고치기](08-concurrency.md)에 있어요.

### 개인정보를 바꾸지 않고 실습해요

1. [SettingsApiTests.java](../../src/test/java/com/planner/settings/SettingsApiTests.java)에서 `changeNicknameWithSignupRules`를 찾아 메서드 옆 ▶를 눌러요. 테스트용 회원만 사용해요.
2. 요청에서 보낸 이름과 답에서 돌아온 이름을 비교해요. `isOk`는 성공, `isBadRequest`는 입력이 규칙에 맞지 않아 거절됐다는 뜻이에요. 거절해야 할 입력을 거절하면 시험은 통과예요.
3. 다음으로 [LabelStaleTests.java](../../src/test/java/com/planner/label/LabelStaleTests.java)의 `anOldEditBoxCannotRevertARenameOrColor`를 읽어요. 먼저 저장한 이름과 색이 오래된 창의 요청 뒤에도 남는지 확인해요.

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

메뉴 화면에 "설정"이 생겼습니다. 여기서 닉네임과 비밀번호를 바꾸고, 내 상황(교대 근무, 대학생 같은 것)과 쓰는 방식(혼자, 팀)을 바꾸고, 라벨의 이름과 색을 고치거나 새로 만들고 지우고 순서를 바꾸고, 이메일 알림을 켜고 끌 수 있습니다. 같이 내 캘린더에서 이미 넣은 일정을 고치는 화면도 만들었습니다.

설정은 화면이 많아 보이지만 하는 일은 전부 같은 모양입니다. "화면에서 값 고르기 → `api()`로 PUT/POST/DELETE → 컨트롤러가 검사 → 서비스가 세션 회원의 줄만 바꿈 → 바뀐 결과를 돌려줌 → 화면이 그 결과로 다시 그림". 이 글은 그 모양을 한 번 따라가 보고, 나머지는 규칙만 정리합니다.

파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드를 볼 수 있습니다. 같은 파일도 설명마다 버전이 다를 수 있습니다.

## 파일 지도

서버 쪽 (`src/main/java/com/planner/`)

| 파일 | 하는 일 |
|---|---|
| `settings/SettingsController.java` | 닉네임, 비밀번호, 상황, 쓰는 방식, 이메일 알림 요청을 받는 곳 |
| `settings/SettingsService.java` | 위의 실제 일 (회원 줄 바꾸기, 기본 라벨 더하기) |
| `settings/SettingsResponses.java` | 설정 화면과 주고받는 값의 모양 |
| `label/LabelController.java` | 라벨 만들기, 고치기, 지우기, 순서 바꾸기 요청을 받는 곳 |
| `label/LabelService.java` | 위의 실제 일과 규칙 검사 (20개까지, 같은 이름 금지) |
| `label/LabelRuleException.java` | 라벨 규칙에 어긋났을 때 던지는 예외 |
| `auth/SignupValidator.java` | 닉네임·비밀번호 규칙. 가입과 설정이 같이 씀 |

화면 쪽 (`frontend/src/`)

| 파일 | 하는 일 |
|---|---|
| `MenuPage.tsx` | 메뉴 첫 화면. "설정"을 누르면 같은 탭 안에서 설정 화면으로 바뀜 |
| `SettingsPage.tsx` | 설정 화면. 칸마다 작은 부품(닉네임, 비밀번호, 상황, 쓰는 방식, 이메일)으로 나뉨 |
| `LabelSettings.tsx` | 설정 화면 맨 아래의 라벨 관리 |
| `CalendarPage.tsx`, `ScheduleList.tsx`, `ScheduleEditForm.tsx` | 일정 목록의 "고치기"와 고치기 칸 |
| `labelColors.ts` | 색 7개의 실제 색과 한국어 이름(`COLOR_CHOICES`) |

## 주소

| 주소 | 하는 일 |
|---|---|
| `GET /api/settings` | 설정 화면에 필요한 것을 한 번에 (내 정보, 이메일 알림, 서버 메일 상태, 상황 목록, 내 라벨) |
| `PUT /api/settings/nickname` | 닉네임 바꾸기 |
| `PUT /api/settings/password` | 비밀번호 바꾸기 (지금 비밀번호 필요) |
| `PUT /api/settings/situation` | 상황 바꾸기 (+ 그 상황의 기본 라벨 더하기) |
| `PUT /api/settings/use-type` | 쓰는 방식 바꾸기 |
| `PUT /api/settings/email-notify` | 이메일 알림 켜기·끄기 |
| `POST /api/labels` | 새 라벨 |
| `PUT /api/labels/3` | 3번 라벨의 이름·색 바꾸기 |
| `DELETE /api/labels/3` | 3번 라벨 지우기 (붙여 둔 날짜에서도 빠짐) |
| `PUT /api/labels/order` | 라벨 순서 바꾸기 |
| `PUT /api/schedules/3` | 3번 일정 고치기 (4단계 때부터 있던 주소, 이번에 화면을 붙임) |

전부 `/api` 아래라서 02번 글의 문지기 세 명이 그대로 지킵니다. 그리고 모든 메서드가 회원 번호를 세션에서 꺼냅니다. 화면이 회원 번호를 보낼 자리가 아예 없으니 남의 닉네임이나 비밀번호, 상황을 바꿀 방법이 없습니다. 라벨처럼 번호를 받는 주소는 "번호가 이것이고 주인이 이 회원인 라벨"만 찾아서, 남의 라벨 번호를 보내면 404가 됩니다.

## 따라가 보기: 닉네임 바꾸기

1. 메뉴 화면의 "설정"을 누르면 [`MenuPage.tsx` 101줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/MenuPage.tsx#L101)이 `screen`을 `'settings'`로 바꾸고, 44줄에서 설정 화면을 대신 그립니다. 다른 탭에 갔다 오면 메뉴 첫 화면으로 돌아옵니다.
2. [`SettingsPage.tsx` 26줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/frontend/src/SettingsPage.tsx#L26)이 `GET /api/settings`로 필요한 것을 한 번에 받습니다. 서버는 [`SettingsController.java` 75줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/src/main/java/com/planner/settings/SettingsController.java#L75)입니다.
3. 닉네임 칸(134줄 `NicknameForm`)에 새 이름을 넣고 "닉네임 저장"을 누르면 146줄에서 `PUT /api/settings/nickname`을 보냅니다.
4. 서버의 [`SettingsController.java` 92줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/src/main/java/com/planner/settings/SettingsController.java#L92)이 가입 때와 같은 규칙으로 검사합니다. 규칙은 [`SignupValidator.java` 53줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/src/main/java/com/planner/auth/SignupValidator.java#L53)의 `nicknameError` 한 곳에 있고, 가입(`validate`)과 설정이 같이 씁니다. 그래서 "1~20자, 글자나 숫자 하나 이상"이 두 곳에서 어긋날 일이 없습니다. 비밀번호 규칙도 36줄의 `passwordError`로 같은 방식입니다. 글자 수는 사람이 보는 글자로 셉니다. 이모지 4개 비밀번호는 4자라서 "8자 이상"에 걸리고, 드문 한자 𠮷 한 글자도 닉네임이 됩니다. 화면에 빈칸처럼 보이는 한글 채움 문자(ㅤ)만으로 된 닉네임은 막습니다(`common/Letters.java`). 화면의 닉네임 칸(설정과 가입)도 같은 셈으로 20자까지 받습니다(`letters.ts`의 `letterLimit`, 04번 글의 "제목 50자"). 예전에는 설정 칸이 HTML `maxLength={20}`이라 이모지를 2자로 세어 10개에서 막혔고, 가입 칸에는 제한이 없어서 보낸 뒤에야 서버의 400을 받았습니다(Codex 3차 14번).
5. 통과하면 [`SettingsService.java` 55줄](https://github.com/strawberrysusu/smart-planner/blob/4b0a72dcc91cdb2bf74be77c9bd768845162bddf/src/main/java/com/planner/settings/SettingsService.java#L55)이 56줄에서 세션 회원의 줄을 잠그고 닉네임을 바꾸고, 바뀐 회원 정보를 돌려줍니다.
6. 화면은 [`SettingsPage.tsx` 49줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/frontend/src/SettingsPage.tsx#L49)의 `onMeChange`로 App이 가진 회원 정보도 바꿉니다. 메뉴 첫 화면의 "내 정보"나 팀원 목록에 새 닉네임이 바로 보이는 이유입니다. App은 지금 보여 주는 회원과 번호가 같을 때만 받아들입니다([`App.tsx` 231줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/frontend/src/App.tsx#L231) `patchMe`). 저장 답이 늦게 와서 그사이 로그아웃했거나 다른 계정으로 바뀌었다면, 그 답이 화면을 예전 계정으로 되돌리지 않게 하려는 것입니다(08번 글).
7. 이때 답에 든 회원 정보 전체가 아니라 그 요청이 바꾼 칸(닉네임이면 닉네임)만 넣습니다. 예전에는 전체를 넣어서, 닉네임 저장 답이 늦게 오는 사이 "쓰는 방식"을 팀으로 바꾸면 서버는 팀인데 화면은 혼자로 돌아갔습니다(Codex 3차 4번). 또 답을 기다리는 사이 닉네임 칸에 더 쓴 글은 지우지 않고, 보낸 글 그대로일 때만 서버가 저장한 모양으로 맞춥니다.

## 비밀번호 바꾸기

지금 비밀번호를 한 번 더 넣어야 바꿀 수 있습니다. 로그인한 채로 자리를 비운 사이에 다른 사람이 비밀번호를 바꿔 버리는 일을 막기 위해서입니다.

1. [`SettingsPage.tsx` 190줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/frontend/src/SettingsPage.tsx#L190): 새 비밀번호와 확인이 다르면 서버에 보내지 않습니다.
2. [`SettingsController.java` 108줄](https://github.com/strawberrysusu/smart-planner/blob/df7d673171db678d9c0ef1a349eda2e5c68117b9/src/main/java/com/planner/settings/SettingsController.java#L108): 새 비밀번호를 가입 때와 같은 규칙(8자 이상, 72바이트 이하, 너무 쉬운 비밀번호 금지. 02번 글 "너무 쉬운 비밀번호")으로 검사합니다. 이 검사는 지금 비밀번호를 확인하기 전에 하므로, 쉬운 새 비밀번호로 막힌 것은 "틀린 시도"로 세지 않습니다.
3. 115줄: 이 회원의 "지금 비밀번호 확인"을 한 번 셉니다. 15분 안에 5번을 넘으면 비밀번호를 비교하지 않고 429("지금 비밀번호를 너무 여러 번 틀렸습니다. 15분 뒤에 다시 시도해 주세요.")로 돌려보냅니다. 맞히면 센 것을 지웁니다(138줄).
4. [`SettingsService.java` 80줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/settings/SettingsService.java#L80) `tryChangePassword`: 회원 줄을 잠그지 않고 읽어서(85줄) 지금 비밀번호가 맞는지 02번 글의 로그인과 같은 방식(BCrypt 비교, 86줄)으로 확인하고, 새 비밀번호의 해시를 만듭니다(89줄). 여기까지는 DB 연결을 쥐고 있지 않습니다.
5. 91줄부터 짧은 트랜잭션: 회원 줄을 잠그고(92줄), 저장된 해시가 4번에서 확인한 해시와 글자까지 같은지만 봅니다(93줄). 같으면 새 해시를 저장합니다.
6. 지금 비밀번호가 틀리면 컨트롤러 135줄에서 400으로 답합니다. 401이 아닌 이유가 있습니다. 화면의 `api.ts`는 401을 "로그인이 풀렸다"로 알아듣고 로그인 화면으로 보내 버리기 때문입니다. 5번에서 해시가 달랐으면(확인하는 사이 다른 탭이나 기기에서 비밀번호를 먼저 바꿈) 246줄에서 409("그사이 다른 곳에서 비밀번호가 바뀌어서 바꾸지 않았습니다. 바뀐 비밀번호로 다시 해 주세요.")입니다.
7. 바꾸는 데 성공하면 143줄에서 세션 번호표(쿠키)를 새것으로 바꿉니다. 이 창의 로그인은 그대로 이어집니다.

예전(Codex 검산 전)에는 잠그지 않아서 두 가지 문제가 있었습니다.

- 같은 지금 비밀번호로 바꾸기를 동시에 두 번 보내면 둘 다 성공했습니다. 둘 다 "바뀌기 전" 비밀번호와 비교했기 때문입니다. 지금은 둘 다 바뀌기 전 해시를 확인했더라도, 잠근 뒤 해시를 비교할 때 뒤에 온 쪽은 이미 바뀐 해시를 보고 바꾸지 않습니다.
- 비밀번호를 바꾸는 동안(BCrypt 계산에 0.1초쯤 걸림) 닉네임을 바꾸면, 비밀번호 쪽이 처음에 읽어 둔 옛 닉네임으로 줄 전체를 다시 써서 닉네임 바꾸기가 사라졌습니다. DB에 저장할 때 바뀐 칸만이 아니라 모든 칸을 쓰기 때문입니다. 지금은 닉네임, 비밀번호, 상황, 쓰는 방식, 이메일 알림을 바꾸는 메서드가 전부 회원 줄을 잠근 다음에 읽고 저장하므로([`SettingsService.java` 160줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/src/main/java/com/planner/settings/SettingsService.java#L160)의 `lockUser`) 하나씩 차례로 처리됩니다.

Codex 검산 뒤 고친 판은 BCrypt 계산까지 잠근 채로 했습니다. 그러자 독립 리뷰에서 다른 문제가 나왔습니다(B5·D11). 운영 서버의 DB 연결은 5개뿐인데, 한 계정이 비밀번호 바꾸기를 동시에 여러 번 보내면 요청마다 DB 연결을 하나씩 쥔 채 잠금을 기다려서 연결 5개가 다 묶이고, 다른 사람들의 요청까지 몇 초씩 멈췄습니다. 내 PC의 MySQL(연결 5개)에서 한 계정이 틀린 비밀번호로 30번을 동시에 보내는 동안 다른 계정의 달력 읽기가 2.3초 걸렸습니다(혼자일 때 0.01초). 그리고 지금 비밀번호를 몇 번이든 넣어 볼 수 있었습니다. 지금은 BCrypt를 잠그기 전에 하고(4번), 틀린 시도를 15분에 5번으로 막아서(3번) 같은 실험에서 다른 계정의 달력 읽기가 0.2초, 30번 중 5번만 비교하고 25번은 429입니다.

비밀번호를 바꾸면 다른 브라우저나 휴대폰에 남아 있던 로그인은 다음 요청에서 풀립니다(독립 리뷰 A4·D5). 비밀번호를 바꿀 때 회원의 로그인 판 번호(`users.session_version`)가 1 올라가고, 문지기 2가 요청마다 세션에 적힌 번호와 비교하기 때문입니다(02번 글 "로그인이 풀리는 때"). 비밀번호를 바꾼 이 창과 같은 브라우저의 다른 탭은 그대로 로그인되어 있습니다. 예전에는 바꾼 창의 번호표만 새것이 되고, 다른 곳의 로그인은 30분 동안 요청이 없을 때까지(종 버튼이 1분마다 조회하면 영영) 남았습니다.

## 상황 바꾸기와 기본 라벨 더하기

상황 칸에는 설문 때처럼 상황마다의 기본 라벨이 작게 보입니다. 상황을 고르고 "고른 상황의 기본 라벨도 내 라벨에 더하기"를 켠 채로 저장하면, 새 상황의 기본 라벨이 내 라벨 뒤에 붙습니다.

[`SettingsService.java` 110줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/settings/SettingsService.java#L110) `changeSituation`의 규칙은 이렇습니다.

1. 111줄: 회원 줄을 잠그고 시작합니다(03번 글의 설문과 같은 방법). "상황 저장"을 두 번 빠르게 눌러도 차례로 처리되어 라벨이 두 번 들어가지 않습니다.
2. 129줄: 이미 같은 이름의 라벨이 있으면 건너뜁니다. 대학생(수업, 과제, 시험, 알바, 휴일)이 취업 준비 중(면접, 서류, 스터디, 시험, 휴일)으로 바꾸면 면접, 서류, 스터디 세 개만 더해집니다.
3. 132줄: 라벨이 20개에 닿으면 더 넣지 않고 못 넣은 개수를 셉니다. 화면에 "라벨이 20개라서 2개는 못 더했어요"처럼 알려 줍니다.

2번의 "같은 이름"은 자바와 DB가 다르게 볼 수 있습니다. 운영 MySQL은 이름을 비교할 때 보이지 않는 글자(폭 없는 빈칸 U+200B 등)를 빼고 보고, 자모로 나뉘어 저장된 한글도 보통 한글과 같은 이름으로 봅니다. 자바의 비교는 그렇지 않습니다. 그래서 예전에는 채팅에서 복사해 온 "휴가 + 보이지 않는 글자" 라벨이 있는 대학생이 직장인으로 바꾸며 기본 라벨을 더하면, 자바는 기본 라벨 "휴가"를 새 이름으로 보고 넣으려다 DB의 "같은 이름 금지" 약속에 걸려 500으로 끝났습니다(독립 리뷰 B6·E4). 내 PC의 MySQL에서 그대로 해 보니 500이었습니다. 지금은 세 겹으로 막습니다.

- 라벨 이름은 저장하기 전에 `Letters.clean`으로 다듬어서(아래 "라벨 관리"), 보이지 않는 글자가 섞인 이름이 새로 생기지 않습니다.
- 129줄에서 자바의 비교에 더해 DB에도 같은 이름이 있는지 묻습니다([`LabelRepository.java` 25줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/src/main/java/com/planner/label/LabelRepository.java#L25) `existsByUserIdAndName`). 그래서 고치기 전에 저장된 이름도 DB의 기준으로 걸러집니다. 같은 MySQL에 "휴가 + U+200B"와 자모로 나뉜 "휴가"를 예전 라벨처럼 직접 넣어 두고 다시 해 보니 둘 다 200이었고, 기본 라벨은 휴가를 뺀 4개만 더해졌습니다.
- 그래도 약속에 걸리면 [`SettingsController.java` 158줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/src/main/java/com/planner/settings/SettingsController.java#L158)에서 잡아 409("기본 라벨 중에 이미 있는 라벨과 같은 이름이 있어서 바꾸지 못했습니다. '기본 라벨도 더하기'를 끄고 다시 해 주세요.")로 답합니다. 이때 상황 바꾸기도 함께 취소됩니다.

기존 라벨은 지우지 않습니다. 이미 날짜에 붙여 둔 라벨이 사라지면 달력이 비어 버리기 때문입니다. 필요 없는 라벨은 아래의 라벨 관리에서 직접 지웁니다.

쓰는 방식(혼자, 팀)은 고르는 순간 저장됩니다. 지금은 기록만 해 두고, 팀에 들어가고 나가는 것은 팀 화면에서 합니다. 그래서 "혼자 쓰기"를 골라도 팀에서 나가지지는 않습니다. 이것을 헷갈리지 않게, 이 칸에 지금 팀 공유 상태를 보여 줍니다([`SettingsPage.tsx` 353줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/frontend/src/SettingsPage.tsx#L353)). 팀에 들어가 있으면 "지금 'OO' 팀에 들어가 있어서 팀원이 내 라벨과 일정(제목·시간)을 볼 수 있어요. ... 공유를 멈추려면 팀 화면에서 '팀에서 나가기'를 눌러 주세요."가, 아니면 "지금은 팀에 들어가 있지 않아서 내 달력은 나만 봐요."가 보입니다. 팀 이름은 `GET /api/settings`가 같이 보내 줍니다([`SettingsController.java` 86줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/src/main/java/com/planner/settings/SettingsController.java#L86)).

## 라벨 관리

`LabelSettings.tsx`가 그리는 부분입니다. 라벨마다 위로·아래로, 고치기, 지우기 버튼이 있고, 맨 아래에 새 라벨 칸이 있습니다. 모든 버튼은 45줄의 `send` 하나를 거칩니다. 서버는 성공하면 바뀐 뒤의 내 라벨 전체를 돌려주고, 화면은 그 목록으로 다시 그립니다. 화면이 따로 계산하지 않으므로 서버와 화면이 어긋나지 않습니다.

| 하는 일 | 화면 | 서버 |
|---|---|---|
| 새로 만들기 | 148줄 | [`LabelController.java` 41줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/src/main/java/com/planner/label/LabelController.java#L41) → [`LabelService.java` 58줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/src/main/java/com/planner/label/LabelService.java#L58) |
| 이름·색 바꾸기 | 71줄 | 76줄 → 73줄 |
| 지우기 | 109줄 | 100줄 → 93줄 |
| 순서 바꾸기 | 136줄 | 62줄 → 117줄 |

정한 규칙은 이렇습니다.

| 규칙 | 어디서 |
|---|---|
| 이름에 보이는 글자가 하나는 있어야 함 (빈칸·보이지 않는 글자·한글 채움 문자 ㅤ만으로는 안 됨) | [`LabelController.java` 127줄](https://github.com/strawberrysusu/smart-planner/blob/4e8afcf567642eba69c9aec7017de87e5ad7e983/src/main/java/com/planner/label/LabelController.java#L127) |
| 이름은 1~10자 (달력 칸이 좁아서, 이모지도 한 글자) | [`LabelController.java` 131줄](https://github.com/strawberrysusu/smart-planner/blob/4e8afcf567642eba69c9aec7017de87e5ad7e983/src/main/java/com/planner/label/LabelController.java#L131), 숫자는 [`Label.java` 25줄](https://github.com/strawberrysusu/smart-planner/blob/4e8afcf567642eba69c9aec7017de87e5ad7e983/src/main/java/com/planner/label/Label.java#L25). 화면의 이름 칸(새 라벨, 고치기)도 `letters.ts`의 `letterLimit`으로 같은 셈의 10자까지 받음 (예전 `maxLength`는 이모지 5개에서 막음) |
| 색은 정해 둔 7가지 중 하나 | [`LabelController.java` 134줄](https://github.com/strawberrysusu/smart-planner/blob/4e8afcf567642eba69c9aec7017de87e5ad7e983/src/main/java/com/planner/label/LabelController.java#L134), 목록은 [`Label.java` 21줄](https://github.com/strawberrysusu/smart-planner/blob/4e8afcf567642eba69c9aec7017de87e5ad7e983/src/main/java/com/planner/label/Label.java#L21) |
| 한 사람 라벨은 20개까지 | [`LabelService.java` 61줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/LabelService.java#L61), 숫자는 [`Label.java` 24줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/Label.java#L24) |
| 내 라벨끼리 같은 이름 금지 (대소문자 무시) | [`LabelService.java` 147줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/LabelService.java#L147), DB 약속은 [`Label.java` 17줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/Label.java#L17) |

색 7가지는 서버([`Label.java` 21줄](https://github.com/strawberrysusu/smart-planner/blob/a560e65d431f8e3be4111c0fbc3b991ef8361a88/src/main/java/com/planner/label/Label.java#L21))와 화면(`labelColors.ts`)에 같이 적혀 있습니다. 색을 하나 더하려면 두 곳을 같이 고칩니다.

이름은 검사하기 전에 `Letters.clean`으로 다듬고, 저장도 다듬은 이름으로 합니다([`LabelController.java` 49줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/LabelController.java#L49) 만들기, 88줄 고치기). 자모로 나뉘어 온 한글을 보통 한글로 합치고, 글자 사이에 숨은 보이지 않는 글자를 빼고, 앞뒤 빈칸을 뗍니다. 예전에는 "ㅤ"(한글 채움 문자)나 전각 빈칸만으로 된 라벨도 만들어져서, 내 달력과 팀원의 달력에 글자 없는 색 이름표가 보였습니다(독립 리뷰 E5). 같은 규칙을 일정 제목과 팀 이름에도 씁니다(04번 글).

### 두 번 누르기와 동시 요청

라벨을 바꾸는 서비스 메서드는 전부 첫 줄에서 회원 줄을 잠급니다(`LabelService.java` 59, 74, 94, 118줄의 `lockUser`). 내 캘린더에서 날짜에 라벨을 붙이고 떼는 일(`CalendarService`)도 같은 회원 줄을 잠그므로, 라벨을 지우는 동안 같은 라벨을 날짜에 붙이려 해도 차례로 처리됩니다. 먼저 지워졌으면 붙이기는 "라벨을 다시 골라 주세요."가 되고, 먼저 붙였으면 지우기가 그 날짜에서도 라벨을 뺍니다. 지워진 라벨을 가리키는 날짜가 남지 않습니다(예전에는 테스트에서 40번 중 35번 남았습니다). 같은 사람이 "만들기"를 빠르게 여러 번 눌러도 하나씩 차례로 처리되므로 "20개까지"와 "같은 이름 금지" 검사를 동시에 통과해 버리는 일이 없습니다. 그래도 만약을 위해 DB에도 "한 사람의 라벨 중 같은 이름은 하나만"이라는 약속을 걸어 두었고([`Label.java` 17줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/Label.java#L17)), 여기에 걸리면 [`LabelController.java` 52줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/LabelController.java#L52)에서 잡아 "이미 같은 이름의 라벨이 있습니다."로 답합니다.

진짜 MySQL에서 같은 이름 만들기를 동시에 5번 보내 보면 하나만 201이고 넷은 409였고, 라벨이 11개일 때 서로 다른 이름 12개를 동시에 보내면 9개만 만들어져 정확히 20개에서 멈췄습니다.

MySQL은 대소문자를 같은 글자로 보기 때문에 "Gym"이 있으면 "gym"도 같은 이름으로 막힙니다. 자바 쪽 검사(`equalsIgnoreCase`)도 같은 기준에 맞췄습니다.

### 지우기

지우기를 누르면 먼저 확인 창이 뜹니다(113줄). 그 라벨을 날짜에 붙여 두었으면 "이 라벨을 붙인 날짜 12개에서도 라벨이 빠져요"처럼 몇 개인지도 알려 줍니다. 날짜 수는 `GET /api/settings`가 라벨마다 같이 보내 주는 `dayCount`입니다([`DayLabelRepository.java` 28줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/calendar/DayLabelRepository.java#L28)).

서버의 [`LabelService.java` 93줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/LabelService.java#L93)의 `delete` 는 그 라벨이 붙은 날짜 줄을 먼저 지우고(103줄) 라벨을 지웁니다. 두 일은 하나로 묶여 있어서 둘 다 되거나 둘 다 안 됩니다. 라벨은 없는데 날짜에는 붙어 있는 줄이 남지 않습니다.

### 순서 바꾸기

위로·아래로를 누르면 화면이 "바뀐 순서대로 늘어놓은 내 라벨 번호 전부"를 보냅니다(141줄). 서버는 그 목록이 내 라벨과 정확히 같은 묶음인지(빠진 것, 겹친 것, 남의 번호가 없는지) 확인한 뒤 순서를 다시 매깁니다. 다른 창에서 라벨을 지운 직후처럼 목록이 맞지 않으면 [`LabelService.java` 129줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/LabelService.java#L129)에서 "라벨 목록이 바뀌었습니다. 새로고침한 뒤 다시 해 주세요."로 거절합니다. 여기서 정한 순서는 내 캘린더의 라벨 고르기와 팀 캘린더에 그대로 쓰입니다.

다른 탭에서 라벨이 바뀌어 이 화면의 목록이 낡았으면(없는 라벨 404, 목록이 바뀜 409), 오류 문장을 보여 주면서 라벨 목록을 서버에서 다시 받아 옵니다([`LabelSettings.tsx` 21줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/frontend/src/LabelSettings.tsx#L21) `isStaleAnswer`).

### 설정을 연 뒤 다른 화면에서 바뀐 라벨 (Codex 3차 9·10번, 독립 리뷰 C1·C4)

설정 화면은 열 때 한 번 받은 라벨 목록을 그립니다. 그 뒤 휴대폰이나 다른 탭에서 라벨을 날짜에 더 붙이거나, 이름을 바꾸거나, 순서를 바꿔도 이 화면은 모릅니다. 예전에는 이 낡은 화면에서 누른 것이 그대로 통했습니다. "안 씀"으로 보이던 라벨을 지우면 그사이 붙인 날짜 3개에서도 경고 없이 빠졌고, 낡은 고치기 칸으로 색만 바꿔 저장하면 다른 곳에서 바꾼 이름이 옛 이름으로 돌아갔고, 위로·아래로는 다른 곳에서 바꾼 순서를 덮었습니다. 지금은 세 버튼 모두 "이 화면이 본 것"을 같이 보내고, 서버(`LabelService.java`)가 회원 줄을 잠근 뒤 지금 값과 비교합니다. 다르면 아무것도 바꾸지 않고 409로 답합니다.

| 버튼 | 같이 보내는 것 | 다를 때 화면이 하는 일 |
|---|---|---|
| 지우기 | 확인 창에 보여 준 날짜 수 (`?dayCount=0`) | 409 와 지금 날짜 수가 옵니다. 목록을 다시 받아 "그사이 다른 화면에서 이 라벨을 붙인 날짜가 바뀌었어요"와 새 숫자로 한 번 더 묻습니다 |
| 고치기 | 고치기 칸을 열 때 본 이름과 색 (`previousName`, `previousColor`) | 고치기 칸에 쓴 값은 그대로 두고 "지금 값: '헬스', 청록"을 보여 줍니다. 그래도 그렇게 바꾸려면 다시 저장하면 됩니다 |
| 위로·아래로 | 화면이 보던 순서 (`previousIds`) | "라벨 목록이 바뀌었습니다"를 보여 주고 목록을 다시 받습니다 |

날짜에 라벨을 붙이는 일(`CalendarService`)도 같은 회원 줄을 잠그므로, 지우기가 날짜 수를 센 뒤 지우기 전에 날짜가 늘어나는 틈은 없습니다. 이것들을 보내지 않은 예전 화면은 400(순서는 409) "새로고침한 뒤 다시 해 주세요"를 받습니다.

라벨 목록을 주는 요청(다시 받기, 만들기, 고치기, 지우기, 순서 바꾸기)에는 보낸 차례대로 번호를 붙입니다(`SettingsPage.tsx` 의 `labelOrder`, `latest.ts`). 늦게 온 답이 그 뒤에 보낸 요청의 답을 덮지 않습니다. 예전에는 상황을 바꾼 뒤의 "다시 받기" 답이 늦게 와서, 그사이 만든 새 라벨이 화면에서 사라졌습니다(서버에는 있었습니다, 독립 리뷰 C12). 버린 답이 라벨을 바꾼 요청의 것이면 목록을 한 번 더 받아 와서, 바꾼 것이 화면에서 빠지지 않게 합니다.

## 이메일 알림 켜기

05번 글의 이메일 알림을 켜고 끄는 곳입니다([`SettingsPage.tsx` 379줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/frontend/src/SettingsPage.tsx#L379) `EmailForm`). 서버가 지금 메일을 보낼 수 있는지(`mailAvailable`)도 같이 받아서, 보낼 수 없으면 415줄에서 "지금은 서버에서 메일을 보내지 않아요"를 보여 줍니다. 그래도 켜 둘 수는 있고, 나중에 서버에서 메일 설정을 켜면 그때부터 메일이 갑니다. 서버가 메일을 보낼 수 있는지는 `ReminderMailer.isAvailable()`이 정합니다([`SettingsController.java` 84줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/src/main/java/com/planner/settings/SettingsController.java#L84)).

체크 상자 아래에는 "켜면 가입한 이메일로 일정 제목과 시간이 가요. 이메일 주소가 정말 내 것인지는 확인하지 않으니, 주소가 맞는지 먼저 확인해 주세요."가 있습니다(413줄). 가입할 때 이메일 소유를 확인하지 않아서, 남의 주소로 가입하고 메일을 켜면 그 사람에게 내 일정이 가기 때문입니다.

## 일정 고치기

내 캘린더의 일정 목록에 "고치기"가 있습니다. 누르면 그 줄이 고치는 칸으로 바뀝니다([`ScheduleEditForm.tsx` 14줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/frontend/src/ScheduleEditForm.tsx#L14)). 날짜, 시작·끝 시각, 제목, 알림, "나만 보기"를 바꿀 수 있습니다.

1. 저장을 누르면 [`CalendarPage.tsx` 296줄](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/frontend/src/CalendarPage.tsx#L296)의 `updateSchedule`이 302줄에서 `PUT /api/schedules/3`을 보냅니다. 서버는 04번 글의 그 주소이고, 검사 규칙도 일정 추가와 같습니다(제목 비면 안 됨, 끝이 시작보다 이르면 다음 날 등). 서버는 그 일정 줄을 잠그고 고칩니다([`CalendarService.java` 237줄](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/src/main/java/com/planner/calendar/CalendarService.java#L237)).
2. 성공하면 312줄: 이 달 화면에 계속 보이는 일정이면 목록에서 바꿔 끼우고, 다른 달로 옮겼으면 이 달 화면에서 뺍니다. "이 달 화면에 보이는 일정"에는 지난달 마지막 날 밤에 시작해 1일로 이어지는 일정도 들어갑니다([`dates.ts`의 `inMonthView`](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/frontend/src/dates.ts#L127), 04번 글의 밤샘 일정).
3. 324줄: 같은 달의 다른 날짜로 옮겼거나, 고른 날짜에 더는 보이지 않으면(전날부터 이어지던 일정을 자정 전에 끝나게 고침) 그 일정의 날짜를 골라서 바로 보이게 합니다. 전날부터 이어지는 줄에서 고쳤고 여전히 이어지면 고른 날짜에 그대로 둡니다. 이때 "요청을 보낼 때 보던 달"이 아니라 "지금 보고 있는 달"(`viewing`)과 비교합니다.
4. 고치는 동안에는 아래의 "일정 추가" 칸을 숨깁니다(465줄). 비슷한 칸 두 개가 같이 보이면 헷갈리기 때문입니다. 숨기기만 하므로 추가 칸에 써 두던 글자는 그대로 남습니다. 다른 날짜를 누르거나 다른 달로 넘어가면 고치는 칸이 닫힙니다.
5. 저장하는 동안에는 달 넘기기, 날짜 고르기, 입력 칸이 잠깁니다. 예전에는 12월 9일 일정을 고치고 답이 오기 전에 다음 달로 넘어가면, 늦게 온 답이 고른 날짜를 12월 9일로 되돌려서 "2027년 1월" 화면에서 넣은 일정이 12월 9일에 저장됐습니다(Codex 재현 3번, 08번 글).
6. 다른 탭에서 이미 지운 일정을 고치면 404("일정을 찾을 수 없습니다.")가 오고, 화면은 고치기 칸을 닫고 그 달을 다시 받아 옵니다.
7. 다른 탭이나 다른 기기에서 그사이 이 일정을 고쳤으면 409가 오고(아래 "낡은 고치기 칸"), 화면은 404 때와 똑같이 고치기 칸을 닫고 그 달을 다시 받아 온 뒤 "다른 화면에서 이 일정이 바뀌었어요. 아무것도 바꾸지 않았으니, 새로 불러온 내용을 확인한 뒤 다시 해 주세요."를 보여 줍니다(문장은 [`CalendarService.java` 241줄](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/src/main/java/com/planner/calendar/CalendarService.java#L241), 칸 닫기와 다시 받기는 [`CalendarPage.tsx` 193줄](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/frontend/src/CalendarPage.tsx#L193) `showError`).

알림 시각을 바꾸거나 시작 시각을 옮기면 05번 글에서 설명한 대로 새 시각에 다시 알립니다. 제목만 고치면 이미 보낸 알림을 또 보내지 않습니다.

### 낡은 고치기 칸 (독립 리뷰 B2·C1·D1·E1)

PC에 내 캘린더를 열어 둔 채 휴대폰에서 같은 일정의 "나만 보기"를 켰다고 해 봅시다. PC 화면은 저절로 다시 받아 오지 않으므로 그 일정이 아직 "나만 보기 꺼짐"으로 보입니다. 예전에는 여기서 PC로 그 일정의 시각만 바꿔 저장하면, 고치기 칸이 낡은 값(나만 보기 꺼짐)까지 통째로 보내서 일정이 다시 공유로 바뀌었습니다. 팀원에게는 숨겼던 제목이 다시 보였고, 휴대폰에서 바꾼 제목·시각·알림도 모르는 사이에 되돌아갔습니다.

그래서 일정마다 판 번호를 둡니다(04번 글). 고치기 칸은 열 때의 판 번호를 기억해 두었다가([`ScheduleEditForm.tsx` 23줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/frontend/src/ScheduleEditForm.tsx#L23)) 저장할 때 같이 보냅니다. 휴대폰이 먼저 고쳤으면 서버의 판 번호가 이미 1 올라가 있어서, PC의 저장은 아무것도 바꾸지 못하고 409가 됩니다. 같은 판 번호로 두 화면이 같은 순간에 저장해도 일정 줄을 잠근 채로 비교하므로 하나만 됩니다. 지우기도 같습니다. 낡은 화면에서 누른 "지우기"는 409가 되고, 다시 받아 온 내용을 본 뒤에 지울 수 있습니다.

고치기 요청에서 "나만 보기" 값이 빠지면 공유로 보지 않고 400("나만 보기를 켤지 끌지 다시 골라 주세요.")입니다. 예전에는 빠지면 공유로 바뀌었습니다. 일정을 새로 넣을 때는 빠지면 공유입니다(팀이 정한 기본값).

판 번호 칸(`schedules.revision`)은 운영 DB에 비어 있는(NULL) 칸으로 덧붙여지고, 비어 있으면 0으로 봅니다([`Schedule.java` 78줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/calendar/Schedule.java#L78)). 이 칸이 생기기 전에 넣은 일정도 그대로 고칠 수 있습니다.

## 휴대폰과 PC

설정 화면은 한 줄로 쌓이는 상자들이라 폭이 좁아도 그대로 읽힙니다. 라벨 관리의 버튼들은 480px보다 좁은 화면에서 늘 라벨 이름 아래 줄 오른쪽에 놓이게 했습니다(`App.css`의 `.label-actions`). 줄마다 버튼 자리가 들쭉날쭉하지 않게 하려는 것입니다. 색 고르기는 동그라미와 이름이 같이 있는 버튼이라 손가락으로 누르기 쉽고, 키보드의 방향키로도 고를 수 있습니다.

## 자동 테스트

| 테스트 | 확인하는 것 |
|---|---|
| `SettingsApiTests` | 설정 한 번에 받기(팀 이름 포함), 닉네임 규칙과 남에게 영향 없음, 비밀번호(틀린 지금 비밀번호, 짧은 새 비밀번호, 바꾼 뒤 예전 것으로 로그인 안 됨), 같은 지금 비밀번호로 동시에 두 번 바꾸면 하나만 성공(10번), 비밀번호·닉네임·이메일 알림을 동시에 바꿔도 셋 다 남음(10번), 틀린 지금 비밀번호는 한 회원당 5번까지(6번째는 맞아도 429, 맞히면 처음부터), 상황 바꾸기와 기본 라벨(겹치는 이름 건너뜀, 20개 제한), 쓰는 방식, 이메일 알림, 로그인·헤더 |
| `PasswordChangeLockTests` | 비밀번호 비교(BCrypt) 중에도 같은 회원의 닉네임 바꾸기가 기다리지 않음, 비교하는 사이 다른 탭이 비밀번호를 먼저 바꾸면 덮어쓰지 않음(409) |
| `LabelApiTests` | 만들기·고치기·지우기(붙인 날짜에서도 빠짐), 잘못된 이름·색, 같은 이름(대소문자 무시), 20개 제한, 남의 라벨 못 건드림, 순서 바꾸기와 잘못된 목록, 동시에 만들어도 규칙 지킴, 헤더 |
| `LabelStaleTests` | 옛 날짜 수로 지우기 409(지금 숫자를 줌, 아무것도 안 지움), 옛 이름·색으로 고치기 409, 옛 순서로 순서 바꾸기 409, 본 것을 안 보내면 400, 같은 값을 본 고치기 두 개가 동시에 저장하면 하나만(10번), 날짜 붙이기와 옛 숫자 지우기가 동시에 와도 본 적 없는 날짜가 지워지지 않음(10번), 남의 라벨 404 |

## 직접 해 보기

1. 메뉴 > 설정에서 닉네임을 바꾸고 메뉴로 돌아가면 "내 정보"에 새 닉네임이 보입니다.
2. 비밀번호 칸에 틀린 지금 비밀번호를 넣으면 "지금 비밀번호가 맞지 않습니다."가 보이고, 로그인은 풀리지 않습니다.
3. 상황을 바꾸면서 기본 라벨 더하기를 켜 두면 라벨 관리에 새 라벨이 붙습니다. 내 캘린더에 가면 라벨 고르기에도 보입니다.
4. 라벨 하나를 날짜에 붙인 뒤 설정에서 지우면, 확인 창에 날짜 수가 나오고 달력에서도 빠집니다.
5. 내 캘린더에서 일정의 "고치기"를 눌러 날짜를 다른 날로 바꾸면, 그 날짜가 골라지면서 일정이 옮겨 가 있습니다.

## 아직 없는 것

이메일 주소 바꾸기와 회원 탈퇴는 없습니다. 비밀번호를 잊었을 때 찾는 기능도 없습니다(메일을 실제로 보낼 수 있게 된 뒤에 생각할 일입니다).

</details>
