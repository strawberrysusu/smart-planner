# 04. 내 캘린더와 팀 캘린더

> 이 글의 `CalendarPage.tsx`·`MonthGrid.tsx`·`MonthNav.tsx`·`Schedule*.tsx`·`addForm.ts` 와 `src/` 바로 아래의 `DayLabelPicker.tsx` 는 앱에서 쓰지 않는 예전 화면이라 지웠어요(`ui/components/DayLabelPicker.tsx` 는 지금 화면의 다른 부품이에요). [CalendarPage.tsx 의 마지막 코드](https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/CalendarPage.tsx)에서 시작해 볼 수 있고, 아래 개발 기록의 줄 번호 링크는 각 설명을 쓸 때의 코드를 가리켜요. 지금 달력은 `PlannerApp.tsx` 에서 시작해요.

## 달력에 3일짜리 일정 하나를 넣어 봐요

12월 11일부터 13일까지 종일 ‘여행’을 등록했다고 생각해 봐요. 달력에는 세 날짜에 보이지만 일정 번호는 하나예요. 가운데 날인 12일을 눌러 제목을 고쳐도 세 칸이 함께 바뀌어요. 반복 일정은 각 회차가 따로 생겨서 수정 범위를 고를 수 있어요.

### 먼저 날짜 칸과 일정 한 건을 나눠 봐요

| 화면의 선택 | 어디에 저장하나요? | 결과를 예상해 보세요 |
| --- | --- | --- |
| 11일에 ‘휴가’ 라벨 붙이기 | [DayLabel](../../src/main/java/com/planner/calendar/DayLabel.java) | 회원과 날짜 한 쌍에 라벨 하나예요. 그날 다른 라벨을 고르면 바뀌어요. |
| 11일에 ‘기차’와 ‘점심’ 넣기 | [Schedule](../../src/main/java/com/planner/calendar/Schedule.java) | 서로 다른 번호를 받아요. 두 일정 중 하나만 지울 수 있어요. |
| ‘점심’의 일정 색상 바꾸기 | `eventColor` | ‘기차’나 날짜 라벨 색은 그대로예요. |
| 11~13일 ‘여행’ 넣기 | `date`와 `endDate` | 기간이 한 건에 담겨요. 종료일을 12일로 바꾸면 13일 칸에서 사라져요. |

[PlannerApp.tsx](../../frontend/src/PlannerApp.tsx)의 `handleSaveEvent`를 보면 일정 저장과 시작일 라벨 저장은 두 번의 요청으로 나뉘어요. ‘일정은 저장했지만…’이라는 안내가 떴다면 달력을 다시 읽고 라벨만 확인하세요. 똑같은 여행을 새로 추가하면 두 건이 될 수 있어요.

### 13일 0시에 끝나는 여행은 어디까지 보이나요?

1. [CalendarController.month](../../src/main/java/com/planner/calendar/CalendarController.java)는 `GET /api/calendar?month=2026-12`에서 원하는 달을 읽어요. [CalendarService.month](../../src/main/java/com/planner/calendar/CalendarService.java)는 지난달에 시작해서 이달까지 이어진 일정도 찾아요.
2. [serverEvents.ts](../../frontend/src/ui/data/serverEvents.ts)는 서버가 보낸 일정에 화면에서 사용할 번호와 색 등을 연결해요. [eventDay.ts](../../frontend/src/ui/utils/eventDay.ts)는 그 일정 중 특정 날짜에 보여 줄 부분을 계산해요.
3. 11일 밤 10시부터 13일 **0시 정각**까지라면 13일에 걸친 시간이 없어요. 11일과 12일 두 칸만 보여요. 끝을 13일 오전 7시로 바꾸면 13일에도 보여요. 종일 일정은 선택한 마지막 날까지 보여요.
4. [MonthView](../../frontend/src/ui/components/MonthView.tsx), [WeekTimeGrid](../../frontend/src/ui/components/WeekTimeGrid.tsx), [MobileDayView](../../frontend/src/ui/components/MobileDayView.tsx)를 비교해요. 같은 일정이라도 한 달의 한 칸, 일주일의 시간 막대, 휴대폰의 하루 목록으로 표현될 수 있어요.

### 기능 하나를 골라서 이어 가요

[일정 도구](../../frontend/src/review/CalendarTools.tsx)에서 `panels`를 검색하면 어느 도구가 어느 파일과 연결되는지 보여요. 파일을 전부 읽기 전에 아래에서 한 줄만 골라 보세요.

| 기능 | 화면에서 출발 | 자바로 이어지는 곳 | 관찰할 결과 |
| --- | --- | --- | --- |
| 반복 | [RepeatPanel](../../frontend/src/review/RepeatPanel.tsx) | [RepeatRule](../../src/main/java/com/planner/calendar/repeat/RepeatRule.java) | 매주 화요일을 고르고 종료일까지 화요일이 몇 번인지 세어 봐요. 최대 100회, 기간은 최대 366일이에요. |
| 추가 알림 | [RemindersPanel](../../frontend/src/review/RemindersPanel.tsx) | [ExtraReminderSettings](../../src/main/java/com/planner/notification/ExtraReminderSettings.java) | 기본 10분 전과 추가 60분 전은 별도 선택이에요. |
| 휴지통 | [TrashPanel](../../frontend/src/review/TrashPanel.tsx) | [TrashService](../../src/main/java/com/planner/calendar/trash/TrashService.java) | 삭제 직후 실행 취소와 30일 안에 휴지통에서 복원하는 길이 있어요. 기간 일정 하나를 복원하면 전체 기간이 돌아와요. |
| 파일 | [IcsPanel](../../frontend/src/review/IcsPanel.tsx) | [IcalExchange](../../src/main/java/com/planner/calendar/ical/IcalExchange.java) | `.ics` 파일은 우선 내용을 미리 봐요. 가져온 뒤 원본을 고쳐도 자동 동기화되지 않아요. |
| 팀 약속 | [TeamToolsPanel](../../frontend/src/review/TeamToolsPanel.tsx) | [CollabService](../../src/main/java/com/planner/calendar/collab/CollabService.java) | 부재중이 겹치는지 확인하는 요청과 실제 회의 초대를 보내는 요청이 따로 있어요. |
| 검색 | [SearchModal](../../frontend/src/ui/components/SearchModal.tsx) | [CalendarSearchService](../../src/main/java/com/planner/calendar/search/CalendarSearchService.java) | 전체 기간은 서버에 제목이나 날짜를 물어봐요. 현재 불러온 달의 메모·라벨 검색과 범위가 달라요. |

### 내 화면과 팀원의 화면을 비교해요

실습 계정 A와 B를 각각 일반 창과 시크릿 창에 로그인해요. A가 팀을 만들고 B는 [TeamPage.tsx](../../frontend/src/TeamPage.tsx)에서 초대 코드로 들어가요. [TeamService.java](../../src/main/java/com/planner/team/TeamService.java)의 `join`은 이미 가입한 팀이 있는지 확인해요. `teamMonth`는 로그인한 회원으로 소속 팀을 찾아요.

