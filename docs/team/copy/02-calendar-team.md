# 화면 문구 — 캘린더, 팀

## 새 일정부터 휴지통까지 문구를 따라가요

[App.tsx](../../../frontend/src/App.tsx)가 로그인과 설문을 확인한 뒤 [PlannerApp.tsx](../../../frontend/src/PlannerApp.tsx)를 열어요. 이 파일에서 `handleSaveEvent`를 찾으면 현재 달력에서 저장할 때 하는 일이 나와요. 아래 표의 `CalendarPage.tsx`와 `ScheduleForm.tsx`는 이전 달력 화면을 설명하던 자리예요.

| 어디에서 보이나요? | 찾아볼 글자 | 지금 읽을 파일 |
| --- | --- | --- |
| 달력의 위쪽 | `onToday`, `prevLabel`, `nextLabel` | [TopBar.tsx](../../../frontend/src/ui/components/TopBar.tsx)에서 오늘로 이동하는 버튼과 월·주·일에 따라 이름이 달라지는 화살표를 볼 수 있어요. |
| 새 일정 창 | `일정 제목`, `저장 중…`, `일정 추가` | [EventModal.tsx](../../../frontend/src/ui/components/EventModal.tsx)에서 제목 입력과 저장 단추를 그려요. 기존 일정을 고치는 중이면 단추가 ‘저장’이에요. |
| 팀에 보여 줄 범위 | `메모도 팀원에게 공개`, `나만 보기` | [EventModal.tsx](../../../frontend/src/ui/components/EventModal.tsx)에서 메모 공개가 꺼지는 조건도 확인해요. 일정 공개와 메모 공개가 따로 있어요. |
| 일정 삭제 확인 | `30일 동안 복원할 수 있어요.` | [PlannerApp.tsx](../../../frontend/src/PlannerApp.tsx)의 `handleDeleteEvent`에서 물어요. 옛 표의 ‘지우면 되돌릴 수 없어요’는 현재 일정 삭제에 맞지 않아요. |
| 삭제 직후와 나중에 복원 | `실행취소`, `휴지통` | [trashUndo.ts](../../../frontend/src/review/trashUndo.ts)가 잠깐 띄우는 안내와 [TrashPanel.tsx](../../../frontend/src/review/TrashPanel.tsx)의 복원 목록은 다른 곳이에요. |
| 팀에 가입하기 | `초대 코드 (6자리)` | [TeamPage.tsx](../../../frontend/src/TeamPage.tsx)에서 찾아요. ‘일정 도구’의 [팀 약속·부재중](../../../frontend/src/review/TeamToolsPanel.tsx)은 이미 같은 팀에 있는 사람과 일정을 조율할 때 써요. |

### 안내가 나오지 않았을 때도 이유가 있어요

1. 새 일정 창에서 다른 항목은 그대로 두고 제목에 공백만 입력해요. `!title.trim()`이 참이면 단추가 비활성화돼서 서버에 이 요청을 보내지 않아요.
2. [CalendarController.java](../../../src/main/java/com/planner/calendar/CalendarController.java)에서 `일정 제목을 입력해 주세요.`를 찾아봐요. 서버도 빈 제목을 검사하기 때문에 다른 경로로 잘못된 요청이 들어와도 거절할 수 있어요.
3. [CalendarApiTests.java](../../../src/test/java/com/planner/calendar/CalendarApiTests.java)에서 같은 문장을 찾아요. 화면 단추를 거치지 않고 서버로 보낸 요청이 어떤 안내를 받는지 읽어봐요.

**두 작업의 결과가 다를 수도 있어요.** `일정은 저장했지만 시작일 라벨은 바꾸지 못했어요.`를 찾아보세요. 일정 자체를 저장하고 라벨 변경을 별도로 요청해요. 이때는 일정 전체를 다시 만들도록 안내하면 같은 일정이 두 건 생길 수 있어요.

[문구 검색과 테스트 확인 방법으로 돌아가기](README.md)

