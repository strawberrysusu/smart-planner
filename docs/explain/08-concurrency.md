# 08. 동시에 일어나는 일 — 잠금과 늦은 응답

> 이 글의 `CalendarPage.tsx`·`MonthGrid.tsx`·`MonthNav.tsx`·`Schedule*.tsx`·`addForm.ts` 와 `src/` 바로 아래의 `DayLabelPicker.tsx` 는 앱에서 쓰지 않는 예전 화면이라 지웠어요(`ui/components/DayLabelPicker.tsx` 는 지금 화면의 다른 부품이에요). [CalendarPage.tsx 의 마지막 코드](https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/CalendarPage.tsx)에서 시작해 볼 수 있고, 아래 개발 기록의 줄 번호 링크는 각 설명을 쓸 때의 코드를 가리켜요. 지금 달력은 `PlannerApp.tsx` 에서 시작해요.

## 두 창에서 같은 일정을 고치면 어느 쪽이 남을까요?

‘팀 회의’를 만든 뒤 같은 계정으로 탭 A와 탭 B에서 각각 수정 창을 열었다고 생각해 봐요.
먼저 A에서 **나만 보기**를 켜고 저장했어요. B는 아직 공개 상태로 보고 있어요.
이때 B에서 제목을 ‘팀 회의 자료 준비’로 바꿔 저장하면 어떻게 해야 할까요?

B는 제목만 바꿨다고 생각하지만 서버에는 제목과 공개 여부가 함께 가요.
먼저 저장된 A의 변경을 지키려면, B가 **어떤 상태를 보고 고쳤는지** 알아야 해요.
여러 작업이 같은 시간대에 진행되며 서로 영향을 미치는 상황을 다루는 주제가 **동시성**이에요.

### 번호 세 개의 뜻을 구별해요

| 이름 | 무슨 질문에 답하나요? | 예시 |
| --- | --- | --- |
| `id` | 어떤 일정을 바꾸려고 하나요? | 17번 회의는 제목을 바꿔도 17번이에요. |
| `revision` | 어떤 버전의 내용을 보고 고쳤나요? | 방금 만든 일정은 0판이에요. 첫 수정이 저장되면 1판이 돼요. |
| `requestId` | 새 일정을 넣어 달라는 같은 부탁을 또 보냈나요? | 첫 저장의 답을 받지 못해 다시 보낼 때 같은 요청 번호를 쓸 수 있어요. |

### 먼저 저장한 한 건을 따라가요

링크에서 파일을 열고 Windows는 `Ctrl+F`, Mac은 `⌘F`로 이름을 찾아요. 여기서는 A의 요청이 먼저 처리됐다고 할게요.

1. [달력 화면](../../frontend/src/PlannerApp.tsx)에서 `editingRevision.current = saved.revision`을 찾아요. 수정 창을 열 때 본 번호를 보관해요. 두 창이 각각 0을 기억해요.
2. `handleSaveEvent`에서 `PUT`을 찾아요. 기존 값을 바꿔 달라는 요청이에요. A가 `/api/schedules/range/17`로 새 내용과 `revision` 값 0을 보내요.
3. [서버 창구](../../src/main/java/com/planner/calendar/CalendarController.java)의 `updateSchedule`이 입력을 확인한 뒤 [일정 처리 담당](../../src/main/java/com/planner/calendar/CalendarService.java)의 같은 이름을 가진 메서드를 불러요.
4. 서버가 회원과 일정을 보관하는 곳을 데이터베이스(DB)라고 해요. 표에서 한 건을 담은 줄을 행이라고 불러요. `lockUser`와 `lockMySchedule`이 회원과 일정의 행을 차례로 잠가요. 같은 줄에 잠금을 요청한 B는 A의 처리가 끝날 때까지 기다려요.
5. A가 보낸 0과 DB의 0은 같아요. [일정 객체](../../src/main/java/com/planner/calendar/Schedule.java)의 `update`가 ‘나만 보기’를 켜고 판 번호를 1로 올려요. 이 묶음 작업이 성공해 DB에 반영되면 잠금도 풀려요.
6. 이제 B의 요청이 DB를 보면 1판이에요. B가 보낸 0과 달라서 `schedule.getRevision() != revision`이 참이에요. `!=`는 ‘같지 않다’예요. 서버는 내용 변경 전에 멈추고 `409`와 `SCHEDULE_CHANGED`를 돌려줘요.
7. 달력 화면은 `reloadAfterChange`로 다시 읽기를 요청해요. 먼저 저장된 내용을 확인한 뒤 최신 일정에서 바꾸고 싶었던 제목만 다시 고쳐요.

**잠금이 있는데 왜 판 번호도 필요할까요?** 잠금 덕분에 A와 B가 한 번에 하나씩 처리돼요. 하지만 B가 오래된 내용을 보내 왔는지는 순서만으로 알 수 없어요. 잠금 안에서 현재 판과 보낸 판을 비교해야 B의 입력으로 A의 변경을 덮는 일을 막을 수 있어요.

### 기다리던 답이 늦게 왔을 때

- **새 일정을 추가한 뒤 답이 끊겼어요.** [요청 번호 관리](../../frontend/src/requestIds.ts)의 `pendingRequest`를 찾아요. 같은 시도를 기억하는 동안 같은 값을 다시 보내면 같은 번호를 써요. `CalendarService.createSchedule`은 이 회원의 해당 요청이 이미 처리됐다면 기존 일정을 찾아 돌려줘요. 새 요청으로 다시 만들면 중복될 수 있으니 먼저 달력을 확인해요.
- **12월을 눌렀다가 바로 1월로 바꿨어요.** `PlannerApp.tsx`의 `if (cancelled) return`을 찾아요. 이전 조회의 답이 더 늦게 도착해도 1월 화면에 낡은 12월 목록을 그리지 않도록 일찍 끝내요. 이미 보낸 서버 요청을 되돌린다는 뜻은 아니에요.

### 실제 자료를 바꾸지 않고 확인해요