A가 ‘나만 보기’를 켜고 개인 일정을 넣으면 B의 팀 달력에는 시간과 ‘비공개 일정’이라는 표시만 남고, 원래 제목이나 메모는 보이지 않아야 해요. **바쁜 시간 자체는 보인다는 점**도 기억해요. 실습할 땐 가상의 내용만 적으세요.

저장이 거절된다면 두 탭에서 같은 일정을 열어 둔 건지 확인하세요. 일정 번호가 같아도 수정한 순서를 나타내는 `revision`이 다르면 `409`가 올 수 있어요. [두 탭 실습](08-concurrency.md)과 [기간 일정 테스트](../../frontend/tests/eventDay.test.ts)를 이어서 보세요.

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

우리 앱의 본 기능입니다. 내 캘린더에서는 날짜를 눌러 라벨(데이, 수업 같은 것)을 하나 붙이고, 시간이 있는 일정(14:00 치과 같은 것)을 넣습니다. 팀 화면에서는 팀을 만들어 초대 코드를 나눠 주고, 들어온 팀원들의 라벨과 일정을 한 달력에서 같이 봅니다.

새로 나오는 개념은 많지 않습니다. 01~03번 글에서 본 "화면 → `api()` → 문지기 → 컨트롤러 → 저장소(Repository) → DB" 모양이 그대로 반복됩니다. 이 글은 그 모양이 캘린더와 팀에서 어떻게 쓰였는지, 그리고 "남의 것을 건드리지 못하게" 어떻게 막았는지를 설명합니다.

파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드를 볼 수 있습니다. 같은 파일도 설명마다 버전이 다를 수 있습니다.

## 새로 생긴 표

| 표 | 한 줄의 뜻 | 코드 |
|---|---|---|
| `day_labels` | 누가, 어느 날짜에, 어떤 라벨 | `calendar/DayLabel.java` |
| `schedules` | 누구의, 어느 날짜, 몇 시 일정 | `calendar/Schedule.java` |
| `teams` | 팀 하나와 초대 코드 | `team/Team.java` |
| `team_members` | 몇 번 회원이 몇 번 팀에 있다 | `team/TeamMember.java` |