<details>
<summary>처음 조사한 표와 팀 제안 펼치기</summary>

> 처음 조사한 문구와 팀 제안은 그대로예요. 파일 이름을 눌러 열고 옆의 검색어를 찾아보세요. 테스트 이름은 조사 당시 기준이에요.

2026-12-09에 코드에서 모음

- 2026-12-11에 자동 테스트와 맞춰 보았다. "어디" 칸에 `테스트: …`가 붙은 문구는 테스트가 그 문장(또는 그 일부)을 그대로 확인한다. 이런 문구를 바꿀 때는 적힌 테스트 파일 안의 같은 문장도 함께 바꿔야 PR 의 테스트가 통과한다. 방법은 이 폴더의 README 에 있다.

## 캘린더

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 달 제목 [MonthNav.tsx] `{year}년` | `{년}년 {월}월` | | |
| 2 | 이전 달 버튼 aria-label [MonthNav.tsx] `이전 달` | `이전 달` | | |
| 3 | 오늘 버튼 [MonthNav.tsx] `오늘` | `오늘` | | |
| 4 | 다음 달 버튼 aria-label [MonthNav.tsx] `다음 달` | `다음 달` | | |
| 5 | 요일 줄 [dates.ts] `WEEKDAYS` ([MonthGrid.tsx] `weekdayOrder(WEEKDAYS, weekStartsOn)`) · 테스트: `dates.test.ts`, `todayKorea.test.ts` | `일` `월` `화` `수` `목` `금` `토` | | |
| 6 | 달력 불러오는 중 [CalendarPage.tsx] `불러오는 중` | `불러오는 중...` | | |
| 7 | 달력 영역 aria-label [CalendarPage.tsx] `aria-label="달력"` | `달력` | | |
| 8 | 라벨 범례 (이번 달에 붙인 수) [CalendarPage.tsx] `{label.name} {count}` | `{라벨 이름} {수}` | `{라벨 이름} {수}일` | 숫자가 무엇인지 알 수 없다. |
| 9 | 날짜 칸 aria-label [CalendarPage.tsx] `koreanDate(key)` · 테스트: `dates.test.ts`, `todayKorea.test.ts` | `{월}월 {일}일 {요일}요일, {라벨 이름}, 일정 {수}개` | | |
| 10 | 고른 날짜 제목 [CalendarPage.tsx] `day-title`, 글자는 [dates.ts] `function koreanDate` · 테스트: `dates.test.ts`, `todayKorea.test.ts` | `{월}월 {일}일 {요일}요일` | | |
| 11 | 라벨 고르기 안내 [DayLabelPicker.tsx] `라벨을 누르면` | `라벨을 누르면 붙고, 한 번 더 누르면 떼어져요.` | | |
| 12 | 고치던 일정이 사라졌을 때 [CalendarPage.tsx] `고치던 일정이` | `고치던 일정이 다른 화면에서 지워졌거나 바뀌어서 이 날짜에 더는 없어요. 고치던 내용은 저장하지 않았어요.` | `고치던 일정이 다른 화면에서 지워지거나 옮겨졌어요. 고친 내용은 저장되지 않았어요.` | 길고 "고치던"이 두 번 나온다. |
| 13 | 일정 목록 제목 [CalendarPage.tsx] `<h3>일정</h3>` | `일정` | | |
| 14 | 일정 지우기 확인 창 [CalendarPage.tsx] `일정을 지울까요` | `'{제목}' 일정을 지울까요? 지우면 되돌릴 수 없어요.` | | |
| 15 | 일정이 없을 때 [ScheduleList.tsx] `이 날은 일정이 없어요` | `이 날은 일정이 없어요.` | | |
| 16 | 시간 (끝이 없을 때 / 있을 때) [ScheduleList.tsx] `timeRange(s)`, 글자는 [dates.ts] `function timeRange`·[dates.ts] `function timeRange` · 테스트: `dates.test.ts` | `{시작}` / `{시작} ~ {끝}` | | |
| 17 | 밤을 넘기는 일정의 끝 표시 [dates.ts] `function timeRange` · 테스트: `dates.test.ts` | ` (다음 날)` | | |
| 18 | 전날부터 이어지는 일정의 시간 [ScheduleList.tsx] `{CONTINUED_FROM}`, 글자는 [dates.ts] `CONTINUED_FROM` · 테스트: `dates.test.ts` | `(전날부터) ~ {끝}` | | |
| 19 | 이어지는 일정의 시작 안내 [ScheduleList.tsx] `koreanDate(s.date)` · 테스트: `dates.test.ts`, `todayKorea.test.ts` | `{월}월 {일}일 {요일}요일 {시작}에 시작` | | |
| 20 | 일정의 알림 표시 [ScheduleList.tsx] `remindText(s.remindMinutes)` | `알림 {알림 글자}` | | |
| 21 | 나만 보기 일정 표시 [ScheduleList.tsx] `나만 보기` | `나만 보기 (팀원에게는 비공개 일정)` | `나만 보기 (팀원에게는 "비공개 일정"으로 보여요)` | 말이 끊겨서 뜻이 바로 안 들어온다. |
| 22 | 고치기 버튼 [ScheduleList.tsx] `고치기` | `고치기` | | |
| 23 | 고치기 버튼 aria-label [ScheduleList.tsx] `{s.title} 고치기` | `{제목} 고치기` | | |
| 24 | 지우기 버튼 [ScheduleList.tsx] `지우기` | `지우기` | | |
| 25 | 지우기 버튼 aria-label [ScheduleList.tsx] `{s.title} 지우기` | `{제목} 지우기` | | |
| 26 | 고치기 칸 aria-label [ScheduleEditForm.tsx] `schedule-edit-form` | `{제목} 고치기` | | |
| 27 | 고치기 칸: 날짜 [ScheduleEditForm.tsx] `시작일` | `날짜` | | |
| 28 | 고치기 칸: 시작 [ScheduleEditForm.tsx] `value={startTime}` | `시작` | | |
| 29 | 고치기 칸: 끝 [ScheduleEditForm.tsx] `value={endTime}` | `끝 (없어도 돼요)` | `끝 (없어도 돼요, 시작보다 이르면 다음 날)` | 추가 칸(31번)과 같은 칸인데 안내가 다르다. |
| 30 | 고치기 칸: 제목 [ScheduleEditForm.tsx] `제목` | `제목` | | |
| 31 | 추가 칸: 끝 [ScheduleForm.tsx] `value={values.endTime}` | `끝 (없어도 돼요, 시작보다 이르면 다음 날)` | | |
| 32 | 추가 칸: 시작 [ScheduleForm.tsx] `value={values.startTime}` | `시작` | | |
| 33 | 추가 칸: 제목 [ScheduleForm.tsx] `제목` | `제목` | | |
| 34 | 추가 칸: 제목 placeholder [ScheduleForm.tsx] `예: 치과` | `예: 치과, 팀 회의` | | |
| 35 | 알림 고르기 이름 [ScheduleFields.tsx] `알림` | `알림` | | |
| 36 | 알림 고르기 항목 [reminders.ts] `REMIND_CHOICES` · 테스트: `reminders.test.ts` | `알림 없음` `5분 전` `10분 전` `30분 전` `1시간 전` `하루 전` | | |
| 37 | 알림 글자 (목록에 없는 값) [reminders.ts] `function remindText` · 테스트: `reminders.test.ts` | `{분}분 전` | | |
| 38 | 나만 보기 체크 상자 [ScheduleFields.tsx] `나만 보기` | `나만 보기 (팀원에게는 제목 대신 "비공개 일정"과 시간만 보여요)` | | |
| 39 | 추가 버튼 [ScheduleForm.tsx] `일정 추가` | `일정 추가` | | |
| 40 | 고치기 칸: 저장 버튼 [ScheduleEditForm.tsx] `저장` | `저장` | | |
| 41 | 고치기 칸: 취소 버튼 [ScheduleEditForm.tsx] `취소` | `취소` | | |
| 42 | 서버: 판 번호 없이 온 라벨·고치기·지우기 [CalendarController.java] `String OLD_SCREEN` · 테스트: `ScheduleRevisionTests` | `화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.` | `화면이 오래됐어요. 새로고침한 뒤 다시 해 주세요.` | 화면 말투(해요체)와 다르다. |
| 43 | 서버: 요청 번호 모양이 틀린 일정 추가 [CalendarController.java] `isRequestId` | `화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.` | `화면이 오래됐어요. 새로고침한 뒤 다시 해 주세요.` | 42번과 같은 글이 따로 적혀 있다. 말투도 맞춘다. |
| 44 | 서버: 달 값이 틀림 [CalendarController.java] `month 는` | `month 는 2026-12 같은 모양이어야 합니다.` | `달 정보가 올바르지 않아요. 새로고침해 주세요.` | 영어 이름(month)이 그대로 나오고 딱딱하다. |
| 45 | 서버: 날짜가 틀림 [CalendarController.java] `날짜가 올바르지` · 테스트: `CalendarApiTests` | `날짜가 올바르지 않습니다.` | `날짜가 올바르지 않아요.` | 말투를 맞춘다. |
| 46 | 서버: 라벨이 없거나 지워짐 [CalendarController.java] `라벨을 다시 골라` · 테스트: `CalendarApiTests` | `라벨을 다시 골라 주세요.` | `이 라벨은 없어졌어요. 다른 라벨을 골라 주세요.` | 다른 탭에서 라벨을 지운 경우가 많은데 까닭을 안 알려 준다. |
| 47 | 서버: 라벨이 거의 동시에 두 번 붙음 [CalendarController.java] `잠시 후 다시 눌러` | `잠시 후 다시 눌러 주세요.` | | |
| 48 | 서버: 나만 보기 값 없이 온 고치기 [CalendarController.java] `나만 보기를 켤지` · 테스트: `ScheduleRevisionTests` | `나만 보기를 켤지 끌지 다시 골라 주세요.` | | |
| 49 | 서버: 시작 시각 없음 [CalendarController.java] `validate` · 테스트: `CalendarApiTests` | `시작 시각을 입력해 주세요.` | | |
| 50 | 서버: 시작 시각이 틀림 [CalendarController.java] `validate` · 테스트: `CalendarApiTests` | `시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)` | `시작 시각이 올바르지 않아요. (00:00 ~ 23:59)` | 말투를 맞춘다. |
| 51 | 서버: 끝 시각이 틀림 [CalendarController.java] `validate` · 테스트: `CalendarApiTests` | `끝나는 시각이 올바르지 않습니다. (00:00 ~ 23:59)` | `끝나는 시각이 올바르지 않아요. (00:00 ~ 23:59)` | 말투를 맞춘다. |
| 52 | 서버: 시작과 끝이 같음 [CalendarService.java] `checkPeriod` · 테스트: `CalendarApiTests` | `끝나는 시각은 시작 시각과 달라야 합니다.` | `끝나는 시각을 시작 시각과 다르게 골라 주세요.` | 딱딱하고, 무엇을 하면 되는지가 없다. |
| 53 | 서버: 제목 없음 [CalendarController.java] `validate` · 테스트: `CalendarApiTests`, `VisibleNameTests` | `일정 제목을 입력해 주세요.` | | |
| 54 | 서버: 제목이 너무 김 [CalendarController.java] `validate` · 테스트: `CalendarApiTests` | `일정 제목은 50자 이하여야 합니다.` | `일정 제목은 50자까지 쓸 수 있어요.` | 딱딱하다. |
| 55 | 서버: 알림 값이 틀림 [CalendarController.java] `validate` · 테스트: `CalendarApiTests` | `알림 시각을 다시 골라 주세요.` | `알림을 다시 골라 주세요.` | 칸 이름은 "알림"이다. |
| 56 | 서버: 다른 화면에서 날짜 라벨이 바뀜 [CalendarService.java] `dayLabelChanged` | `다른 화면에서 이 날짜의 라벨이 바뀌었어요. 아무것도 바꾸지 않았으니, 새로 불러온 라벨을 확인한 뒤 다시 눌러 주세요.` | `다른 화면에서 이 날짜의 라벨이 바뀌었어요. 새로 불러온 라벨을 보고 다시 눌러 주세요.` | 너무 길다. |
| 57 | 서버: 일정 수 한도 [CalendarService.java] `MAX_PER_USER` · 테스트: `ScheduleLimitTests` | `일정은 모두 {최대 수}개까지 넣을 수 있어요. 지난 일정을 지운 뒤 넣어 주세요.` | | |
| 58 | 서버: 알림 시각이 이미 지남 [CalendarService.java] `checkReminderNotPast` · 테스트: `ReminderServiceTests` | `알림 시각({월}월 {일}일 {시}:{분})이 이미 지났어요. 알림을 더 짧게 고르거나 '알림 없음'으로 해 주세요.` | `알림 시각({월}월 {일}일 {시}:{분})이 이미 지났어요. 시작에 더 가까운 알림을 고르거나 '알림 없음'으로 해 주세요.` | "더 짧게"가 무슨 뜻인지 헷갈린다. |
| 59 | 서버: 하루 일정 수 한도 [CalendarService.java] `checkRoomOn` · 테스트: `ScheduleLimitTests` | `하루에 일정은 {최대 수}개까지 넣을 수 있어요.` | | |
| 60 | 서버: 일정이 없음 (다른 곳에서 지움) [CalendarService.java] `lockMySchedule` | `일정을 찾을 수 없습니다.` | `이 일정은 이미 지워졌어요.` | 말투가 다르고 까닭이 흐리다. |
| 61 | 서버: 다른 화면에서 일정이 바뀜 [CalendarService.java] `lockMySchedule` | `다른 화면에서 이 일정이 바뀌었어요. 아무것도 바꾸지 않았으니, 새로 불러온 내용을 확인한 뒤 다시 해 주세요.` | `다른 화면에서 이 일정이 바뀌었어요. 새로 불러온 내용을 보고 다시 해 주세요.` | 너무 길다. 56번과 모양을 맞춘다. |