1. IntelliJ에서 [ScheduleRevisionTests](../../src/test/java/com/planner/calendar/ScheduleRevisionTests.java)의 `twoSavesFromTheSameRevisionAtOnceOnlyOneWins` 옆 ▶를 눌러요. 같은 판으로 두 수정을 시작해 하나만 저장되고 다른 하나가 거절되는지 봐요.
2. [ScheduleRequestIdTests](../../src/test/java/com/planner/calendar/ScheduleRequestIdTests.java)의 `theSameRequestSentAgainGivesBackTheFirstSchedule`도 실행해요. 처음 생성은 201, 같은 부탁을 다시 보냈을 때는 200이에요. 두 응답의 일정 번호가 같고 DB에는 한 줄만 남아야 해요.
3. 첫 시험은 **같은 일정의 오래된 수정**을, 둘째 시험은 **같은 추가 요청의 재전송**을 다뤄요. 둘 다 요청이 두 번인데 왜 결과가 다른지 자기 말로 풀어 보면 돼요.

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

> **로그인 유지 업데이트:** 아래의 30분 만료 설명은 일반 세션 기준입니다. 새 로그인 화면에서 ‘이 기기에서 로그인 유지’를 켜면 일반 세션이 끝나더라도 같은 기기의 유효한 로그인 유지 쿠키로 복원합니다. 알림의 자동 조회만으로 장기 유효기간이 늘어나지는 않습니다. [현재 사용자 동작](../../README.md#로그인-유지)

1~9단계를 만들면서 자동 테스트, 진짜 MySQL, 브라우저로 하나씩 확인했습니다. 그런데 검산을 맡긴 Codex가 26가지 문제를 찾았고, 그중 다섯 가지는 "다른 계정에 일정이 저장된다", "엉뚱한 팀이 지워진다"처럼 데이터가 잘못 저장되거나 지워지는 큰 문제였습니다.

우리 확인이 놓친 까닭은 하나였습니다. 요청을 언제나 "하나 보내고, 답이 오면 다음 것" 순서로만 보냈습니다. Codex는 세 가지 방법으로 그 순서를 일부러 흔들었습니다.

| Codex가 한 일 | 실제로는 언제 생기나 |
|---|---|
| 같은 요청 두 개를 같은 순간에 보내기 | 버튼을 빠르게 두 번 누름, 휴대폰과 PC에서 동시에 바꿈, 서버의 1분 작업과 사람이 겹침 |
| 서버 답을 일부러 몇 초 늦추기 | 느린 와이파이, 서버가 바쁨 |
| 같은 브라우저에 탭 두 개 띄우기 | 한 컴퓨터를 둘이 쓰거나, 다른 탭에서 다른 계정으로 로그인함 |

이 글은 Codex가 문제를 재현한 순서를 그대로 따라가면서, 왜 그런 일이 생겼고 어떻게 막았는지를 설명합니다. 파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드가 열립니다.

## 1. 같은 줄을 두 요청이 같은 순간에 바꿀 때

### 무엇이 문제였나: 사라진 닉네임

Codex의 재현: 설정에서 비밀번호 바꾸기와 닉네임 바꾸기를 같은 순간에 보냅니다. 둘 다 "성공"이라고 답하는데, 다시 읽어 보면 닉네임이 옛 이름 그대로입니다.

서버가 무언가를 바꿀 때는 "DB에서 그 줄을 읽고 → 자바에서 값을 바꾸고 → 줄을 다시 저장"합니다. 그리고 우리가 쓰는 JPA(Hibernate)는 저장할 때 바뀐 칸만이 아니라 그 줄의 모든 칸을 다시 씁니다. 두 요청이 겹치면 이렇게 됩니다.

| 때 | 비밀번호 바꾸기 | 닉네임 바꾸기 |
|---|---|---|
| 0.00초 | 회원 줄을 읽음 (닉네임 "처음") | |
| 0.01초 | 비밀번호 비교·새 해시 계산 시작 (BCrypt, 0.1초쯤) | 회원 줄을 읽음 → 닉네임을 "새이름"으로 저장, 끝 |
| 0.12초 | 0.00초에 읽어 둔 줄 전체를 새 비밀번호와 함께 저장 (닉네임 칸에는 "처음") | |
| 결과 | 비밀번호는 바뀌었고, 닉네임은 "처음"으로 되돌아감 | |

같은 까닭으로 "같은 지금 비밀번호로 바꾸기를 동시에 두 번" 보내면 둘 다 성공했습니다. 두 요청 모두 바뀌기 전의 비밀번호와 비교했기 때문입니다. 차례대로였다면 두 번째는 "지금 비밀번호가 맞지 않습니다."여야 합니다.

### 고친 방법: 줄 잠금

줄을 읽을 때 "잠그고" 읽습니다. 도서관 책처럼, 먼저 빌려 간 사람이 돌려줄 때까지 다음 사람은 기다립니다. 코드에서는 [`UserRepository.java` 25줄](https://github.com/strawberrysusu/smart-planner/blob/9040c63b0bdc6a412e85339e2529bfb080ceb596/src/main/java/com/planner/user/UserRepository.java#L25)의 `findByIdForUpdate`이고, DB에는 `SELECT ... FOR UPDATE`라는 문장으로 갑니다. 잠금은 그 일(트랜잭션)이 끝나면 저절로 풀립니다.

| 때 | 비밀번호 바꾸기 | 닉네임 바꾸기 |
|---|---|---|
| 0.00초 | 잠그지 않고 읽어서 BCrypt 계산 (비교·새 해시) | |
| 0.01초 | 계산 중 | 회원 줄을 잠그고 읽음 → 닉네임을 "새이름"으로 저장, 잠금을 풂 |
| 0.20초 | 이제 잠그고 읽음 (닉네임 "새이름"이 들어간 줄). 해시가 계산 전과 같은지 보고 새 해시만 넣어 저장 | |
| 결과 | 둘 다 남음 | |

설정에서 회원 줄을 바꾸는 메서드는 이제 전부 잠근 다음에 읽고 저장합니다([`SettingsService.java` 160줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/settings/SettingsService.java#L160)의 `lockUser`). 닉네임, 비밀번호, 상황, 쓰는 방식, 이메일 알림이 모두 같은 줄을 쓰기 때문입니다. 설문(`SurveyService`)과 라벨 바꾸기(`LabelService.java` 59, 74, 94, 118줄)는 예전부터 이렇게 했습니다.

여기서 한 가지가 중요합니다. **잠근 다음에 읽어야 합니다.** 잠그기 전에 읽어 둔 값은 앞 사람이 바꾸기 전의 값일 수 있습니다. 그래서 모든 메서드가 잠근 뒤에 필요한 것을 읽습니다.

비밀번호 바꾸기만은 무거운 BCrypt 계산(0.1초쯤 두 번)을 잠그기 전에 합니다. 처음에는 계산까지 잠근 채로 했는데, 그러면 한 계정이 동시에 여러 번 보낼 때 요청마다 DB 연결을 쥐고 잠금을 기다려서, 운영 서버의 DB 연결 5개가 다 묶이고 다른 사람들의 요청까지 멈췄습니다(독립 리뷰 B5). 대신 잠근 뒤에 "저장된 해시가 계산할 때 확인한 해시와 글자까지 같은지"를 봅니다([`SettingsService.java` 93줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/settings/SettingsService.java#L93)). 그사이 다른 탭이 비밀번호를 먼저 바꿨으면 해시가 달라서 바꾸지 않고 409로 답합니다. 같은 지금 비밀번호로 동시에 두 번 보내도 여전히 하나만 됩니다.

### 같은 방법을 쓴 곳

**팀 들어가기·나가기** (Codex 2번, 10번). 마지막 팀원이 나가는 순간에 누가 초대 코드로 들어오면, 예전에는 나가기가 팀을 지운 직후에 들어가기가 그 팀의 팀원 줄을 만들어서 "지워진 팀에 들어간 줄"이 남았습니다. 마지막 두 사람이 같은 순간에 나가면, 서로 상대가 아직 남은 것으로 보고 둘 다 팀을 지우지 않아 "팀원 0명인 팀"이 남았습니다. 지금은 들어가기와 나가기가 둘 다 그 팀 줄을 번호로 잠급니다([`TeamRepository.java` 24줄](https://github.com/strawberrysusu/smart-planner/blob/ba4afab55fbc674bc57a09cd3f4a157aa79d1571/src/main/java/com/planner/team/TeamRepository.java#L24)). 그래서 같은 팀에 대한 일은 하나씩 차례로 처리됩니다. 들어가기는 처음에 초대 코드로 찾으면서 잠갔는데, 그러면 MySQL에서 "초대 코드 색인 → 팀 줄" 순서로 잠그게 되어, "팀 줄 → (팀을 지울 때) 초대 코드 색인" 순서로 잠그는 마지막 팀원의 나가기와 서로 기다리다 멈췄습니다(교착, 독립 리뷰 B3). MySQL이 한쪽을 실패시켜서 500이 났습니다. 내 PC의 MySQL에서 두 연결로 그 순서를 그대로 해 보면 들어가기 쪽이 `ERROR 1213 Deadlock`을 받았습니다. 지금은 코드로 팀 번호만 찾고(잠그지 않음) 번호로 잠가서, 같은 실험에서 들어가기가 나가기를 기다렸다가 "팀 없음"(404)으로 끝납니다. 그래도 잠금이 겹쳐 DB가 요청을 실패시키면 500 대신 409("다른 요청과 겹쳐서 처리하지 못했습니다. 잠시 후 다시 해 주세요.")로 답합니다(`LockConflictAdvice.java`).

| 같은 순간에 온 요청 | 먼저 처리된 쪽 | 결과 |
|---|---|---|
| 마지막 팀원 나가기 + 새 사람 들어가기 | 나가기 | 팀이 지워지고, 들어가기는 "초대 코드를 찾을 수 없습니다"(404) |
| 마지막 팀원 나가기 + 새 사람 들어가기 | 들어가기 | 새 사람이 들어온 뒤 나가기 → 팀은 남고 팀원 1명 |
| 마지막 두 사람 나가기 | 어느 쪽이든 | 뒤에 처리된 쪽이 "남은 사람 0명"을 보고 팀을 지움 |

**날짜에 라벨 붙이기 ↔ 설정에서 그 라벨 지우기** (Codex 8번). 붙이기가 "내 라벨이 맞다"고 확인한 다음, 저장하기 전에 그 라벨이 지워지면 지워진 라벨을 가리키는 날짜가 남았습니다. 지금은 둘 다 같은 회원 줄을 먼저 잠급니다([`CalendarService.java` 87줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/calendar/CalendarService.java#L87), [`LabelService.java` 94줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/label/LabelService.java#L94)). 지우기가 먼저면 붙이기는 "라벨을 다시 골라 주세요."가 되고, 붙이기가 먼저면 지우기가 그 날짜에서도 라벨을 뺍니다.

**일정 고치기 ↔ 1분 알림 작업** (Codex 9번). 이것도 "줄 전체를 다시 쓰기" 문제였습니다. 고치기가 일정을 읽은 뒤 알림 작업이 "처리했다"(`reminded_at`)를 남기고, 고치기가 처음 읽어 둔 "처리 안 함"으로 줄 전체를 다시 쓰면 표시가 지워져서, 1분 뒤 작업이 같은 일정을 또 알렸습니다. 지금은 고치기와 지우기가 그 일정 줄을 잠그고 합니다([`ScheduleRepository.java` 48줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/calendar/ScheduleRepository.java#L48)). 알림 작업의 저장은 고치기가 끝날 때까지 기다렸다가 바뀐 뒤의 값을 보고 판단합니다.

### 잠금 말고 쓰는 두 가지

**조건이 붙은 UPDATE.** 알림 작업은 일정을 잠그지 않고, [`ScheduleRepository.java` 73줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/calendar/ScheduleRepository.java#L73)의 `markReminded`처럼 "아직 표시가 없고 알릴 시각이 읽은 때와 같을 때만 표시하라"는 조건을 붙여 저장합니다. DB는 같은 줄을 한 번에 하나씩만 고치므로 두 작업이 겹쳐도 "바뀐 줄 1"을 받는 쪽은 하나뿐이고, 그쪽만 알림을 만듭니다. 알림 읽음 처리([`NotificationRepository.java` 35줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/notification/NotificationRepository.java#L35))도 "내 알림이고 아직 안 읽은 것"이라는 조건이 붙어 있어서 몇 번을 보내도 결과가 같습니다.

**DB의 "중복 금지" 약속(유일 제약).** 같은 이메일로 두 사람이 같은 순간에 가입하면, 둘 다 "아직 없는 이메일"을 확인하고 저장하러 갑니다. 이때 DB가 둘째 줄을 거절합니다. 가입은 거절당하면 그 이메일이 정말 있는지 다시 보고, 있으면 409("이미 가입된 이메일입니다.")로 답합니다([`AuthController.java` 75줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/auth/AuthController.java#L75)). 다른 까닭으로 거절당한 것이면(예: 칸 길이) 예외를 그대로 던져서 서버 기록에 진짜 원인이 남게 했습니다. 예전에는 무엇에 걸리든 "이미 가입된 이메일"이라고 답했습니다(Codex 13번).

## 2. 답이 늦게 올 때

화면은 요청을 보내고 답을 기다리는 동안에도 계속 움직입니다. 사람이 다른 달로 넘어가거나 다른 화면으로 갈 수 있습니다. 그러면 늦게 온 답은 "보낼 때의 화면"을 기준으로 한 것인데, 지금 화면은 이미 다릅니다.

### 1월 화면인데 12월에 저장됨 (Codex 3번)

| 순서 | 일 |
|---|---|
| 1 | 12월 화면에서 12월 9일 일정을 고치고 "저장" (답이 3초 늦게 옴) |
| 2 | 답이 오기 전에 "다음 달"을 누름 → 화면은 2027년 1월 |
| 3 | 저장 답이 옴. 예전 코드는 "보낼 때의 달(12월)"과 비교해서 "같은 달이네" 하고 고른 날짜를 12월 9일로 바꿈 |
| 4 | 화면 제목은 2027년 1월인데 고른 날짜는 12월 9일. 여기서 "일정 추가"를 누르면 12월 9일에 저장됨 |

고친 방법은 두 가지입니다.

- 저장하는 동안(`busy`, [`CalendarPage.tsx` 29줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/frontend/src/CalendarPage.tsx#L29))에는 달 넘기기, 날짜 고르기, 입력 칸을 모두 잠급니다(274줄, 305줄). 답이 오기 전에는 화면이 바뀌지 않으니 엇갈릴 일이 없습니다. 저장은 보통 0.1초 안에 끝나므로 쓰는 사람은 거의 느끼지 못합니다.
- 그래도 만약을 위해, 답을 처리할 때 "보낼 때의 달"이 아니라 "지금 보고 있는 달"(`viewing`, 36줄)과 비교합니다.

### 하나 넣었는데 두 개 보임 (Codex 6번)

일정을 넣고 답이 늦는 사이 다음 달로 갔다가 돌아오면, 돌아올 때 달을 새로 받아 오면서 새 일정이 이미 들어 있습니다. 그 뒤 늦게 온 "추가 성공" 답이 같은 일정을 한 번 더 목록에 넣어서 두 개로 보였습니다. 그사이 새로 쓰던 제목도 늦은 답이 지웠습니다. 지금은 위의 잠금으로 달을 넘길 수 없고, 같은 번호의 일정이 이미 있으면 바꿔 넣으며(192줄), 칸은 그 추가가 성공했을 때만 비웁니다(186줄 `finishAdd`, 04번 글).

### 로그인 기다리는 중 가입 화면으로 감 (Codex 14번)

로그인 답을 기다리는 동안 "처음이면 회원가입"을 누르면 가입 화면으로 넘어갔다가, 늦게 온 로그인 성공이 가입 화면을 갑자기 없앴습니다. 지금은 보내는 동안 그 버튼을 막습니다([`LoginForm.tsx` 66줄](https://github.com/strawberrysusu/smart-planner/blob/9040c63b0bdc6a412e85339e2529bfb080ceb596/frontend/src/LoginForm.tsx#L66), 가입 화면은 [`SignupForm.tsx` 91줄](https://github.com/strawberrysusu/smart-planner/blob/9040c63b0bdc6a412e85339e2529bfb080ceb596/frontend/src/SignupForm.tsx#L91)).

### 로그아웃했는데 화면이 다시 로그인 상태로 (Codex 20번)

설정에서 닉네임 저장을 누르고, 답이 오기 전에 메뉴로 가서 로그아웃합니다. 그 뒤 늦게 온 "닉네임 저장 성공" 답이 App에 "회원 정보가 바뀌었다"고 알려서, 로그인 화면이 다시 달력 화면으로 바뀌었습니다(다음 요청이 401을 받을 때까지).

지금은 두 겹으로 막습니다.

- `api.ts`는 요청을 보낼 때 "이 탭이 몇 번 회원의 화면인지"를 적어 두고(207줄), 답이 왔을 때 그사이 이 탭이 로그아웃했거나 다른 계정으로 바뀌었으면 그 답을 쓰지 않습니다(251줄).
- App은 회원 정보가 바뀌었다는 알림을 지금 보여 주는 회원과 번호가 같을 때만 받아들입니다([`App.tsx` 226줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L226)).

### 성공인데 내용이 이상함 (Codex 12번)

화면 서버의 `/api` 연결 설정이 틀리면, API 대신 화면 파일(HTML)이 "200 성공"으로 올 수 있습니다. 예전에는 200이면 무조건 성공으로 봐서 가입이 되지 않았는데도 "가입이 완료되었습니다"가 떴습니다. 지금은 성공 번호인데 내용이 JSON이 아니면 실패로 보고([`api.ts` 269줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/api.ts#L269)) "서버 응답을 이해하지 못했습니다."를 보여 줍니다. 내용이 원래 없는 성공(204)은 그대로 성공입니다.

### 답이 아예 오지 않음 (독립 리뷰 C15)

지하철처럼 연결이 멈추는 곳에서는 요청을 보냈는데 답도, 끊겼다는 소식도 오지 않은 채 몇 분이 갈 수 있습니다. 예전 `api.ts`는 기다리는 시간에 끝이 없어서, 그동안 저장 중(`busy`)으로 잠긴 달력은 달 넘기기, 날짜, 라벨, 고치기·지우기를 아무것도 누를 수 없었습니다.

지금은 20초([`api.ts` 75줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/api.ts#L75)) 안에 답을 다 받지 못하면 요청을 멈추고(228줄) 실패로 끝냅니다(242~243줄). 화면에는 "응답이 너무 늦어서 기다리기를 멈췄어요. 저장하던 중이었다면 새로고침해서 저장됐는지 확인한 뒤 다시 해 주세요."가 뜨고 잠금이 풀립니다. 멈춘 것은 화면의 기다리기일 뿐이라 서버는 그 요청을 이미 저장했을 수도 있습니다. 그래서 곧바로 다시 누르라고 하지 않고 먼저 확인하라고 안내합니다. 자동 테스트(`frontend/tests/api.test.ts`의 C15 테스트)는 답을 주지 않는 가짜 서버로 이것을 확인합니다.

### 직접 늦춰 보기

Codex가 쓴 방법을 그대로 해 볼 수 있습니다. 화면을 열고 F12 > Console 에 아래 한 줄을 붙여 넣으면, 일정 고치기(PUT) 요청만 3초 늦게 서버로 갑니다. 그 3초 동안 "다음 달"을 눌러 보면 눌리지 않는 것을 볼 수 있습니다. 새로고침하면 원래대로 돌아옵니다.

```js
const o = window.fetch; window.fetch = async (u, i) => { if (String(u).includes('/api/schedules') && i && i.method === 'PUT') await new Promise(r => setTimeout(r, 3000)); return o(u, i) }
```

## 3. 탭 두 개가 같은 로그인을 쓸 때

같은 브라우저(같은 창)의 탭들은 로그인 번호표(쿠키)를 같이 씁니다. 반면 화면이 기억하는 값(지금 누구인지, 받아 둔 달력)은 탭마다 따로입니다. 이 차이에서 Codex의 첫 번째 문제가 나왔습니다.

| 순서 | 탭 A | 탭 B |
|---|---|---|
| 1 | Alpha로 로그인, 달력을 열어 둠 | |
| 2 | | 같은 사이트를 엶 (Alpha로 보임) → 로그아웃 → Beta로 로그인. 쿠키는 이제 Beta의 번호표 |
| 3 | 화면은 여전히 Alpha의 달력. "일정 추가"를 누름 | |
| 결과 | 서버는 쿠키(Beta)를 보고 Beta의 달력에 저장 | |

탭 A에서 로그아웃을 누르면 Beta가 로그아웃됐습니다. 1분마다 도는 종 버튼 요청은 Beta로 로그인돼 있으니 계속 성공(200)이라서 "로그인이 풀렸다"로도 알아챌 수 없었습니다.

지금은 세 겹으로 막습니다.

| 겹 | 하는 일 | 코드 |
|---|---|---|
| 다른 탭에 알리기 | 로그인·로그아웃을 하면 같은 브라우저의 다른 탭에 "로그인 상태가 바뀌었다"고 알림. 알림을 받은 탭은 지금 누구인지 다시 묻고 그 계정 화면으로 바뀜 | [`App.tsx` 169줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L169) (`BroadcastChannel`) |
| 탭이 다시 보일 때 확인 | 다른 탭을 보다가 이 탭으로 돌아오면 지금 누구인지 다시 물음 | [`App.tsx` 180줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L180) |
| 마지막 방어선 | 모든 요청에 "나는 몇 번 회원의 화면"(`X-Planner-User`)을 실어 보냄. 서버의 문지기 3이 세션의 회원과 다르면 아무것도 하지 않고 409 `ACCOUNT_CHANGED` | [`api.ts` 218줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/api.ts#L218), [`AccountMatchInterceptor.java` 26줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/config/AccountMatchInterceptor.java#L26) |

409를 받은 화면은 [`App.tsx` 102줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L102)의 `recheckAccount`로 지금 누구인지 다시 묻고, 다른 계정이면 그 계정의 화면으로 새로 그립니다. 343줄의 `key={me.id}` 덕분에 계정이 바뀌면 달력, 팀, 메뉴, 종이 처음부터 다시 만들어져서 예전 계정의 데이터가 하나도 남지 않습니다. 화면 위쪽에는 "다른 탭에서 Beta 계정으로 로그인해서, 이 탭도 Beta 계정 화면으로 바꿨어요."가 뜹니다(127줄).

이 탭의 로그아웃도 문지기 3을 지납니다. 탭 A가 Alpha의 화면인데 쿠키가 Beta 것이면 로그아웃은 409로 막히고, 화면만 Beta로 다시 맞춥니다. 모르는 사이에 Beta를 로그아웃시키지 않습니다.

"알리기"는 오래된 브라우저에는 없을 수 있고, "다시 보일 때 확인"은 탭을 오가야 일어납니다. 그래서 진짜 지킴이는 세 번째 겹입니다. 아무것도 하지 않고 기다리기만 해도 종 버튼의 1분 조회가 409를 받으므로 60초 안에 알아챕니다(확인했을 때 35초).

같은 브라우저에서 두 계정을 동시에 써야 하면(팀 기능 시험 등) 일반 창과 시크릿 창에 각각 로그인합니다. 시크릿 창은 쿠키를 따로 씁니다.

### 옛 화면에서 누르기: 엉뚱한 팀 지우기 (Codex 2번)

탭 두 개가 같은 계정일 때도 화면이 낡을 수 있습니다. 화면 1에 X팀을 열어 둔 채 화면 2에서 X팀을 나가고 Y팀을 새로 만든 뒤, 화면 1에서 "팀에서 나가기"를 누르면, 예전에는 "지금 내 팀"인 Y팀에서 나가졌고 마지막 한 명이라 Y팀이 지워졌습니다.

지금은 나가기에 "화면이 보고 있던 팀 번호"를 같이 보냅니다. 서버는 그 팀 줄을 잠근 뒤 지금 내 팀과 같은지 보고, 다르면 409("팀 정보가 바뀌었습니다. 다시 확인해 주세요.")로 아무것도 하지 않습니다([`TeamService.java` 120줄](https://github.com/strawberrysusu/smart-planner/blob/8dd94341c6a7ff5e5600c1424413103f1fd9e672/src/main/java/com/planner/team/TeamService.java#L120)). 화면은 내 팀을 다시 받아 와 Y팀을 보여 줍니다. 팀 달력을 받을 때도 서버가 "어느 팀의 달력인지"를 같이 보내서, 화면이 보여 주던 팀과 다르면 다시 받아 옵니다.

비슷하게, 다른 탭에서 지운 라벨이나 일정을 이 탭에서 누르면 400·404와 함께 그 화면의 목록을 다시 받아 옵니다.

### 옛 화면에서 누르기: 숨긴 일정이 다시 보임 (독립 리뷰 B2·C1·D1·E1)

Codex 검산 뒤에 한 번 더 받은 독립 리뷰에서, 낡은 화면이 "지워진 것"은 알아채지만 "바뀐 것"은 모른다는 점이 나왔습니다. 화면 1에 내 캘린더를 열어 둔 채 화면 2에서 일정의 "나만 보기"를 켜고, 화면 1에서 그 일정의 시각만 바꿔 저장하면, 화면 1이 보낸 낡은 값(나만 보기 꺼짐)으로 일정 전체가 덮여서 팀원에게 숨겼던 제목이 다시 보였습니다. 일정 줄 잠금은 두 저장을 차례로 처리할 뿐, 뒤의 저장이 낡은 값에서 시작했다는 것은 모릅니다.

지금은 일정마다 판 번호가 있고, 고치기·지우기는 화면이 받은 판 번호를 같이 보냅니다. 서버는 일정 줄을 잠근 뒤 판 번호를 비교해서 다르면 409로 아무것도 바꾸지 않습니다([`CalendarService.java` 224줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/calendar/CalendarService.java#L224)). 화면은 고치기 칸을 닫고 그 달을 다시 받아 옵니다. 자세한 것은 06번 글의 "낡은 고치기 칸"에 있습니다.

| 순서 | 고치기 전 | 고친 뒤 |
|---|---|---|
| 화면 2: "나만 보기" 켜고 저장 | 200, 팀원에게 "비공개 일정" | 200, 판 번호 0 → 1 |
| 화면 1(낡음): 시각만 15:00으로 바꿔 저장 | 200, 나만 보기가 꺼지고 팀원에게 제목이 보임 | 409, 고치기 칸이 닫히고 다시 받아 온 목록에 "나만 보기" 표시 |
| 팀원의 팀 캘린더 | "산부인과 진료" 15:00 | "비공개 일정" 14:00 |

## 보호 수단 표

데이터를 바꾸는 모든 길이 무엇으로 지켜지는지 한 줄씩 적었습니다. 이 표에 없는 길로는 데이터가 바뀌지 않습니다. 모든 `/api` 요청은 이 표의 보호에 더해 문지기 1(바꾸는 요청의 헤더), 문지기 2(로그인), 문지기 3(화면의 회원 = 세션의 회원)을 먼저 지납니다. 가입과 로그인은 문지기 2·3을, 지금 누구인지 묻는 `GET /api/auth/me`는 문지기 3을 건너뜁니다. "세션 회원만"은 회원 번호를 화면에서 받지 않고 세션에서만 꺼낸다는 뜻입니다.

| 주소 (하는 일) | 바꾸는 표 | 보호 수단 | 확인한 자동 테스트 |
|---|---|---|---|
| `POST /api/auth/signup` | users (새 줄) | 유일 제약(email) + 걸리면 정말 있는지 다시 확인 | `SignupConflictTests` (같은 이메일 4개 동시 → 201 하나) |
| `POST /api/auth/login`, `logout` | 세션, 로그인 시도 기록(메모리) | 시도 기록은 한 번에 하나씩(`synchronized`), 로그아웃은 문지기 3 | `LoginAttemptLimiterTests`, `AccountMatchApiTests` |
| 모든 `/api` 요청의 문지기 2 (세션 끝내기) | 세션 | 30분 동안 사람이 아무것도 안 했거나 로그인 판 번호가 DB와 다르면 세션을 지움. 비밀번호를 바꾸는 세션은 "곧 바뀔 번호"도 맞는 것으로 봄 | `SessionEndTests`, `SessionIdleServerTests` (진짜 톰캣, 유지 시간 3초) |
| `POST /api/survey` | users, labels | 회원 줄 잠금 + 이미 마쳤으면 아무것도 바꾸지 않고 409 | `SurveyApiTests` (두 번째 설문 409) |
| `PUT /api/settings/nickname, password, situation, use-type, email-notify` | users (situation 은 labels 도) | 회원 줄 잠금. 비밀번호는 BCrypt 를 잠그기 전에 하고, 잠근 뒤 확인한 해시와 같은지 비교(다르면 409) + 틀린 시도 15분에 5번. 기본 라벨 더하기는 같은 이름을 DB에도 물어보고, 그래도 유일 제약에 걸리면 409 | `SettingsApiTests` (동시 바꾸기 10번씩), `PasswordChangeLockTests` |
| `POST /api/labels`, `PUT /api/labels/{id}`, `PUT /api/labels/order` | labels | 회원 줄 잠금 + 유일 제약(회원, 이름) + 고치기는 화면이 본 이름·색, 순서는 화면이 본 순서와 비교(다르면 409) | `LabelApiTests`, `LabelStaleTests` (같은 값을 본 고치기 두 개 동시 10번 → 하나만) |
| `DELETE /api/labels/{id}` | labels, day_labels | 회원 줄 잠금 + 잠근 뒤 붙은 날짜 수를 다시 세어 화면이 본 수와 비교(다르면 409 와 지금 수) | `LabelApiTests`, `LabelStaleTests` (날짜 붙이기와 동시 10번), `CalendarApiTests` |
| `PUT`·`DELETE /api/day-labels/{date}` | day_labels | 회원 줄 잠금 + 유일 제약(회원, 날짜) + 화면이 그 날짜에 보던 라벨과 비교(다르면 409) | `CalendarApiTests` (라벨 지우기와 동시 40번), `DayLabelStaleTests` (같은 날짜를 두 화면이 동시에 바꾸기 10번 → 하나만) |
| `POST /api/schedules` | schedules (새 줄) | 세션 회원만 + 회원 줄 잠금 뒤 하루 50개·모두 5000개 세기 + 알릴 시각이 지난 알림은 400 + 같은 요청 번호면 먼저 만든 일정을 돌려줌(유일 제약(회원, 요청 번호)) | `CalendarApiTests`, `ScheduleLimitTests` (같은 날 동시 10개 → 5개만), `ScheduleRequestIdTests` (같은 번호 동시 10번 → 1개), `ReminderServiceTests` |
| `PUT`·`DELETE /api/schedules/{id}` | schedules | (고치기는 회원 줄 먼저) 일정 줄 잠금 + 내 일정만 + 잠근 뒤 판 번호 비교(다르면 409) | `ReminderServiceTests` (알림 작업과 동시 40번), `ScheduleRevisionTests` (낡은 화면, 같은 판 번호로 동시 저장 20번) |
| 1분 알림 작업 | schedules.reminded_at, notifications (새 줄) | 조건이 붙은 UPDATE (표시가 없을 때만) | `ReminderServiceTests` (작업 두 개 동시) |
| `POST /api/notifications/read` | notifications.read_at | 조건이 붙은 UPDATE (내 것, 안 읽은 것, 보여 준 번호만) | `NotificationApiTests` |
| `POST /api/teams` | teams, team_members | 유일 제약(팀원 줄의 회원, 초대 코드) | `TeamApiTests` |
| `POST /api/teams/join` | team_members | 이미 팀에 있으면 409(코드 보기 전), 코드로 팀 번호를 찾은 뒤 팀 줄을 번호로 잠금 + 유일 제약(팀원 줄의 회원) + 틀린 코드 회원당·IP당 15분에 10번·50번 | `TeamApiTests` (마지막 사람 나가기와 동시 15번), `TeamJoinLimitTests` |
| `POST /api/teams/leave` | team_members, teams | 팀 줄 잠금 + 화면이 보던 팀 번호와 비교 | `TeamApiTests` (두 사람 동시 15번, 옛 화면) |
| `GET /api/teams/me` (지워진 팀을 가리키는 줄 정리) | team_members | 세션 회원만. 위의 잠금 뒤로는 생기지 않는 줄이라 안전장치로만 둠 | `TeamApiTests` |
| 서버를 켤 때 기본 라벨 채우기 | preset_labels | 서버가 켜질 때 한 번, 표가 비어 있을 때만 | `SurveyApiTests` |
| `POST /api/recommend/start`, `POST /api/interview/start` (처음 한 번 기본 목록 복사, 09·10번 글) | preset_copies, recommend_categories, recommend_items, interview_questions (새 줄) | 회원 줄 잠금 + "받았다" 표시 + 유일 제약(회원, 종류) | `RecommendApiTests`, `InterviewApiTests` (동시 4번 → 한 번만 복사) |
| `POST /api/recommend/categories/{id}/items`, `DELETE /api/recommend/items/{id}` | recommend_items | 회원 줄 잠금 + 유일 제약(목록, 이름) | `RecommendApiTests` (30개 앞에서 동시 4개) |
| `POST /api/interview/questions`, `DELETE /api/interview/questions/{id}` | interview_questions | 회원 줄 잠금 + 유일 제약(회원, 질문) + 지우기는 화면이 본 답의 판 번호와 비교(다르면 409) | `InterviewApiTests` (50개 앞에서 동시 4개), `InterviewDeleteRevisionTests` (같은 번호로 답 저장과 지우기 동시 8번 → 하나만) |
| `PUT /api/interview/questions/{id}/answer` | interview_questions.answer | 회원 줄 잠금 + 판 번호 비교 (읽어 간 번호와 다르면 409, 10번 글) | `InterviewApiTests` (같은 판 번호로 동시 저장 10번 → 매번 하나만) |
| `POST /api/interview/questions/{id}/practice` | interview_questions.practice_count | 회원 줄 잠금 | `InterviewApiTests` (동시 5번 → 5번 다 셈) |
| `POST /api/goals`, `PUT /api/goals/{id}/done`, `DELETE /api/goals/{id}` | goals | 회원 줄 잠금 + 유일 제약(회원, 이름) | `GoalApiTests` (20개 앞에서 동시 4개, 다 했음+지우기 동시 10번) |
| 서버를 켤 때 기본 추천 항목·면접 질문 채우기 | preset_recommend_items, preset_interview_questions | 서버가 켜질 때 한 번, 표가 비어 있을 때만 | `RecommendApiTests`, `InterviewApiTests` |
| `GET /api/auth/alive` (글을 쓰는 동안 "아직 쓰고 있어요") | 세션의 "마지막으로 한 시각" | 문지기 셋을 그대로 지남. 데이터는 바꾸지 않음 | `KeepAliveTests` |

화면 쪽에서 지키는 것도 두 가지 늘었습니다. 하나, 401을 받으면 바로 로그아웃시키지 않고 "나 누구야"(`/api/auth/me`)를 한 번 더 묻습니다(`api.ts` 의 `checkLoginAgain`). 같은 계정이 로그인해 있으면 그 요청을 한 번만 다시 보냅니다. 비밀번호를 바꾸는 순간 서버가 번호표를 바꾸는데, 그때 같은 브라우저의 다른 탭이 옛 번호표로 보낸 요청이 401을 받아 그 탭이 로그아웃되던 일을 막습니다(독립 리뷰 C14). 401은 문지기가 컨트롤러 전에 돌려보낸 답이라 다시 보내도 두 번 저장되지 않습니다. 둘, 내 캘린더는 같은 달을 다시 받아 오는 동안에도 화면을 그대로 두는데, 그사이 무언가를 바꾸면(라벨 붙이기 등) 그 전에 보낸 받아 오기의 답은 버리고 바꾸기가 끝난 뒤 다시 받아 옵니다(`CalendarPage.tsx` 의 `startChange`·`finishChange`). 바꾸기 전에 읽힌 옛 달이 방금 바꾼 화면을 덮지 않게 하려는 것입니다.

잠그는 순서도 정해 두었습니다. 두 일이 서로 상대가 잠근 줄을 기다리면 둘 다 영원히 멈추기 때문입니다(교착). 회원 줄을 잠그는 일은 회원 줄 하나만, 일정 넣기·고치기는 회원 줄 → 일정 줄, 팀 일은 언제나 팀 줄을 번호로 먼저 잠그고 그다음 팀원 줄을 바꿉니다. 거꾸로 잠그는 곳은 없습니다. 1분 알림 작업은 일정 줄만 건드립니다.

## 어떻게 확인했나

고치기 전 코드와 고친 뒤 코드에 같은 방법을 써서 셌습니다. 서버 쪽은 스레드 여러 개를 출발선에 세워 두고 한꺼번에 출발시키는 자동 테스트(`support/Together.java`)로, 화면 쪽은 위의 "직접 늦춰 보기"와 탭 두 개로 했습니다.

| Codex 항목 | 고치기 전 | 고친 뒤 |
|---|---|---|
| 4. 비밀번호와 닉네임을 동시에 바꿈 | 10번 중 10번 닉네임이 사라짐 | 10번 모두 둘 다 남음 |
| 5. 같은 지금 비밀번호로 동시에 두 번 | 10번 중 10번 둘 다 성공 | 10번 모두 하나만 성공 |
| 10. 마지막 팀원 나가기 + 새 가입 | 15번 중 14번 지워진 팀에 들어간 줄 | 0번 |
| 10. 마지막 두 사람 동시 나가기 | 15번 중 11번 팀원 0명 팀 | 0번 |
| 8. 라벨 붙이기 + 그 라벨 지우기 | 40번 중 35번 지워진 라벨을 가리키는 날짜 | 0번 |
| 9. 일정 제목 고치기 + 알림 작업 | 40번 중 28번 같은 알림 두 번 | 0번 |
| 1. 탭 B에서 계정을 바꾼 뒤 탭 A에서 일정 추가 | Beta 계정에 저장됨 | 저장 안 됨, 탭 A가 Beta 화면으로 바뀜 |
| 2. 옛 팀 화면에서 나가기 | 새 팀에서 나가지고 새 팀이 지워짐 | 409, 새 팀 그대로 |
| 3. 고치기 답이 늦는 사이 다음 달 | 1월 화면에서 넣은 일정이 12월 9일에 저장 | 저장 중에는 달을 넘길 수 없음 |
| 6. 추가 답이 늦는 사이 다음 달·이전 달 | 화면에 2개, DB에 1개 | 1개 |

진짜 MySQL에서도 같은 순간에 요청을 여러 개 보내서(curl) 같은 결과를 봤습니다. 고친 것을 일부러 다시 빼고(잠금을 지우는 등) 테스트를 돌리면 해당 테스트가 실패하는 것도 확인했습니다. 테스트가 실제로 그 문제를 잡아낸다는 뜻입니다.

## 직접 해 보기

1. 같은 창에 탭 두 개를 열고 탭 A에서 로그인합니다. 탭 B는 저절로 같은 계정 화면이 됩니다.
2. 탭 B에서 로그아웃하고 다른 계정으로 로그인합니다. 탭 A가 곧바로 그 계정 화면으로 바뀌고 위쪽에 안내가 뜹니다.
3. "직접 늦춰 보기"의 한 줄을 콘솔에 넣고 일정을 고쳐 저장한 뒤, 3초 안에 "다음 달"을 눌러 봅니다. 눌리지 않습니다.
4. 시크릿 창에서 다른 계정으로 로그인하면, 일반 창과 시크릿 창은 서로 영향을 주지 않습니다.

## 아직 남은 것

- `X-Planner-User` 검사는 우리 화면이 엇갈린 계정에 쓰지 않게 하는 장치이지, 남을 막는 보안 장치가 아닙니다. 머리글을 빼고 보내면 검사하지 않습니다. 남의 것을 막는 일은 문지기 2와 "회원 번호는 세션에서만"이 합니다.
- 휴대폰과 PC처럼 다른 기기(다른 브라우저)에서 같은 계정을 쓰면 서로의 화면이 낡을 수 있습니다. 실시간으로 바로 바뀌게 하는 기능은 없습니다. 일정 고치기·지우기는 판 번호로 막지만(위의 "숨긴 일정이 다시 보임"), 아직 판 번호가 없는 곳이 있습니다. 낡은 화면에서 날짜 라벨을 떼면 다른 화면이 붙인 다른 라벨이 떼어지고, 라벨 관리의 이름·색 바꾸기와 순서 바꾸기는 다른 화면에서 바꾼 것을 덮어씁니다(라벨이 지워진 경우는 404·409로 다시 받아 옵니다).
- 20초가 지나 기다리기를 멈춘 요청도 서버에서는 저장됐을 수 있습니다. 일정 넣기에는 같은 요청이 두 번 와도 하나로 합치는 장치가 없어서, 확인하지 않고 다시 누르면 같은 일정이 두 개 생깁니다(독립 리뷰 C3과 같은 뿌리). 고치지 않았습니다.
- 비밀번호를 바꾸면 다른 기기에 남은 로그인은 다음 요청에서 풀립니다(02번 글 "로그인이 풀리는 때"). 다만 비밀번호를 바꾸는 순간 같은 브라우저의 다른 탭에서 보낸 요청이 옛 번호표를 들고 가면, 그 탭은 로그인이 풀린 것으로 보고 로그인 화면으로 갑니다(독립 리뷰 C14, 새로고침하면 다시 로그인된 화면). 고치지 않았습니다.

</details>