`day_labels`에는 "한 사람의 한 날짜에는 줄이 하나만"이라는 약속을 DB에 걸어 두었습니다([`DayLabel.java` 16줄](https://github.com/strawberrysusu/smart-planner/blob/afe32ae5c105821e940c62ca7fe39f1b23877e4d/src/main/java/com/planner/calendar/DayLabel.java#L16)의 `uniqueConstraints`). 같은 날짜에 라벨을 다시 붙이면 새 줄이 생기는 것이 아니라 있던 줄의 라벨 번호가 바뀝니다.

`team_members`의 `user_id`에도 "두 번 들어갈 수 없다"는 약속이 있습니다([`TeamMember.java` 27줄](https://github.com/strawberrysusu/smart-planner/blob/d8878c5e60104944378defc9dffa5d3978f1fea0/src/main/java/com/planner/team/TeamMember.java#L27)). 그래서 지금은 한 사람이 팀 하나에만 들어갈 수 있습니다. 나중에 여러 팀을 허용하려면 이 약속만 빼면 됩니다.

표끼리는 번호로 이어집니다. `day_labels`의 `label_id`는 `labels` 표의 몇 번 라벨인지, `user_id`는 `users` 표의 몇 번 회원인지를 적은 숫자입니다.

## 주소

| 주소 | 하는 일 |
|---|---|
| `GET /api/calendar?month=2026-12` | 내 캘린더 한 달 치 (내 라벨 목록, 날짜별 라벨, 일정) |
| `PUT /api/day-labels/2026-12-09` | 그 날짜에 라벨 붙이기, 이미 있으면 바꾸기 |
| `DELETE /api/day-labels/2026-12-09` | 그 날짜의 라벨 떼기 |
| `POST /api/schedules/range` | 새 화면에서 일정 만들기 (기존 `POST /api/schedules`도 지원) |
| `PUT /api/schedules/range/3` | 새 화면에서 3번 일정 고치기 (기존 `PUT /api/schedules/3`도 지원) |
| `DELETE /api/schedules/3` | 3번 일정 지우기 |
| `GET /api/teams/me` | 내 팀과 팀원 목록 (없으면 `{"team":null}`) |
| `POST /api/teams` | 팀 만들기 |
| `POST /api/teams/join` | 초대 코드로 들어가기 |
| `POST /api/teams/leave` | 팀에서 나가기. 화면이 보고 있던 팀 번호를 같이 보냄 (`{"teamId":3}`) |
| `GET /api/teams/calendar?month=2026-12` | 팀 캘린더 한 달 치 (어느 팀의 달력인지 `teamId`, `teamName` 도 같이 옴) |

GET은 읽기, POST는 만들기, PUT은 바꾸기, DELETE는 지우기라는 약속입니다. 전부 `/api` 아래에 있어서 02번 글의 문지기 세 명이 그대로 지킵니다. 로그인하지 않으면 401, 우리 화면의 표시(헤더) 없이 바꾸려 하면 403, 다른 탭에서 계정이 바뀐 화면이 보내면 409입니다. 화면 쪽 `api.ts`는 PUT과 DELETE도 보낼 수 있게 늘렸습니다.

## 한 달 치 내 캘린더 읽기

1. [`CalendarPage.tsx` 64줄](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/frontend/src/CalendarPage.tsx#L64)의 `useEffect`가 보고 있는 달이 바뀔 때마다(그리고 다시 받아 오기를 부탁받으면) 74줄에서 `GET /api/calendar?month=2026-12`를 부릅니다.
2. 서버의 [`CalendarController.java` 47줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarController.java#L47)이 받습니다. 53줄에서 회원 번호를 세션에서 꺼내고, [`CalendarService.java` 63줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarService.java#L63)의 `month`가 그 회원의 라벨 목록, 그 달의 날짜 라벨(72줄), 그 달의 일정을 읽어 한 번에 돌려줍니다.

컨트롤러(`CalendarController`)는 입력을 검사하고 답을 만들기만 하고, DB를 바꾸는 실제 일은 서비스(`CalendarService`)가 한 트랜잭션 안에서 합니다. 같은 줄을 동시에 바꾸는 요청을 차례로 처리하는 잠금도 서비스에 있습니다(08번 글).
3. 답은 이런 모양입니다.

```json
{
  "month": "2026-12",
  "labels": [{"id": 7, "name": "데이", "color": "blue"}, ...],
  "dayLabels": [{"date": "2026-12-09", "labelId": 8}],
  "schedules": [{"id": 2, "date": "2026-12-09", "endDate": null, "startTime": "09:00", "endTime": null, "title": "치과",
                 "remindMinutes": null, "privateToMe": false, "revision": 0}]
}
```

`schedules`에는 그 달에 **하루라도 걸치는 일정**이 원본 단위로 들어갑니다. 예를 들어 11월 30일~1월 2일 종일 일정은 12월을 볼 때도 한 건이고, `date`는 원래 시작일인 `2026-11-30`입니다. 종료 날짜를 지정하지 않은 기존 11월 30일 22:00~07:00 야간 일정도 12월 1일에 걸칩니다. 반면 12월 1일 00:00에 끝나는 시간 일정은 12월에는 보이지 않습니다. [기간 일정 계약과 회귀 점검](../schedule-date-ranges.md)에서 종일·시간 일정의 경계와 팀 달력 점검 항목을 확인할 수 있습니다.

4. 화면은 이것으로 달력을 그립니다. 달력 칸을 그리는 것은 `MonthGrid.tsx`입니다. 17줄의 `buildMonthCells`([`dates.ts` 62줄](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/frontend/src/dates.ts#L62))가 "일요일부터 시작해서 한 주 7칸씩" 칸 목록을 만들고, 이번 달 날짜는 누를 수 있는 버튼, 앞뒤 달 날짜는 흐린 글자로 그립니다(28줄). 칸 안에 무엇을 넣을지는 [`CalendarPage.tsx` 410줄](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/frontend/src/CalendarPage.tsx#L410)의 `renderCell`이 정합니다. 그 날짜에 라벨이 있으면 색 이름표를, 일정이 있으면 작은 점을 그립니다.

고른 날짜 칸은 조각 셋으로 나뉘어 있습니다. 라벨 고르기는 `DayLabelPicker.tsx`, 일정 목록과 고치기 칸은 `ScheduleList.tsx`·`ScheduleEditForm.tsx`, 일정 추가 칸은 `ScheduleForm.tsx`입니다. `CalendarPage.tsx`는 한 달 치 데이터와 서버 요청만 맡습니다.

저장하는 동안(`busy`)에는 달 넘기기(366줄), 날짜 고르기(397줄), 입력 칸이 모두 잠깁니다. 저장 답이 오기 전에 다른 달로 가 버리면, 늦게 온 답이 지금 보는 달과 엇갈리기 때문입니다(08번 글의 Codex 재현 3번, 6번).

`MonthGrid`는 지금은 없는 예전 내 캘린더 화면의 달력 칸 부품이었어요.

달력의 "오늘"(오늘 버튼, 처음 고른 날짜, 오늘 날짜의 동그라미)은 컴퓨터의 시간대가 아니라 언제나 한국 날짜입니다([`dates.ts` 27줄](https://github.com/strawberrysusu/smart-planner/blob/7c41801790b36ea7351ebde8d968ca3edc8ef73a/frontend/src/dates.ts#L27) `todayKey` → `koreaTime.ts`의 `seoulToday`). 예전에는 컴퓨터의 시간대로 셌습니다. 그래서 시간대가 한국이 아닌 기기(예: 하와이, 한국보다 19시간 늦음)에서는 한국이 이미 12월 10일 새벽인데 캘린더의 "오늘"은 12월 9일이었고, 추천 화면의 "오늘 일정에 넣기"(한국 날짜)와 하루 어긋났습니다(Codex 3차 11번). 달력 칸과 요일도 컴퓨터의 시간대를 쓰지 않도록 UTC로 셉니다([`dates.ts` 62줄](https://github.com/strawberrysusu/smart-planner/blob/7c41801790b36ea7351ebde8d968ca3edc8ef73a/frontend/src/dates.ts#L62) `buildMonthCells`). 테스트 `todayKorea.test.ts`가 기기 시간대를 하와이(UTC-10)와 키리티마티(UTC+14)로 바꾸고 시계를 멈춘 채, 한국 자정 앞뒤·달과 해가 바뀌는 밤에 "오늘"이 한국 날짜인지 확인합니다.

한 번 받은 달력도 다시 받아 옵니다(독립 리뷰 C8). 예전에는 달을 넘기기 전까지 다시 받지 않아서, 다른 탭이나 휴대폰에서 넣은 일정이 이 화면에는 보이지 않았습니다.

- 다른 탭이나 다른 앱을 보다가 이 탭으로 돌아오면(`visibilitychange`, `focus`) 보고 있는 달을 다시 받습니다([`CalendarPage.tsx` 139줄](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/frontend/src/CalendarPage.tsx#L139)). 두 이벤트가 거의 같이 와도 1초 안에는 한 번만 받습니다. 사람이 누른 요청이 아니므로 `background`로 보내서(74줄) 30분 로그아웃 시계를 늘리지 않습니다(종 버튼과 같음).
- 저장하는 중(`busy`)이면 그때 받지 않고, 저장이 끝난 뒤 한 번 받습니다(102줄 `finishChange`, 115줄 `reloadMonth`). 저장 전의 내용이 담긴 답이 방금 저장한 화면을 덮지 않게 하려는 것입니다. 받는 중에 늦게 온 옛 답은 순서 번호(`loadSeq`)가, 그사이 다른 달로 넘어갔으면 `cancelled`가 버립니다.
- "오늘"을 누르면 누른 순간의 한국 날짜를 고르고, 이미 이번 달을 보고 있어도 이 달을 다시 받습니다(177줄 `goToday`, `MonthNav.tsx`의 `onToday`). 예전에는 화면을 그린 때의 오늘을 써서, 자정을 넘겨 열어 둔 화면에서 오늘을 누르면 어제를 골랐습니다.
- 한국 자정이 지나면 화면을 다시 그려서 오늘 동그라미가 다음 날로 옮겨 갑니다(150줄, `koreaTime.ts`의 `msUntilSeoulMidnight`). 고른 날짜는 사람이 고른 것이라 그대로 둡니다.
- 다시 받은 달에서 고치던 일정이 그 날짜에 없어졌으면(다른 화면에서 지웠거나 다른 날로 옮김) 고치기 칸이 사라지고 "일정 추가" 칸이 다시 보이며, "고치던 일정이 다른 화면에서 지워졌거나 바뀌어서 이 날짜에 더는 없어요. 고치던 내용은 저장하지 않았어요."가 보입니다(357줄).

## 날짜에 라벨 붙이기

날짜를 누르고 아래(PC에서는 오른쪽) 칸의 라벨 이름표(`DayLabelPicker.tsx`)를 누르면 [`CalendarPage.tsx` 211줄](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/frontend/src/CalendarPage.tsx#L211)의 `pickLabel`이 실행됩니다.

- 이미 그 라벨이 붙어 있으면 떼고(221줄, `DELETE`), 아니면 붙입니다(228줄, `PUT`). 같은 이름표를 한 번 더 누르면 떼어지는 이유입니다.

서버의 [`CalendarController.java` 60줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarController.java#L60) `setDayLabel`이 받고, 72줄에서 회원 번호를 세션에서 꺼낸 뒤 [`CalendarService.java` 101줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarService.java#L101)의 `setDayLabel`에 시킵니다.

1. 102줄: 회원 줄을 잠급니다. 설정에서 라벨을 지우는 일(`LabelService.delete`)도 같은 줄을 잠그기 때문에, "라벨이 내 것인지 확인한 다음 저장하기 전에 그 라벨이 지워지는" 일이 생기지 않습니다.
2. 104줄: 보낸 라벨 번호가 이 회원의 라벨이 맞는지 확인합니다. `findByIdAndUserId`는 "번호가 이것이고 주인이 이 회원인 라벨"을 찾기 때문에, 남의 라벨 번호나 방금 지워진 라벨 번호를 보내면 아무것도 찾지 못하고, 컨트롤러가 84줄에서 400("라벨을 다시 골라 주세요.")으로 답합니다. 화면은 이 400을 받으면 다른 탭에서 라벨이 바뀐 것으로 보고 그 달을 다시 받아 옵니다.
3. 107줄: 이 회원의 그 날짜 줄이 이미 있는지 찾습니다. 있으면 117줄에서 라벨 번호만 바꾸고, 없으면 120줄에서 새 줄을 만듭니다.
4. 같은 날짜에 줄이 두 개 생기려 하면 DB의 "한 줄만" 약속에 걸리는데, 컨트롤러 79줄에서 그 경우를 잡아 "잠시 후 다시 눌러 주세요."로 답합니다. 회원 줄 잠금으로 차례로 처리하므로 거의 일어나지 않고, DB 약속은 마지막 안전장치입니다.

붙이기와 떼기에는 "이 화면이 그 날짜에 보던 라벨"이 같이 갑니다. 붙일 때는 `{"labelId":5,"previousLabelId":3}`(아무것도 없었으면 0), 뗄 때는 `DELETE /api/day-labels/2026-12-09?labelId=3`입니다. 서버는 회원 줄을 잠근 뒤 지금 붙은 라벨과 비교해서, 다르면 아무것도 바꾸지 않고 409(`"code":"DAY_LABEL_CHANGED"`)로 답합니다(`CalendarService.java` 의 `setDayLabel`·`clearDayLabel`). 예전에는 옛 달력에서 라벨을 떼면, 그사이 다른 탭에서 바꿔 붙인 라벨(지금 붙어 있는 것)이 대신 지워졌고, 붙이기도 다른 탭이 붙인 라벨을 모르는 채 덮어썼습니다(Codex 3차 8번). 409를 받은 화면은 그 달을 다시 받아 지금 라벨을 보여 줍니다. 이미 원하는 상태면(다른 탭이 먼저 같은 라벨을 붙였거나 이미 뗌) 그대로 성공입니다. 보던 라벨을 보내지 않은 예전 화면은 400("화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.")입니다.

## 일정 넣기와 지우기

- 넣기: [`ScheduleForm.tsx` 18줄](https://github.com/strawberrysusu/smart-planner/blob/f7a2ef508d040ab7eca1d8e6406daecfefe44463/frontend/src/ScheduleForm.tsx#L18)의 `submit` → [`CalendarPage.tsx` 252줄](https://github.com/strawberrysusu/smart-planner/blob/f7a2ef508d040ab7eca1d8e6406daecfefe44463/frontend/src/CalendarPage.tsx#L252) `addSchedule` → 260줄 `POST /api/schedules` → [`CalendarController.java` 114줄](https://github.com/strawberrysusu/smart-planner/blob/f7a2ef508d040ab7eca1d8e6406daecfefe44463/src/main/java/com/planner/calendar/CalendarController.java#L114) → [`CalendarService.java` 165줄](https://github.com/strawberrysusu/smart-planner/blob/f7a2ef508d040ab7eca1d8e6406daecfefe44463/src/main/java/com/planner/calendar/CalendarService.java#L165). 저장하기 전에 컨트롤러 189줄의 `validate`가 날짜 모양, 시작 시각, 제목이 비었는지·50자를 넘는지를 검사합니다. 종료 날짜를 따로 지정하지 않은 경우 끝 시각은 비워도 되고, 시작보다 이르면 다음 날에 끝나는 일정으로 봅니다(나이트 근무 22:00 ~ 07:00 같은 경우). 화면에는 "(다음 날)"이 붙어서 보입니다([`dates.ts` 78줄](https://github.com/strawberrysusu/smart-planner/blob/f7a2ef508d040ab7eca1d8e6406daecfefe44463/frontend/src/dates.ts#L78)의 `timeRange`). 시간은 00:00부터 23:59까지만 받습니다. `24:00`은 400입니다(예전에는 그날 00:00으로 저장됐습니다).
- 밤을 넘기는 일정은 다음 날에도 보입니다. 다음 날 목록 맨 위에 "(전날부터) ~ 07:00"으로, 그 아래 작게 "12월 17일 목요일 23:00에 시작"이 붙습니다([`dates.ts`의 `schedulesOn`](https://github.com/strawberrysusu/smart-planner/blob/4fcb7f1843c9ffaab82c26603edea8dde7122045/frontend/src/dates.ts#L110), `ScheduleList.tsx`). 달력 칸의 점과 화면 읽기 프로그램이 읽는 "일정 N개"에도 셉니다. 예전에는 시작한 날에만 보여서, 다음 날을 열면 새벽 7시까지 일하는 중인데도 아무것도 없었습니다(독립 리뷰 E6). 달이 바뀌는 밤(11월 30일 → 12월 1일)과 해가 바뀌는 밤(12월 31일 → 1월 1일)도 서버가 한 달 치에 넣어 주므로 보입니다(위 "한 달 치 내 캘린더 읽기"). 0시 정각에 끝나는 일정(23:00 ~ 00:00)은 다음 날로 넘어가지 않습니다. 이어지는 줄도 같은 일정이라 거기서 고치거나 지울 수 있고(고치기 칸에는 시작한 날짜가 보입니다), 고친 뒤에도 여전히 이어지면 고른 날짜에 그대로 머뭅니다. 알림 표시는 시작하는 날의 줄에만 보입니다.
- 지우기: [`ScheduleList.tsx` 72줄](https://github.com/strawberrysusu/smart-planner/blob/9759f720eeabe8de800122b2102e7e316663da74/frontend/src/ScheduleList.tsx#L72) → [`CalendarPage.tsx` 333줄](https://github.com/strawberrysusu/smart-planner/blob/9759f720eeabe8de800122b2102e7e316663da74/frontend/src/CalendarPage.tsx#L333) `deleteSchedule`. 334줄에서 먼저 "'치과' 일정을 지울까요? 휴지통에서 30일 안에 복원할 수 있어요."라고 묻습니다. 휴대폰에서는 "고치기"와 "지우기" 버튼이 나란히 붙어 있어서 잘못 누르기 쉬운데, 예전에는 누르자마자 지워져서 일정과 알림이 그대로 사라졌습니다(독립 리뷰 C10). 라벨 지우기와 팀에서 나가기는 원래 먼저 물었습니다. "확인"을 누르면 340줄 `DELETE /api/schedules/3?revision=0` → [`CalendarController.java` 174줄](https://github.com/strawberrysusu/smart-planner/blob/9759f720eeabe8de800122b2102e7e316663da74/src/main/java/com/planner/calendar/CalendarController.java#L174) → [`CalendarService.java` 258줄](https://github.com/strawberrysusu/smart-planner/blob/9759f720eeabe8de800122b2102e7e316663da74/src/main/java/com/planner/calendar/CalendarService.java#L258). 283줄에서 "번호가 3이고 주인이 이 회원인 일정"을 잠가서 찾습니다. 남의 일정이면 찾지 못하고 404("일정을 찾을 수 없습니다.")로 답합니다. 남의 일정이 있는지조차 알려 주지 않는 것입니다.

일정마다 판 번호(`revision`)가 있습니다. 처음 만들면 0이고, 고칠 때마다 1씩 늘어납니다([`Schedule.java` 185줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/Schedule.java#L185)). 화면은 받은 판 번호를 고치기·지우기 요청에 그대로 실어 보내고, 서버는 일정 줄을 잠근 뒤 지금 판 번호와 같은지 봅니다([`CalendarService.java` 239줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarService.java#L239)). 다르면 다른 탭이나 다른 기기에서 그사이 고친 것이므로 아무것도 바꾸지 않고 409(`"code":"SCHEDULE_CHANGED"`)로 답합니다. 판 번호 없이 온 고치기·지우기는 400("화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.")입니다. 왜 이것이 필요한지는 06번 글의 "일정 고치기"와 08번 글에 있습니다.

"일정 추가" 칸에 쓰던 값은 `CalendarPage.tsx`가 쥐고 있고, 이 브라우저 탭에도 맡겨 둡니다(`drafts.ts`, 회원마다 따로). 그래서 달력을 다시 받아 와도(예: 다른 탭에서 지운 라벨을 눌러 400을 받음), 다른 메뉴에 다녀와도 쓰던 제목과 시각이 남습니다. 칸을 비우는 때는 추가에 성공했을 때뿐입니다(Codex 3차 3번). 추가하다 실패한 까닭(제목 없음, 지난 알림 시각 등)은 일정 목록 위가 아니라 이 칸의 버튼 바로 위에 보입니다. 예전에는 목록 위에 떠서 일정이 많은 날 휴대폰에서는 화면 밖이었습니다(독립 리뷰 C11).

"일정 추가"에는 요청 번호(`requestId`)가 붙습니다(`requestIds.ts`). 답을 받지 못했을 때(20초 멈춤, 연결 끊김, 저장 중 다른 메뉴로 감) 서버에는 저장돼 있을 수 있는데, 예전에는 다시 누르면 같은 일정이 두 개 생겼습니다(독립 리뷰 C3). 지금은 같은 내용으로 다시 누르면 같은 번호를 보내고, 서버는 그 회원이 같은 번호로 이미 만든 일정이 있으면 새로 만들지 않고 그 일정을 200으로 돌려줍니다(`CalendarService.java` 의 `createSchedule`, 회원 줄을 잠근 뒤 찾습니다). 새로 만들었으면 201입니다. 표에는 비어도 되는 칸 `schedules.request_id`와 "같은 회원의 같은 번호는 한 줄만" 약속(`uk_schedules_user_request`)이 생겼습니다. 내용을 바꿔서 누르면 새 번호라 새 일정이 됩니다.

날짜와 시간은 `"2026-12-09"`, `"14:00"` 같은 글자로 주고받습니다. 글자를 자바의 날짜·시간 값으로 바꾸는 것은 `calendar/DateTexts.java`이고, 모양이 틀리면 `null`을 돌려줘서 컨트롤러가 한국어 안내와 함께 400으로 답합니다.

제목 50자는 사람이 보는 글자 수로 셉니다. 이모지나 드문 한자도 한 글자입니다(`common/Letters.java`, MySQL이 `VARCHAR(50)`을 세는 방법과 같음).

화면의 제목 칸(추가 칸과 고치기 칸)도 같은 셈으로 50자까지 받습니다(`letters.ts`의 `letterLimit`, 50은 `ScheduleFields.tsx`의 `TITLE_MAX`). 예전에는 HTML의 `maxLength={50}`을 썼는데, `maxLength`는 이모지와 𠮷 같은 드문 한자를 2자로 셉니다. 그래서 서버는 50자까지 받는데 칸은 𠮷 25개, 이모지 25개에서 막혔습니다(Codex 3차 14번). `letterLimit`은 `maxLength`와 같은 일을 코드 포인트로 합니다.

- 넘치면 방금 넣은 글자만 덜어 냅니다. 가운데에 끼워 넣어도 있던 끝 글자는 지워지지 않고, 커서도 그 자리에 남습니다(`letters.ts`의 `fitLetters`).
- 한글을 조합하는 동안(ㅎ → 하 → 한)은 자르지 않고, 조합이 끝날 때 넘친 만큼 덜어 냅니다. 조합 중에 칸의 값을 바꾸면 글자가 겹치거나 빠지기 때문입니다. 브라우저의 `maxLength`도 조합이 끝날 때 자릅니다.
- 칸에 보이는 글자를 그대로 셉니다(앞뒤 빈칸 포함). 서버는 앞뒤 빈칸과 보이지 않는 글자를 뺀 뒤 세므로, 칸을 통과한 제목은 서버도 받습니다.

빈칸이나 보이지 않는 글자로만 된 제목은 받지 않습니다([`CalendarController.java` 212줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/calendar/CalendarController.java#L212), "일정 제목을 입력해 주세요."). 전각 빈칸(　), 폭 없는 빈칸(U+200B), 한글 채움 문자(ㅤ)는 화면에 아무것도 보이지 않는데, 예전에는 이런 제목도 저장돼서 팀원의 달력에 제목 없는 일정이 떴습니다(독립 리뷰 E5). 검사하기 전에 [`Letters.java` 40줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/common/Letters.java#L40)의 `clean`이 제목을 다듬습니다. 자모로 나뉘어 온 한글(맥의 파일 이름에서 복사한 글자 등)을 보통 한글로 합치고, 글자 사이에 숨은 보이지 않는 글자를 빼고, 앞뒤 빈칸을 뗍니다. 저장도 다듬은 제목으로 합니다. "보이는 글자가 하나라도 있나"는 29줄의 `hasVisible`이 봅니다. 닉네임 규칙과 같은 생각인데, 일정 제목과 라벨은 ☕ 같은 이모지 하나여도 되므로 기호와 이모지도 보이는 글자로 칩니다. 팀 이름([`TeamController.java` 62~64줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/team/TeamController.java#L62-L64))과 라벨 이름(06번 글)도 같은 규칙입니다.

일정은 한 사람이 시작 날짜마다 50개, 모두 합쳐 5000개까지 넣을 수 있습니다([`Schedule.java` 40~41줄](https://github.com/strawberrysusu/smart-planner/blob/f7a2ef508d040ab7eca1d8e6406daecfefe44463/src/main/java/com/planner/calendar/Schedule.java#L40-L41)). 넘으면 400("하루에 일정은 50개까지 넣을 수 있어요.")입니다. 다른 날짜로 옮길 때도 그날의 개수를 봅니다([`CalendarService.java` 214줄](https://github.com/strawberrysusu/smart-planner/blob/f7a2ef508d040ab7eca1d8e6406daecfefe44463/src/main/java/com/planner/calendar/CalendarService.java#L214)). 예전에는 끝없이 넣을 수 있어서, 누가 일부러 쏟아부으면 MySQL이 커지고 느려질 수 있었습니다(독립 리뷰 F6). 개수를 세기 전에 회원 줄을 잠가서(167줄) 같은 순간에 여러 개를 넣어도 제한을 같이 넘지 못합니다. 달력을 읽을 때 "이 회원의 이 달 일정"을 표 전체를 넘기지 않고 바로 찾도록 색인(`user_id, schedule_date`, [`Schedule.java` 28줄](https://github.com/strawberrysusu/smart-planner/blob/f7a2ef508d040ab7eca1d8e6406daecfefe44463/src/main/java/com/planner/calendar/Schedule.java#L28))도 걸었습니다. 기존 시작일 조회에서는 이 색인으로 범위 읽기(range)를 확인했지만, 기간 겹침 조건을 추가한 조회는 같은 결과라고 단정할 수 없습니다.

## 남의 것을 건드리지 못하게

이 기능에서 가장 중요한 규칙입니다. 캘린더의 모든 메서드는 회원 번호를 화면에서 받지 않고 세션에서 꺼냅니다. 그리고 읽고 고치는 모든 곳에서 "주인이 이 회원인 것"만 찾습니다.

| 하려는 일 | 막는 곳 | 남의 것이면 |
|---|---|---|
| 남의 라벨을 내 날짜에 붙이기 | [`CalendarService.java` 104줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarService.java#L104) | 400 |
| 남의 일정 고치기 | [`CalendarService.java` 237줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarService.java#L237) | 404 |
| 남의 일정 지우기 | [`CalendarService.java` 237줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarService.java#L237) | 404 |
| 남의 달력 읽기 | [`CalendarController.java` 53줄](https://github.com/strawberrysusu/smart-planner/blob/4e08c78494d2d305637b394ad0efc0492a24de76/src/main/java/com/planner/calendar/CalendarController.java#L53) (세션의 번호로만 읽음) | 내 것만 보임 |

자동 테스트(`CalendarApiTests.java`의 `cannotUseSomeoneElsesLabel`, `cannotTouchSomeoneElsesSchedule`)가 이 표의 경우를 실제로 시도해 보고 막히는지 확인합니다.

## 팀 만들기와 초대 코드

팀이 없으면 팀 화면에 "새 팀 만들기"와 "초대 코드로 들어가기"가 보입니다([`TeamPage.tsx` 270줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/frontend/src/TeamPage.tsx#L270) `NoTeam`). 그 위에는 팀에 들어가면 무엇이 보이는지 먼저 알려 주는 안내가 있습니다(312줄, 아래 "공유 범위").

- 만들기: 291줄 `POST /api/teams` → [`TeamController.java` 59줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/src/main/java/com/planner/team/TeamController.java#L59). 68줄에서 이미 팀에 있으면 409로 막고, 72줄에서 `TeamService.create`(78줄)를 부릅니다. 79줄에서 초대 코드를 새로 만들어 팀을 저장하고, 만든 사람을 첫 팀원으로 넣습니다.
- 초대 코드는 [`TeamService.java` 243줄](https://github.com/strawberrysusu/smart-planner/blob/8dd94341c6a7ff5e5600c1424413103f1fd9e672/src/main/java/com/planner/team/TeamService.java#L243) `newInviteCode`가 만듭니다. 41줄의 글자들 중에서 6개를 무작위로 고르는데, 헷갈리는 0·O·1·I는 뺐습니다. 이미 다른 팀이 쓰는 코드면(249줄) 다시 뽑습니다.
- 들어가기: 300줄 `POST /api/teams/join` → [`TeamController.java` 83줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/src/main/java/com/planner/team/TeamController.java#L83) → [`TeamService.java` 94줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/src/main/java/com/planner/team/TeamService.java#L94) `join`. 95줄에서 이미 팀에 있으면 코드를 보지도 않고 409입니다. 98줄에서 초대 코드로 팀 번호를 찾고(잠그지 않음), 101줄에서 그 팀 줄을 번호로 잠급니다. 없으면 404("초대 코드를 찾을 수 없습니다."). 소문자나 앞뒤 빈칸이 섞여도 같은 코드로 봅니다.
- 틀린 초대 코드는 한 회원당 15분에 10번, 한 IP(접속한 곳의 주소)당 15분에 50번까지만 넣어 볼 수 있습니다([`TeamController.java` 92줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/src/main/java/com/planner/team/TeamController.java#L92)). 넘으면 코드를 찾아보지 않고 429("초대 코드를 너무 여러 번 틀렸습니다. 15분 뒤에 다시 시도해 주세요.")입니다. 맞는 코드로 들어가거나 이미 팀에 있어서 409가 된 것은 틀린 시도로 세지 않습니다.
- 나가기: [`TeamPage.tsx` 170줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/frontend/src/TeamPage.tsx#L170) → 177줄에서 화면이 보여 주던 팀 번호와 함께 `POST /api/teams/leave` → [`TeamController.java` 126줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/src/main/java/com/planner/team/TeamController.java#L126) → [`TeamService.java` 116줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/src/main/java/com/planner/team/TeamService.java#L116) `leave`. 117줄에서 그 팀 줄을 잠그고, 지금 내가 들어가 있는 팀이 화면의 팀과 다르면 120줄에서 409("팀 정보가 바뀌었습니다. 다시 확인해 주세요.")로 막습니다. 마지막 한 명이 나가면 123줄에서 팀도 지웁니다.

나가기에 팀 번호를 같이 보내는 이유가 있습니다. 예전에는 "지금 내 팀"에서 나갔습니다. 그래서 화면 1에 X팀을 열어 둔 채 다른 화면에서 X팀을 나가고 Y팀을 새로 만든 뒤, 화면 1에서 "팀에서 나가기"를 누르면 Y팀에서 나가지고, 마지막 한 명이라 Y팀이 지워졌습니다(Codex 재현). 지금은 화면 1이 보낸 X팀 번호가 지금 팀(Y)과 달라서 409가 되고, 화면은 내 팀을 다시 받아 와 Y팀을 보여 줍니다([`TeamPage.tsx` 115줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/frontend/src/TeamPage.tsx#L115) `teamChanged`, 아래 "팀 화면이 낡지 않게").

들어가기와 나가기는 둘 다 팀 줄을 번호로 잠급니다. 그래서 마지막 팀원이 나가는 순간에 누가 코드로 들어와도 하나씩 차례로 처리되어 "지워진 팀에 들어간 줄"이 남지 않고, 마지막 두 사람이 동시에 나가도 뒤에 처리된 쪽이 남은 사람 0명을 보고 팀을 지웁니다(08번 글).

## 팀 캘린더

[`TeamPage.tsx` 396줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/frontend/src/TeamPage.tsx#L396)의 `TeamCalendar`가 414줄에서 `GET /api/teams/calendar?month=2026-12`를 부릅니다. 서버의 [`TeamService.java` 157줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/src/main/java/com/planner/team/TeamService.java#L157) `teamMonth`가 답을 만듭니다.

1. 158줄: 세션의 회원 번호로 이 회원이 들어가 있는 팀을 찾습니다. 화면에서 팀 번호를 받지 않습니다. 그래서 남의 팀 달력을 달라고 할 방법이 아예 없고, 팀에서 나간 사람은 다음 요청부터 바로 404를 받습니다. "팀 일정을 보여 줄 때는 요청한 사람이 그 팀의 팀원인지 서버에서 매번 확인한다"는 기획의 규칙이 이 한 줄입니다.
2. 184~202줄: 팀원 모두의 그 달 날짜 라벨, 거기에 쓰인 라벨, 그 달의 일정을 한 번씩만 읽고 팀원별로 나눠 담습니다. 팀원이 5명이어도 DB에 묻는 횟수는 같습니다.
3. 라벨은 그 달 날짜에 실제로 붙인 것만 보냅니다(190~197줄). 예전에는 팀원이 가진 라벨을 전부 보내서, 아직 아무 날짜에도 붙이지 않은 라벨(예: 다음 달을 위해 만들어 둔 "정신과")의 이름까지 팀원이 브라우저의 개발자 도구로 볼 수 있었습니다(독립 리뷰 D12). 화면은 라벨 목록을 날짜 칸의 이름과 색을 찾는 데만 쓰므로 보이는 것은 그대로입니다.
4. 답은 팀원마다 라벨, 날짜 라벨, 일정이 들어 있는 목록입니다. 팀원마다 상황이 달라서 라벨도 다릅니다. 교대 근무인 사람은 "나이트", 대학생인 사람은 "수업"이 같은 달력에 같이 보입니다. 일정은 팀 캘린더용 모양([`CalendarResponses.java` 44줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarResponses.java#L44) `TeamScheduleResponse`)이라 알림 설정은 들어 있지 않습니다.
5. 답에는 어느 팀의 달력인지(`teamId`, `teamName`)도 들어 있습니다. 화면은 그 팀이 자기가 보여 주던 팀과 다르면(421줄) 다른 팀의 달력을 이 팀 이름 아래에 그리지 않고 내 팀을 다시 받아 옵니다. 404(팀이 없어짐)도 같은 처리를 합니다(427줄).

화면에서는 날짜 칸마다 팀원들의 라벨을 작은 이름표로 보여 줍니다(최대 3개, 넘으면 "+2"). PC처럼 넓은 화면에서는 닉네임 앞 두 글자도 같이 보이고, 휴대폰에서는 칸이 좁아서 라벨만 보입니다. 날짜를 누르면 아래 칸에 팀원마다 라벨과 일정이 다 나옵니다([`TeamPage.tsx` 531줄](https://github.com/strawberrysusu/smart-planner/blob/18451ed4359cbc7f370517146461c5c642350afc/frontend/src/TeamPage.tsx#L531)부터). 달력을 받아 올 때마다 그 답에 든 팀원 목록으로 아래쪽 "팀원 N명"도 새로 맞춥니다.

## 팀 화면이 낡지 않게

팀 화면은 탭 두 개, 휴대폰과 PC처럼 여러 화면에서 같이 쓰입니다. 다른 화면에서 팀을 나가거나 바꾸면 이 화면이 보여 주는 팀은 낡습니다. Codex 3차 검토(독립 리뷰 C6~C9)에서 지적받은 것을 브라우저에서 모두 재현한 뒤 이렇게 고쳤습니다.

- 탭으로 돌아오면 다시 받아 옵니다(C8). 다른 탭이나 창을 보다가 이 탭으로 돌아오면(`visibilitychange`, `focus`) 팀 캘린더가 보고 있는 달을 다시 받아 옵니다(443줄, 돌아오기 신호는 29줄의 `useWhenBack`). 둘이 거의 같이 오므로 2초 안의 두 번째는 건너뜁니다(18줄). 이미 이번 달을 보고 있을 때 "오늘"을 누르면 달이 그대로라 예전에는 아무 일도 없었는데, 지금은 그 달을 다시 받아 옵니다(447줄). 같은 달을 다시 받는 동안에는 보던 달력을 그대로 두어서 깜빡이지 않습니다(458줄). 예전에는 팀원이 일정을 넣어도 메뉴를 옮기거나 새로고침해야 보였습니다.
- 팀이 바뀐 것을 알면 낡은 팀 화면을 내립니다(C6). 팀 캘린더가 다른 팀의 달력이나 404를 받거나, 나가기·만들기·들어가기가 409를 받으면 115줄의 `teamChanged`가 103줄의 `reloadTeam`을 부릅니다. 낡은 팀 화면 대신 "불러오는 중..."을 보이고 내 팀을 다시 받은 뒤(78줄 `fetchTeam`), 받은 결과를 보고 안내를 만듭니다. 예: "팀 정보가 바뀌었어요. 지금 들어가 있는 팀(우리 팀)을 다시 불러왔어요." 이 안내 띠는 "닫기"를 누르거나 팀을 만들고 들어가고 나가면 사라집니다(124줄 `applyTeam`). 예전에는 (가) 이 안내가 다른 팀에 들어간 뒤에도 그 팀 칸에 빨간 글씨로 남았고, (나) 다시 받기가 실패하면 예전 팀 이름 아래에 "불러오는 중..."과 "다시 불러왔어요"라는 틀린 안내가 같이 남았고, (다) 늦게 온 답이 그 뒤에 들어간 팀을 "팀 없음"으로 덮었습니다.
- (다)는 73줄의 `teamSeq` 번호로 막습니다. 팀을 바꾸는 일(받아 오기, 만들기, 들어가기, 나가기)마다 번호를 올리고, 받아 오기의 답이 왔을 때 번호가 그대로가 아니면 그 답은 버립니다(81줄). 6초 늦게 온 "팀 없음" 답이 그사이 들어간 팀을 덮지 않는 것을 브라우저에서 확인했습니다.
- 불러오기에 실패하면 "다시 시도"가 있습니다(C9). 내 팀을 받지 못하면 제목 "팀" 아래에 까닭과 "다시 시도" 버튼이 나옵니다(200줄부터). 예전에는 오류 한 줄만 남고 누를 것이 없었습니다. 팀 캘린더도 같은 모양으로 "다시 시도"가 있고, 같은 달을 다시 받다가 실패한 것이면 보던 달력은 아래에 그대로 둡니다. 팀이 없는 화면이나 실패한 화면을 보다가 탭으로 돌아오면 저절로 다시 묻습니다(156줄). 그사이 다른 탭이나 휴대폰에서 팀에 들어갔으면 그 팀을 보여 줍니다.
- 초대 코드의 "복사했어요"가 다른 팀에 남지 않습니다(C7). 초대 코드 칸은 초대 코드를 이름표(`key`)로 그려서(244줄), 다른 팀이 되면 칸을 새로 만듭니다. 예전에는 예전 팀 코드를 복사했다는 "복사했어요"가 새 팀 코드 옆에 남아, 친구에게 예전 코드를 보낼 수 있었습니다. 복사가 막히면(브라우저 권한, 또는 https 가 아닌 주소라 복사 기능이 없을 때) "복사하지 못했어요. 코드를 직접 적어 주세요."가 나옵니다(379줄). 예전에는 아무 말도 없었습니다.

## 공유 범위 ("나만 보기")

팀에 들어가면 팀원은 내 라벨과 일정(제목·시간)을 볼 수 있습니다. 팀에 들어가기 전에 넣은 일정도 보입니다. 팀이 정한 기본값이 "팀원에게 공유"이기 때문입니다. 대신 이 사실을 팀에 들어가기 전에 분명히 알려 줍니다([`TeamPage.tsx` 13줄](https://github.com/strawberrysusu/smart-planner/blob/9040c63b0bdc6a412e85339e2529bfb080ceb596/frontend/src/TeamPage.tsx#L13)의 안내 문장, 팀 만들기·들어가기 화면과 팀 화면에 보임).

보여 주고 싶지 않은 일정은 일정을 넣거나 고칠 때 "나만 보기"를 고릅니다([`ScheduleFields.tsx` 53줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/frontend/src/ScheduleFields.tsx#L53) `PrivateCheck`). 그 일정은 `schedules` 표의 `private_to_me` 칸이 참이 되고([`Schedule.java` 73줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/Schedule.java#L73), 비어 있으면 공유), 팀 캘린더에서 다른 팀원에게는 제목 대신 "비공개 일정"과 시간만 보입니다([`CalendarResponses.java` 51줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarResponses.java#L51)). 자기 일정은 팀 캘린더에서도 제목이 그대로 보이고 "나만 보기" 표시가 붙습니다.

| 보는 사람 | 공유 일정 | "나만 보기" 일정 |
|---|---|---|
| 나 (내 캘린더, 팀 캘린더) | 제목·시간·알림 | 제목·시간·알림 + "나만 보기" 표시 |
| 팀원 (팀 캘린더) | 제목·시간 | "비공개 일정"·시간 |

남의 "나만 보기" 일정은 일정 번호(`id`)도 보내지 않습니다([`CalendarResponses.java` 52줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/src/main/java/com/planner/calendar/CalendarResponses.java#L52), 번호 대신 `null`). 번호는 DB가 1, 2, 3… 차례로 매기는 값이라 일정마다 다르고 바뀌지 않습니다. 그래서 월요일에 공유로 본 "카카오 면접"(번호 1234)이 화요일에 "나만 보기"로 바뀌어 목요일로 옮겨지면, 팀원은 같은 1234번의 "비공개 일정"이 목요일에 있는 것을 보고 면접이 목요일로 옮겨졌다는 것을 알 수 있었습니다(독립 리뷰 D12). 화면은 이 번호를 목록의 이름표(`key`)로만 썼으므로, 번호가 없는 일정은 순서 번호로 대신합니다([`TeamPage.tsx` 554줄](https://github.com/strawberrysusu/smart-planner/blob/3aabc292cbe4a1a2e82487bbe1f6c33ef829ff17/frontend/src/TeamPage.tsx#L554)).

설정 화면의 "쓰는 방식" 칸은 지금 팀에 들어가 있는지 알려 줍니다. "혼자 쓰기"를 골라도 팀에서 나가지지는 않으므로, 공유를 멈추려면 팀 화면에서 "팀에서 나가기"를 눌러야 한다고 안내합니다.

## 휴대폰과 PC

같은 화면 코드가 화면 폭에 따라 다르게 보입니다. 모양을 정하는 것은 `App.css`의 `@media (min-width: 768px)` 부분입니다.

| | 휴대폰 (768px보다 좁음) | PC |
|---|---|---|
| 메뉴 | 화면 아래에 붙은 3칸 | 왼쪽에 세로로 |
| 고른 날짜 칸 | 달력 아래 | 화면이 1024px 이상이면 달력 오른쪽 |
| 팀 달력 이름표 | 라벨만 | 닉네임 두 글자 + 라벨 |

## 직접 해 보기

1. 내 캘린더에서 날짜를 누르고 라벨 이름표를 누릅니다. 달력 칸에 이름표가 붙고, 위의 개수가 하나 늘어납니다. 같은 이름표를 한 번 더 누르면 떼어집니다.
2. 시작 시각과 제목을 넣고 "일정 추가"를 누릅니다. 달력 칸에 점이 생깁니다. 제목 없이 누르면 "일정 제목을 입력해 주세요."가 보입니다.
3. 새로고침해도 그대로 남아 있습니다. Workbench에서 `SELECT * FROM smart_planner.day_labels;`와 `SELECT * FROM smart_planner.schedules;`로 줄을 볼 수 있습니다.
4. 팀 화면에서 팀을 만들고 초대 코드를 복사합니다. 다른 이메일로 가입한 사람이 그 코드로 들어오면 팀원이 2명이 되고, 서로의 라벨이 팀 달력에 보입니다.
5. 브라우저 폭을 좁히면 메뉴가 아래로 내려갑니다.
6. 일정 하나를 "나만 보기"로 넣고, 같은 팀에 들어간 다른 계정으로 팀 캘린더를 봅니다(한 PC에서 해 보려면 일반 창과 시크릿 창에 각각 로그인합니다. 같은 창의 탭 두 개는 로그인을 같이 써서 계정 하나만 됩니다). 그 일정은 "비공개 일정"과 시간만 보입니다.

## 아직 없는 것

알림은 05번 글에, 일정을 고치는 화면과 라벨 이름·색 바꾸기, 상황 바꾸기는 06번 글에 있습니다. 여러 요청이 동시에 오거나 답이 늦게 올 때 어떻게 막았는지는 08번 글에 있습니다.

</details>