## 팀

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 화면 제목 (팀 없음·불러오는 중) [TeamPage.tsx] `tr('팀')` | `팀` | | |
| 2 | 내 팀 불러오는 중 [TeamPage.tsx] `불러오는 중` | `불러오는 중...` | | |
| 3 | 팀 정보를 다시 받지 못함 [TeamPage.tsx] `팀 정보를 다시 받아` | `팀 정보를 다시 받아 오지 못했어요. {까닭}` | | |
| 4 | 다시 시도 버튼 (내 팀) [TeamPage.tsx] `다시 시도` | `다시 시도` | | |
| 5 | 팀이 바뀐 것을 알고 다시 불러옴: 팀 없음 [TeamPage.tsx] `지금은 들어가 있는 팀이` | `{까닭} 지금은 들어가 있는 팀이 없어요.` | | |
| 6 | 팀이 바뀐 것을 알고 다시 불러옴: 팀 있음 [TeamPage.tsx] `지금은 들어가 있는 팀이` | `{까닭} 지금 들어가 있는 팀({팀 이름})을 다시 불러왔어요.` | | |
| 7 | 다른 화면에서 들어간 팀을 불러옴 [TeamPage.tsx] `다른 화면에서 팀에 들어가` | `다른 화면에서 팀에 들어가 있어서 그 팀({팀 이름})을 불러왔어요.` | `다른 화면에서 들어간 팀({팀 이름})을 불러왔어요.` | "들어가 있어서 그 팀"이 어색하다. |
| 8 | 까닭: 팀 정보가 바뀜 [TeamPage.tsx] `팀 정보가 바뀌었어요` | `팀 정보가 바뀌었어요.` | | |
| 9 | 안내 띠 닫기 버튼 [TeamPage.tsx] `tr('닫기')` | `닫기` | | |
| 10 | 팀 없음: 소개 [TeamPage.tsx] `팀을 만들면` | `팀을 만들면 초대 코드가 생겨요. 코드를 받은 친구가 들어오면 서로의 달력을 같이 볼 수 있어요.` | | |
| 11 | 팀 없음: 공유 안내 [TeamPage.tsx] `SHARING_NOTICE` | `팀에 들어가면 팀원이 내 라벨과 일정(제목·시간)을 볼 수 있어요. 팀에 들어가기 전에 넣은 일정도 보여요. 보여 주고 싶지 않은 일정은 내 캘린더에서 "나만 보기"를 고르면, 팀원에게는 "비공개 일정"과 시간만 보여요.` | | |
| 12 | 팀 만들기 칸 제목 [TeamPage.tsx] `새 팀 만들기` | `새 팀 만들기` | | |
| 13 | 팀 이름 칸 [TeamPage.tsx] `팀 이름 (20자 이하)` | `팀 이름 (20자 이하)` | `팀 이름 (20자까지)` | "이하"가 딱딱하다. 다른 칸 안내와 맞춘다. |
| 14 | 만들기 버튼 [TeamPage.tsx] `tr('만들기')` | `만들기` | | |
| 15 | 들어가기 칸 제목 [TeamPage.tsx] `초대 코드로 들어가기` | `초대 코드로 들어가기` | | |
| 16 | 초대 코드 칸 [TeamPage.tsx] `초대 코드 (6자리)` | `초대 코드 (6자리)` | | |
| 17 | 들어가기 버튼 [TeamPage.tsx] `tr('들어가기')` | `들어가기` | | |
| 18 | 팀 이름 (달 제목 앞) [TeamPage.tsx] `{0}년 {1}월`, `{team.name}` (이전 [MonthNav.tsx] `page-head-title`) | `{팀 이름}{년}년 {월}월` | | |
| 19 | 팀 달력 불러오기 실패 [TeamPage.tsx] `{loadError}` | `{까닭}` (서버·연결 오류 문구) | | |
| 20 | 다시 시도 버튼 (팀 달력) [TeamPage.tsx] `다시 시도` | `다시 시도` | | |
| 21 | 팀 달력 불러오는 중 [TeamPage.tsx] `shown === null` | `불러오는 중...` | | |
| 22 | 팀 달력 영역 aria-label [TeamPage.tsx] `<MonthView` | `팀 달력` | | |
| 23 | 날짜 칸 aria-label [MonthView.tsx] `aria-label={dateLabel}` · 테스트: `dates.test.ts`, `todayKorea.test.ts` | `{월}월 {일}일 {요일}요일, {닉네임} {라벨 이름}, …` | `{월}월 {일}일 {요일}요일, {닉네임} {라벨 이름}, …, 일정 있음` | 칸에는 일정 점이 보이는데 읽기 프로그램은 알려 주지 않는다. 내 캘린더는 일정 수를 읽는다. |
| 24 | 날짜 칸 라벨 title [MonthView.tsx] `title={label}` | `{닉네임}: {라벨 이름}` | | |
| 25 | 날짜 칸 라벨 (넓은 화면) [MonthView.tsx] `group.count : label` | `{닉네임 앞 두 글자} {라벨 이름}` | | |
| 26 | 날짜 칸 라벨이 넘칠 때 [MonthView.tsx] `+{0}명의 팀원` | `+{수}` | | |
| 27 | 고른 날짜 제목 [TeamPage.tsx] `{formatMonthDay(selected)}` · 테스트: `dates.test.ts`, `todayKorea.test.ts` | `{월}월 {일}일 {요일}요일` | | |
| 28 | 팀원 라벨이 없을 때 [TeamPage.tsx] `라벨 없음` | `라벨 없음` | | |
| 29 | 팀원 일정 시간 [TeamPage.tsx] `formatSliceTime(slice)` · [calendarUtils.ts] `function formatSliceTime` (이전 [dates.ts] `timeRange`, `continuedRange`) · 테스트: `dates.test.ts` | `{시작} ~ {끝}` / `(전날부터) ~ {끝}` | | |
| 30 | 내 나만 보기 일정 표시 [TeamPage.tsx] `tr('나만 보기')` | `나만 보기 (팀원에게는 비공개 일정)` | `나만 보기 (팀원에게는 "비공개 일정"으로 보여요)` | 캘린더 21번과 같다. |
| 31 | 팀 정보 칸 제목 [TeamPage.tsx] `team-info-title` | `{팀 이름}` | | |
| 32 | 팀 정보 칸 공유 안내 [TeamPage.tsx] `팀원은 내 라벨과` | `팀원은 내 라벨과 일정(제목·시간)을 볼 수 있어요. 숨기고 싶은 일정은 내 캘린더에서 "나만 보기"로 바꿔 주세요.` | | |
| 33 | 초대 코드 이름 [TeamPage.tsx] `tr('초대 코드')` | `초대 코드` | | |
| 34 | 복사 버튼 (누르기 전 / 뒤) [TeamPage.tsx] `복사했어요` | `복사` / `복사했어요` | | |
| 35 | 복사 실패 [TeamPage.tsx] `복사하지 못했어요` | `복사하지 못했어요. 코드를 직접 적어 주세요.` | | |
| 36 | 팀원 수 [TeamPage.tsx] `팀원 {0}명` | `팀원 {수}명` | | |
| 37 | 나가기 버튼 [TeamPage.tsx] `팀에서 나가기` | `팀에서 나가기` | | |
| 38 | 나가기 확인 창 [TeamPage.tsx] `팀에서 나갈까요` | `팀에서 나갈까요? 마지막 한 명이 나가면 팀이 없어져요.` | | |
| 39 | 남의 나만 보기 일정 제목 (서버) [CalendarResponses.java] `HIDDEN_TITLE` · 테스트: `ScheduleRevisionTests`, `TeamApiTests`, `VisibleNameTests` | `비공개 일정` | | |
| 40 | 서버: 팀 이름이 틀림 [TeamController.java] `create` | `팀 이름은 1~20자로 입력해 주세요.` | | |
| 41 | 서버: 이미 팀이 있음 (만들기·들어가기) [TeamService.java] `ALREADY_IN_TEAM` | `이미 팀에 들어가 있습니다. 지금은 팀 하나에만 들어갈 수 있습니다.` | `이미 들어가 있는 팀이 있어요. 팀은 하나만 들어갈 수 있어요.` | 화면에서 6번 뒤 문장(해요체)과 이어 붙어 말투가 섞인다. |
| 42 | 서버: 초대 코드 없음 [TeamController.java] `join` | `초대 코드를 입력해 주세요.` | | |
| 43 | 서버: 초대 코드를 너무 많이 틀림 [TeamController.java] `join` + [TooManyAttempts.java] `answer` · 테스트: `LoginLimitApiTests`, `ProdProfileServerTests`, `SettingsApiTests`, `TeamJoinLimitTests` | `초대 코드를 너무 여러 번 틀렸습니다. {분}분 뒤에 다시 시도해 주세요.` | `초대 코드를 너무 여러 번 틀렸어요. {분}분 뒤에 다시 해 주세요.` | 한 문장 안에서 말투가 섞인다. |
| 44 | 서버: 초대 코드가 틀림 [TeamService.java] `codeNotFound` · 테스트: `TeamApiTests` | `초대 코드를 찾을 수 없습니다.` | `맞는 초대 코드가 없어요. 코드를 다시 확인해 주세요.` | 딱딱하고, 무엇을 하면 되는지가 없다. |
| 45 | 서버: 나갈 팀 번호 없음 [TeamController.java] `leave` | `나갈 팀을 알 수 없습니다. 새로고침한 뒤 다시 해 주세요.` | `나갈 팀을 알 수 없어요. 새로고침한 뒤 다시 해 주세요.` | 말투가 섞인다. |
| 46 | 서버: 나가기 때 팀이 바뀜 [TeamService.java] `TEAM_CHANGED` · 테스트: `TeamApiTests` | `팀 정보가 바뀌었습니다. 다시 확인해 주세요.` | `팀 정보가 바뀌었어요. 다시 확인해 주세요.` | 지금은 화면이 8번 문구로 바꿔 띄워서 안 보이지만, 그대로 두면 같은 뜻이 두 말투로 있다. |
| 47 | 서버: 팀 달력 달 값이 틀림 [TeamController.java] `calendar` | `month 는 2026-12 같은 모양이어야 합니다.` | `달 정보가 올바르지 않아요. 새로고침해 주세요.` | 영어 이름(month)이 그대로 나오고 딱딱하다. |
| 48 | 서버: 팀 달력인데 팀 없음 [TeamController.java] `calendar` | `아직 팀이 없습니다.` | `아직 들어간 팀이 없어요.` | 지금은 화면이 8번 문구로 바꿔 띄우지만, 말투를 맞춘다. |

## 공통으로 본 점

- 화면 글은 거의 다 해요체인데, 서버 오류는 "~습니다"가 많다. 둘이 한 줄에 이어 붙으면(팀 6번+41번, 팀 43번) 말투가 섞여 보인다.
- 같은 오류 글이 여러 곳에 따로 적혀 있다 (`화면이 오래되었습니다…`, `month 는 …`, `날짜가 올바르지 않습니다.`). 한 번 고칠 때 모두 같이 고쳐야 한다.
- "나만 보기" 설명이 세 가지 모양이다 (체크 상자, 목록 표시, 팀 안내 두 곳). 목록 표시는 말이 끊겨 있어서 "…으로 보여요"로 맞추는 게 좋다.
- 같은 칸인데 추가 칸과 고치기 칸의 "끝" 안내가 다르다.
- 다른 화면에서 바뀐 것을 알리는 글이 "바뀌었어요" 한 문장 뒤에 긴 설명이 붙는다. "새로 불러온 ○○을 보고 다시 해 주세요" 한 모양으로 줄이면 읽기 쉽다.
- 라벨이 하나도 없을 때 라벨 고르기 자리와 범례는 아무 글 없이 비어 있다. 빈 화면 안내(예: "설정에서 라벨을 만들어 주세요.")가 있으면 좋다.

</details>

[CalendarController.java]: ../../../src/main/java/com/planner/calendar/CalendarController.java
[CalendarPage.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/CalendarPage.tsx
[CalendarResponses.java]: ../../../src/main/java/com/planner/calendar/CalendarResponses.java
[CalendarService.java]: ../../../src/main/java/com/planner/calendar/CalendarService.java
[calendarUtils.ts]: ../../../frontend/src/ui/utils/calendarUtils.ts
[dates.ts]: ../../../frontend/src/dates.ts
[DayLabelPicker.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/DayLabelPicker.tsx
[MonthGrid.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/MonthGrid.tsx
[MonthNav.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/MonthNav.tsx
[MonthView.tsx]: ../../../frontend/src/ui/components/MonthView.tsx
[reminders.ts]: ../../../frontend/src/reminders.ts
[ScheduleEditForm.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/ScheduleEditForm.tsx
[ScheduleFields.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/ScheduleFields.tsx
[ScheduleForm.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/ScheduleForm.tsx
[ScheduleList.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/ScheduleList.tsx
[TeamController.java]: ../../../src/main/java/com/planner/team/TeamController.java
[TeamPage.tsx]: ../../../frontend/src/TeamPage.tsx
[TeamService.java]: ../../../src/main/java/com/planner/team/TeamService.java
[TooManyAttempts.java]: ../../../src/main/java/com/planner/common/TooManyAttempts.java
