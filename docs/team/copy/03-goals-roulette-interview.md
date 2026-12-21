# 화면 문구 — 목표, 룰렛(추천), 면접 연습

## 목표, 추천, 면접 연습은 어디에서 열까요?

[SidebarContent.tsx](../../../frontend/src/ui/components/SidebarContent.tsx)에서 `더 보기`를 찾아요. `['goals', tr('목표'), 'flag']`처럼 기능을 구분할 이름, 화면에 보여 줄 말, 그림 이름이 차례로 들어 있어요. [PlannerApp.tsx](../../../frontend/src/PlannerApp.tsx)의 `featurePanel`이 선택한 이름에 맞춰 내용을 열어요. 면접 연습은 설정 안에 있어요. [SettingsPage.tsx](../../../frontend/src/SettingsPage.tsx)에서 `changeSection('interview')`를 찾아보세요. 메뉴에 적힌 이름과 열린 창의 제목을 각각 확인하세요.

| 확인할 장면 | 찾아볼 글자 | 문장이 만들어지는 곳 |
| --- | --- | --- |
| 목표를 추가한 직후 | `목표를 만들었어요.` | [GoalsPage.tsx](../../../frontend/src/GoalsPage.tsx)가 방금 입력한 제목을 문장 앞에 붙여요. |
| 목표 날짜까지 남은 날 | `dDayText` | [goals.ts](../../../frontend/src/goals.ts)에서 한국 날짜를 기준으로 D-1, D-day, 1일 지남을 구분해요. 날짜가 없을 때의 `날짜 없음`은 [GoalsPage.tsx](../../../frontend/src/GoalsPage.tsx)에 있어요. |
| 추천을 뽑은 뒤 | `당첨`, `한 번 더` | [RecommendPage.tsx](../../../frontend/src/RecommendPage.tsx)에서 결과를, [RouletteWheel.tsx](../../../frontend/src/RouletteWheel.tsx)에서 다시 돌리는 단추를 확인해요. 아래 표의 ‘오늘 일정에 넣기’는 이전 룰렛에 있던 기능이에요. |
| 면접 질문 목록 | `저장하지 않은 글 있음` | [InterviewPage.tsx](../../../frontend/src/InterviewPage.tsx)에서 열지 않은 질문에 남은 초안을 알려줘요. |
| 면접 연습 중 | `다 말했어요`, `그만두기`, `답 저장` | [InterviewPractice.tsx](../../../frontend/src/InterviewPractice.tsx)에서 타이머로 횟수를 남기는 일과 입력한 답을 저장하는 일을 따로 처리해요. |

### 문장 속 숫자는 어떻게 바뀔까요?

- 목표일을 12월 10일로 정했다면 9일은 `D-1`, 당일은 `D-day`, 11일은 `1일 지남`이에요. [goals.test.ts](../../../frontend/tests/goals.test.ts)의 `dDayText`를 보면 컴퓨터 날짜를 바꾸지 않고도 세 가지를 비교할 수 있어요.
- 면접 연습 시간 90초를 찾으려면 [practice.ts](../../../frontend/src/practice.ts)의 `durationText`를 열어 봐요. 숫자 90을 ‘1분 30초’로 바꾸는 곳이에요. ‘연습 시작’ 문구와 계산한 시간이 합쳐져 버튼에 나타나요.

**혼자 확인하기**. [InterviewPractice.tsx](../../../frontend/src/InterviewPractice.tsx)에서 `이번 연습은 세지 않아요`와 `답을 저장했어요`가 나오는 조건을 비교해 봐요. 타이머를 멈추는 동작이 글까지 저장했다고 오해하게 만들지 않는지 확인해요.

[문구 검색과 테스트 확인 방법으로 돌아가기](README.md)

<details>
<summary>처음 조사한 표와 팀 제안 펼치기</summary>

> 처음 조사한 문구와 팀 제안은 그대로예요. 파일 이름을 눌러 열고 옆의 검색어를 찾아보세요. 테스트 이름은 조사 당시 기준이에요. **당시 코드**는 조사한 버전으로 연결해요.

2026-12-09에 코드에서 모음

- 화면 코드는 `frontend/src/`, 서버 코드는 `src/main/java/com/planner/` 아래에 있다.
- 앱 화면은 거의 다 해요체("~어요", "~해 주세요")를 쓴다. 바꿀 문구도 해요체로 맞췄다.
- `common/*`(시도 횟수 제한 등)의 문구는 로그인·설정·팀 화면에서만 쓰여서, 이 세 화면에는 나오지 않는다.
- 2026-12-11에 자동 테스트와 맞춰 보았다. "어디" 칸에 `테스트: …`가 붙은 문구는 테스트가 그 문장(또는 그 일부)을 그대로 확인한다. 이런 문구를 바꿀 때는 적힌 테스트 파일 안의 같은 문장도 함께 바꿔야 PR 의 테스트가 통과한다. 방법은 이 폴더의 README 에 있다.

## 목표

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 맨 위 뒤로 가기 버튼 [GoalsPage.tsx] `<BackLink` | `← 메뉴로` | | |
| 2 | 화면 제목 [GoalsPage.tsx] `tr('목표')` | `목표` | | |
| 3 | 제목 아래 안내 [GoalsPage.tsx] `이루고 싶은 것을` | `이루고 싶은 것을 적고 날짜를 정해 두면 며칠 남았는지 보여 줘요. 다 하면 체크해 주세요.` | | |
| 4 | 불러오는 중 [GoalsPage.tsx] `불러오는 중` | `불러오는 중...` | | |
| 5 | 목록 제목과 개수 [GoalsPage.tsx] `goal-list-title` | `내 목표 {개수} / {한도}` | | |
| 6 | 목표가 없을 때 [GoalsPage.tsx] `아직 목표가 없어요` | `아직 목표가 없어요. 아래에서 만들어 주세요.` | | |
| 7 | 다 한 목표의 표시 [GoalsPage.tsx] `dday done` | `다 했어요` | | |
| 8 | 남은 날 표시 [goals.ts] `function dDayText` · 테스트: `goals.test.ts` | `D-{남은 날}` | | |
| 9 | 목표 날짜가 오늘일 때 [goals.ts] `function dDayText` · 테스트: `goals.test.ts` | `D-day` | | |
| 10 | 목표 날짜가 지났을 때 [goals.ts] `function dDayText` · 테스트: `goals.test.ts` | `{지난 날}일 지남` | | |
| 11 | 목표 날짜 글자 [goals.ts] `function goalDateText` · 테스트: `goals.test.ts` | `{다른 해면 "2027년 "}{월}월 {일}일 {요일}까지` | | |
| 12 | 날짜를 안 정한 목표 [GoalsPage.tsx] `날짜 없음` | `날짜 없음` | | |
| 13 | 지우기 버튼 (화면 읽기용 이름) [GoalsPage.tsx] `{0} 지우기` | `{목표} 지우기` | | |
| 14 | 지우기 버튼 [GoalsPage.tsx] `tr('지우기')` | `지우기` | | |
| 15 | 지우기 확인 창 [GoalsPage.tsx] `목표를 지울까요` | `'{목표}' 목표를 지울까요?` | | |
| 16 | 만든 뒤 알림 [GoalsPage.tsx] `목표를 만들었어요` | `'{목표}' 목표를 만들었어요.` | | |
| 17 | 체크한 뒤 알림 [GoalsPage.tsx] `목표를 다 했어요` | `'{목표}' 목표를 다 했어요. 축하해요!` | | |
| 18 | 체크를 푼 뒤 알림 [GoalsPage.tsx] `목표를 다 했어요` | `'{목표}' 목표를 아직 안 한 것으로 돌렸어요.` | `'{목표}' 목표를 안 한 상태로 되돌렸어요.` | "아직 안 한 것으로 돌렸어요"가 어색하다. |
| 19 | 지운 뒤 알림 [GoalsPage.tsx] `목표를 지웠어요` | `'{목표}' 목표를 지웠어요.` | | |
| 20 | 만들기 칸 제목 [GoalsPage.tsx] `goal-new-title` | `새 목표` | | |
| 21 | 한도가 찼을 때 [GoalsPage.tsx] `목표는 {0}개` | `목표는 {한도}개까지 만들 수 있어요. 새로 만들려면 하나를 지워 주세요.` | | |
| 22 | 목표 입력 칸 이름 [GoalsPage.tsx] `목표 ({0}자 이하)` | `목표 ({최대}자 이하)` | | |
| 23 | 목표 입력 칸 placeholder [GoalsPage.tsx] `토익 900점` | `예: 토익 900점, 매일 30분 걷기` | | |
| 24 | 날짜 입력 칸 이름 [GoalsPage.tsx] `목표 날짜` | `목표 날짜 (없어도 돼요)` | | |
| 25 | 만들기 버튼 [GoalsPage.tsx] `목표 만들기` | `목표 만들기` | | |
| 26 | 서버 오류: 다 했는지 값이 없음 [GoalController.java] `changeDone` · 테스트: `GoalApiTests` | `다 했는지 골라 주세요.` | | |
| 27 | 서버 오류: 목표가 비었음 [GoalController.java] `validate` · 테스트: `GoalApiTests` | `목표를 입력해 주세요.` | | |
| 28 | 서버 오류: 너무 김 [GoalController.java] `validate` · 테스트: `GoalApiTests` | `목표는 {최대}자 이하여야 합니다.` | `목표는 {최대}자까지 쓸 수 있어요.` | 합니다체라 화면 말투와 다르다. |
| 29 | 서버 오류: 기호만 있음 [GoalController.java] `validate` · 테스트: `GoalApiTests` | `목표에는 글자나 숫자가 하나 이상 있어야 합니다.` | `목표에 글자나 숫자를 하나 이상 넣어 주세요.` | 딱딱하다. 할 일을 바로 말한다. |
| 30 | 서버 오류: 날짜가 틀림 [GoalController.java] `validate` · 테스트: `GoalApiTests` | `날짜가 올바르지 않습니다.` | `날짜를 다시 확인해 주세요.` | 합니다체이고 딱딱하다. |
| 31 | 서버 오류: 같은 이름 [GoalService.java] `SAME_TITLE` · 테스트: `GoalApiTests` | `이미 같은 목표가 있습니다.` | `이미 같은 목표가 있어요.` | 말투 맞춤. |
| 32 | 서버 오류: 한도 [GoalService.java] `MAX_PER_USER` · 테스트: `GoalApiTests` | `목표는 {한도}개까지 만들 수 있습니다.` | `목표는 {한도}개까지 만들 수 있어요.` | 21번 화면 문구와 같게. |
| 33 | 서버 오류: 없는 목표 [GoalService.java] `findMine` · 테스트: `GoalApiTests` | `목표를 찾을 수 없습니다.` | `이미 지워진 목표예요.` | 화면은 이때 목록을 새로 불러온다. 왜 없는지 알려 준다. |

## 룰렛 (메뉴 이름은 "추천")

"오늘 일정에 넣기"의 서버 오류는 일정 서버(`/api/schedules`)가 보낸다. 그 문구는 캘린더 표에서 다룬다.

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 화면 제목 [RecommendPage.tsx] `tr('추천 룰렛')` | `추천` | | |
| 2 | 제목 아래 안내 **당시 코드** [RecommendPage.tsx][old-RecommendPage.tsx] `고르기 어려울 때` | `고르기 어려울 때 돌려 보세요. 목록은 내 상황에 맞춰 준비했고, 아래에서 마음대로 고칠 수 있어요.` | | |
| 3 | 불러오는 중 [RecommendPage.tsx] `룰렛을 준비하고` | `불러오는 중...` | | |
| 4 | 목록이 하나도 없을 때 [RecommendPage.tsx] `추천 목록이 아직` | `추천 목록이 아직 준비되지 않았어요.` | `내 상황에 맞는 추천 목록이 아직 없어요.` | "준비되지 않았어요"는 기다리면 생길 것처럼 들린다. |
| 5 | 룰렛 칸 제목 [RecommendPage.tsx] `추천 룰렛판` | `무엇을 고를까요?` | | |
| 6 | 목록 고르기 (화면 읽기용 이름) [RecommendPage.tsx] `tr('추천 목록')` | `추천 목록` | | |
| 7 | 룰렛 창: 목록이 비었을 때 [RecommendPage.tsx] `항목을 추가해 주세요` | `목록이 비어 있어요. 아래에서 항목을 더해 주세요.` | | |
| 8 | 룰렛 창: 돌리기 전 [RecommendPage.tsx] `오늘 뭐 먹지?` | `"돌리기"를 눌러 보세요` | `"돌리기"를 눌러 보세요.` | 7번은 마침표가 있고 이것만 없다. |
| 9 | 멈춘 결과 (화면 읽기용, 안 보임) [RecommendPage.tsx] `trPreset(winner.title)` | `추천: {항목}` | | |
| 10 | 돌리기 버튼: 도는 중 [RouletteWheel.tsx] `룰렛 돌리기` | `돌리는 중...` | | |
| 11 | 돌리기 버튼: 한 번 돌린 뒤 [RouletteWheel.tsx] `룰렛 돌리기` | `다시 돌리기` | | |
| 12 | 돌리기 버튼: 처음 [RouletteWheel.tsx] `룰렛 돌리기` | `돌리기` | | |
| 13 | 일정 넣기 칸 제목 **당시 코드** [RecommendPage.tsx][old-RecommendPage.tsx] `<h3>오늘 일정에 넣기</h3>` | `오늘 일정에 넣기` | | |
| 14 | 일정 넣기 안내 **당시 코드** [RecommendPage.tsx][old-RecommendPage.tsx] `날짜는 누르는 날` | `날짜는 누르는 날(오늘, 한국 시간)이고, 제목은 고른 글자 그대로예요. 끝나는 시각이 시작보다 이르면 다음 날에 끝나요.` | `오늘(한국 시간) 일정으로, 고른 것을 제목으로 넣어요. 끝이 시작보다 이르면 다음 날 끝나요.` | 길고 "고른 글자 그대로"가 어색하다. |
| 15 | 시작 시각 칸 **당시 코드** [RecommendPage.tsx][old-RecommendPage.tsx] `value={startTime}` | `시작` | | |
| 16 | 끝 시각 칸 **당시 코드** [RecommendPage.tsx][old-RecommendPage.tsx] `value={endTime}` | `끝 (없어도 돼요)` | | |
| 17 | 나만 보기 체크 **당시 코드** [RecommendPage.tsx][old-RecommendPage.tsx] `<PrivateCheck` · [ScheduleFields.tsx] `나만 보기` | `나만 보기 (팀원에게는 제목 대신 "비공개 일정"과 시간만 보여요)` | | |
| 18 | 일정 넣기 성공 **당시 코드** [RecommendPage.tsx][old-RecommendPage.tsx] `function addToToday` | `{날짜} {시간}에 "{제목}" 일정을 넣었어요. 내 캘린더에서 볼 수 있어요.` | `{날짜} {시간}에 '{제목}' 일정을 넣었어요. 내 캘린더에서 볼 수 있어요.` | 이 화면의 다른 알림(24, 25번)은 작은따옴표를 쓴다. |
| 19 | 일정 넣기 버튼 **당시 코드** [RecommendPage.tsx][old-RecommendPage.tsx] `today-form` | `오늘 일정에 넣기` | | |
| 20 | 항목 목록 제목과 개수 [RecommendPage.tsx] `rw-list-heading` | `{목록 이름} 목록 {개수} / {한도}` | | |
| 21 | 항목이 없을 때 [RecommendPage.tsx] `항목을 추가해 주세요` | `항목이 없어요. 아래에서 더해 주세요.` | | |
| 22 | 항목 지우기 (화면 읽기용 이름) [RecommendPage.tsx] `{0} 지우기` | `{항목} 지우기` | | |
| 23 | 항목 지우기 버튼 [RecommendPage.tsx] `rw-remove` | `지우기` | | |
| 24 | 항목 더한 뒤 알림 [RecommendPage.tsx] `추가 완료` | `'{항목}' 항목을 더했어요.` | | |
| 25 | 항목 지운 뒤 알림 [RecommendPage.tsx] `삭제 완료` | `'{항목}' 항목을 지웠어요.` | | |
| 26 | 한도가 찼을 때 [RecommendPage.tsx] `rw-limit` | `한 목록에는 {한도}개까지 넣을 수 있어요. 더하려면 하나를 지워 주세요.` | | |
| 27 | 새 항목 입력 칸 이름 [RecommendPage.tsx] `tr('새 항목')` | `새 항목 ({최대}자 이하)` | | |
| 28 | 새 항목 placeholder [RecommendPage.tsx] `새 항목을 입력하세요` | `예: 마라탕, 30분 산책` | | |
| 29 | 더하기 버튼 [RecommendPage.tsx] `tr('추가')` | `더하기` | | |
| 30 | 서버 오류: 항목이 비었음 [RecommendController.java] `validate` · 테스트: `RecommendApiTests` | `추천 항목을 입력해 주세요.` | `항목을 입력해 주세요.` | 화면은 "항목"이라고만 부른다. |
| 31 | 서버 오류: 너무 김 [RecommendController.java] `validate` · 테스트: `RecommendApiTests` | `추천 항목은 {최대}자 이하여야 합니다.` | `항목은 {최대}자까지 쓸 수 있어요.` | 합니다체이고, 화면과 부르는 이름이 다르다. |
| 32 | 서버 오류: 기호만 있음 [RecommendController.java] `validate` · 테스트: `RecommendApiTests` | `추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다.` | `항목에 글자나 숫자를 하나 이상 넣어 주세요.` | 딱딱하다. 할 일을 바로 말한다. |
| 33 | 서버 오류: 같은 이름 [RecommendService.java] `SAME_TITLE` · 테스트: `RecommendApiTests` | `이미 같은 항목이 있습니다.` | `이미 같은 항목이 있어요.` | 말투 맞춤. |
| 34 | 서버 오류: 설문 전 [RecommendService.java] `설문을 먼저` · 테스트: `RecommendApiTests` | `설문을 먼저 마쳐 주세요.` | | |
| 35 | 서버 오류: 없는 목록 [RecommendService.java] `추천 목록을 찾을` · 테스트: `RecommendApiTests` | `추천 목록을 찾을 수 없습니다.` | `이미 없어진 목록이에요.` | 합니다체. 화면은 이때 목록을 새로 불러온다. |
| 36 | 서버 오류: 한도 [RecommendService.java] `MAX_PER_CATEGORY` · 테스트: `RecommendApiTests` | `한 목록에는 항목을 {한도}개까지 넣을 수 있습니다.` | `한 목록에는 {한도}개까지 넣을 수 있어요.` | 26번 화면 문구와 같게. |
| 37 | 서버 오류: 없는 항목 [RecommendService.java] `추천 항목을 찾을` · 테스트: `RecommendApiTests` | `추천 항목을 찾을 수 없습니다.` | `이미 지워진 항목이에요.` | 합니다체. 왜 없는지 알려 준다. |

## 면접 연습

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 맨 위 뒤로 가기 버튼 [InterviewPage.tsx] `<BackLink` | `← 메뉴로` | | |
| 2 | 화면 제목 [InterviewPage.tsx] `tr('면접 연습')` | `면접 연습` | | |
| 3 | 제목 아래 안내 [InterviewPage.tsx] `질문을 눌러` | `질문을 눌러 시간을 재며 소리 내어 답해 보세요. 답을 글로 적어 두면 다음에 다시 볼 수 있어요.` | | |
| 4 | 불러오는 중 [InterviewPage.tsx] `불러오는 중` | `불러오는 중...` | | |
| 5 | 질문 목록 제목과 개수 [InterviewPage.tsx] `question-list-title` | `내 질문 {개수} / {한도}` | | |
| 6 | 질문이 없을 때 [InterviewPage.tsx] `질문이 없어요` | `질문이 없어요. 아래에서 더해 주세요.` | | |
| 7 | 지워진 질문의 글 상자 안내 [InterviewPage.tsx] `쓰던 질문이` | `저장하지 못한 내 글이에요. 쓰던 질문이 다른 곳에서 지워졌어요. 필요하면 복사해서 다른 질문에 붙여 넣어 주세요.` | `쓰던 질문이 다른 곳에서 지워져서 저장하지 못한 글이에요. 필요하면 복사해서 다른 질문에 붙여 넣어 주세요.` | 이유와 결과가 따로 떨어져 있어 한 번에 안 읽힌다. |
| 8 | 지워진 질문 이름 [InterviewPage.tsx] `지워진 질문` | `지워진 질문: {질문}` | | |
| 9 | 지워진 질문의 글 칸 (화면 읽기용 이름) [InterviewPage.tsx] `저장하지 못한 내 글 ` | `저장하지 못한 내 글 ({질문})` | | |
| 10 | 복사 버튼 [InterviewPage.tsx] `tr('복사')` | `복사` | | |
| 11 | 버리기 버튼 [InterviewPage.tsx] `tr('버리기')` | `버리기` | | |
| 12 | 복사 성공 [InterviewPage.tsx] `복사했어요` | `복사했어요. 다른 질문의 답 칸에 붙여 넣을 수 있어요.` | | |
| 13 | 복사 실패 [InterviewPage.tsx] `복사하지 못했어요` | `복사하지 못했어요. 글 칸을 길게 눌러(PC 는 Ctrl+C) 직접 복사해 주세요.` | `복사하지 못했어요. 글 칸을 길게 눌러(PC는 Ctrl+C) 직접 복사해 주세요.` | 띄어쓰기: "PC는"은 붙여 쓴다. |
| 14 | 버리기 확인 창 [InterviewPage.tsx] `이 글을 버릴까요` | `이 글을 버릴까요? 버리면 되돌릴 수 없어요.` | | |
| 15 | 질문 버튼 [InterviewPage.tsx] `trPreset(q.question)` | `{번호}. {질문}` | | |
| 16 | 연습 기록: 아직 없음 [practice.ts] `function practiceSummary` · 테스트: `practice.test.ts` | `아직 연습 안 함` | | |
| 17 | 연습 기록 [practice.ts] `function practiceSummary` · 테스트: `practice.test.ts` | `연습 {횟수}번 · 마지막 {월}월 {일}일` | | |
| 18 | 답이 있을 때 덧붙는 말 [InterviewPage.tsx] `답 적어 둠` | ` · 답 적어 둠` | | |
| 19 | 저장 안 한 글이 있을 때 덧붙는 말 [InterviewPage.tsx] `저장하지 않은 글 있음` | ` · 저장하지 않은 글 있음` | | |
| 20 | 확인 창: 시간 재는 중에 떠날 때 [InterviewPage.tsx] `연습 시간을 재고` | `연습 시간을 재고 있어요. 멈추고 넘어갈까요? (이번 연습은 세지 않아요)` | | |
| 21 | 확인 창: 저장 안 한 답이 있을 때 [InterviewPage.tsx] `저장하지 않은 답이` | `저장하지 않은 답이 있어요. 저장하지 않고 넘어갈까요?` | | |
| 22 | 질문 지우기 확인 창 [InterviewPage.tsx] `이 질문을 지울까요` | `이 질문을 지울까요?`(줄바꿈)`"{질문}"`(줄바꿈)`적어 둔 답과 연습 기록도 같이 지워져요.` | | |
| 23 | 질문 더한 뒤 알림 [InterviewPage.tsx] `function addQuestion` | `질문을 더했어요. 목록 맨 아래에 있어요.` | | |
| 24 | 질문 지운 뒤 알림 [InterviewPage.tsx] `질문을 지웠어요` | `질문을 지웠어요.` | | |
| 25 | 더하기 칸 제목 [InterviewPage.tsx] `question-new-title` | `질문 더하기` | | |
| 26 | 한도가 찼을 때 [InterviewPage.tsx] `질문은 {0}개` | `질문은 {한도}개까지 만들 수 있어요. 더하려면 하나를 지워 주세요.` | | |
| 27 | 새 질문 입력 칸 이름 [InterviewPage.tsx] `새 질문` | `새 질문 ({최대}자 이하)` | | |
| 28 | 새 질문 placeholder [InterviewPage.tsx] `우리 회사를` | `예: 우리 회사를 어떻게 알게 되었나요?` | | |
| 29 | 질문 더하기 버튼 [InterviewPage.tsx] `tr('질문 더하기')` | `질문 더하기` | | |
| 30 | 연습 칸 (화면 읽기용 이름) [InterviewPractice.tsx] `시간 재며 연습하기` | `시간 재며 연습하기` | | |
| 31 | 연습 칸 안내 [InterviewPractice.tsx] `시간을 정하고` | `시간을 정하고 소리 내어 답해 보세요. 다 말했거나 시간이 끝나면 연습 한 번으로 적어 둬요.` | | |
| 32 | 시간 고르기 (화면 읽기용 이름) [InterviewPractice.tsx] `tr('연습 시간')` | `연습 시간` | | |
| 33 | 시간 고르기 칸 글자 [practice.ts] `function durationText` · 테스트: `practice.test.ts` | `{분}분` / `{분}분 {초}초` (지금은 `1분`, `1분 30초`, `2분`) | | |
| 34 | 남은 시간 시계 [practice.ts] `function clockText` · 테스트: `practice.test.ts` | `{분}:{초}` | | |
| 35 | 다 말했을 때 버튼 [InterviewPractice.tsx] `다 말했어요` | `다 말했어요` | | |
| 36 | 그만두기 버튼 [InterviewPractice.tsx] `그만두기` | `그만두기` | | |
| 37 | 시작 버튼 [InterviewPractice.tsx] `연습 시작` | `연습 시작 ({시간})` | | |
| 38 | 연습을 적은 뒤 알림 [InterviewPractice.tsx] `연습을 적어 두었어요` | `{앞말}연습을 적어 두었어요. 이 질문은 지금까지 {횟수}번 연습했어요.` | | |
| 39 | 38번 앞말: 시간이 끝났을 때 [InterviewPractice.tsx] `시간이 다 됐어요` | `시간이 다 됐어요. ` | | |
| 40 | 그만둔 뒤 알림 [InterviewPractice.tsx] `연습을 멈췄어요` | `연습을 멈췄어요. 이번 연습은 세지 않아요.` | | |
| 41 | 답 칸 이름 [InterviewPractice.tsx] `내 답 (적어` | `내 답 (적어 두면 다음에 다시 볼 수 있어요)` | | |
| 42 | 글자 수 [InterviewPractice.tsx] `letters, answerMax` | `{글자 수} / {최대}자` | | |
| 43 | 저장 안 한 글 표시 [InterviewPractice.tsx] `아직 저장하지 않은 글` | `아직 저장하지 않은 글이 있어요.` | | |
| 44 | 저장 못 한 글 상자 안내 [InterviewPractice.tsx] `최신 답을 위 칸에` | `저장하지 못한 내 글이에요. 다른 곳에서 저장한 최신 답을 위 칸에 불러왔어요. 내 글이 맞다면 "답 칸에 다시 넣기"를 누른 뒤 저장해 주세요.` | `다른 곳에서 먼저 저장해서 내 글을 저장하지 못했어요. 위 칸에는 그 답을 불러왔어요. 내 글로 바꾸려면 "답 칸에 다시 넣기"를 누르고 저장해 주세요.` | "내 글이 맞다면"의 뜻이 불분명하다. |
| 45 | 저장 못 한 글 칸 (화면 읽기용 이름) [InterviewPractice.tsx] `value={unsaved}` | `저장하지 못한 내 글` | | |
| 46 | 다시 넣기 버튼 [InterviewPractice.tsx] `tr('답 칸에 다시 넣기')` | `답 칸에 다시 넣기` | | |
| 47 | 버리기 버튼 [InterviewPractice.tsx] `tr('버리기')` | `버리기` | | |
| 48 | 답 저장 버튼 [InterviewPractice.tsx] `tr('답 저장')` | `답 저장` | | |
| 49 | 질문 지우기 버튼 [InterviewPractice.tsx] `이 질문 지우기` | `이 질문 지우기` | | |
| 50 | 쓰던 글을 되살렸을 때 [InterviewPractice.tsx] `저장하지 않고 두었던` | `저장하지 않고 두었던 글을 다시 불러왔어요. 확인한 뒤 "답 저장"을 눌러 주세요.` | | |
| 51 | 쓰던 글을 되살렸는데 그사이 답이 바뀜 [InterviewPractice.tsx] `쓰다 둔 글` | `쓰다 둔 글을 다시 불러왔어요. 그사이 다른 곳에서 답이 저장되어서 아래 상자에 넣어 두었어요.` | `그사이 다른 곳에서 답이 저장되어서, 쓰다 둔 글은 아래 상자에 넣어 두었어요.` | 무엇을 상자에 넣었는지 불분명하다. |
| 52 | 최신 답을 받음 (쓰던 글 있음) [InterviewPractice.tsx] `쓰던 글은 아래` | `다른 곳에서 저장한 최신 답을 불러왔어요. 쓰던 글은 아래 상자에 남겨 두었어요.` | | |
| 53 | 최신 답을 받음 [InterviewPractice.tsx] `최신 답을 불러왔어요.'` | `다른 곳에서 저장한 최신 답을 불러왔어요.` | | |
| 54 | 답이 너무 김 [InterviewPractice.tsx] `답은 {0}자` | `답은 {최대}자까지 쓸 수 있어요.` | | |
| 55 | 빈 답을 저장했을 때 [InterviewPractice.tsx] `답을 지웠어요` | `답을 지웠어요.` | | |
| 56 | 답 저장 성공 [InterviewPractice.tsx] `답을 지웠어요` | `답을 저장했어요.` | | |
| 57 | 서버 오류: 옛 화면에서 지우기 [InterviewController.java] `deleteQuestion` | `화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.` | `화면이 오래됐어요. 새로고침한 뒤 다시 해 주세요.` | 한 문장 안에서 말투가 섞였다. |
| 58 | 서버 오류: 답 없음 [InterviewController.java] `saveAnswer` · 테스트: `InterviewApiTests` | `답을 보내 주세요.` | | |
| 59 | 서버 오류: 옛 화면에서 저장 [InterviewController.java] `saveAnswer` · 테스트: `InterviewApiTests` | `화면을 새로고침한 뒤 다시 저장해 주세요.` | | |
| 60 | 서버 오류: 답이 너무 김 [InterviewController.java] `saveAnswer` · 테스트: `InterviewApiTests` | `답은 {최대}자 이하여야 합니다.` | `답은 {최대}자까지 쓸 수 있어요.` | 54번 화면 문구와 같게. |
| 61 | 서버 오류: 질문이 비었음 [InterviewController.java] `validateQuestion` · 테스트: `InterviewApiTests` | `질문을 입력해 주세요.` | | |
| 62 | 서버 오류: 질문이 너무 김 [InterviewController.java] `validateQuestion` · 테스트: `InterviewApiTests` | `질문은 {최대}자 이하여야 합니다.` | `질문은 {최대}자까지 쓸 수 있어요.` | 합니다체라 화면 말투와 다르다. |
| 63 | 서버 오류: 기호만 있음 [InterviewController.java] `validateQuestion` · 테스트: `InterviewApiTests` | `질문에는 글자나 숫자가 하나 이상 있어야 합니다.` | `질문에 글자나 숫자를 하나 이상 넣어 주세요.` | 딱딱하다. 할 일을 바로 말한다. |
| 64 | 서버 오류: 같은 질문 [InterviewService.java] `SAME_QUESTION` · 테스트: `InterviewApiTests` | `이미 같은 질문이 있습니다.` | `이미 같은 질문이 있어요.` | 말투 맞춤. |
| 65 | 서버 오류: 지우려는데 답이 바뀜 [InterviewService.java] `ANSWER_CHANGED` | `다른 곳에서 이 질문의 답이 바뀌었어요. 지우지 않았으니, 새 답을 확인한 뒤 다시 지워 주세요.` | `다른 곳에서 이 질문의 답이 바뀌어서 지우지 않았어요. 새 답을 확인한 뒤 다시 지워 주세요.` | "지우지 않았으니,"가 어색하다. |
| 66 | 서버 오류: 설문 전 [InterviewService.java] `설문을 먼저` · 테스트: `InterviewApiTests` | `설문을 먼저 마쳐 주세요.` | | |
| 67 | 서버 오류: 한도 [InterviewService.java] `MAX_PER_USER` · 테스트: `InterviewApiTests` | `질문은 {한도}개까지 만들 수 있습니다.` | `질문은 {한도}개까지 만들 수 있어요.` | 26번 화면 문구와 같게. |
| 68 | 서버 오류: 답 저장이 겹침 [InterviewService.java] `saveAnswer` · 테스트: `InterviewApiTests` | `다른 곳에서 이 답을 먼저 고쳤습니다. 최신 답을 불러온 뒤 다시 저장해 주세요.` | `다른 곳에서 이 답을 먼저 고쳤어요. 최신 답을 불러왔으니 확인한 뒤 다시 저장해 주세요.` | 합니다체. 화면이 최신 답을 알아서 불러오므로 "불러온 뒤"는 맞지 않다. |
| 69 | 서버 오류: 없는 질문 [InterviewService.java] `findMine` · 테스트: `InterviewApiTests` | `질문을 찾을 수 없습니다.` | `이미 지워진 질문이에요.` | 합니다체. 왜 없는지 알려 준다. |

## 공통으로 본 점

- 화면 문구는 모두 해요체인데, 서버 오류 문구는 대부분 합니다체("~이어야 합니다", "찾을 수 없습니다")라서 같은 칸에서 말투가 섞여 보인다.
- 같은 한도를 화면은 "{n}개까지 만들 수 있어요", 서버는 "{n}개까지 만들 수 있습니다"로 따로 적는다. 글자 수도 화면은 "{n}자 이하", "{n}자까지 쓸 수 있어요", 서버는 "{n}자 이하여야 합니다"로 세 가지다.
- 새로 넣는 동작을 목표는 "만들기", 추천·면접은 "더하기", 캘린더는 "일정 추가"라고 부른다. 하나로 정하면 좋다.
- 룰렛 화면의 메뉴·제목은 "추천"이고 서버 오류는 "추천 항목", 화면 칸은 "항목"이라 부르는 이름이 섞여 있다.
- 지우기를 누르면 목표·면접 질문은 확인 창이 뜨지만, 룰렛 항목은 바로 지워진다. (문구가 아니라 동작 차이라 참고로만 적는다.)
- 알림 안의 이름은 대부분 작은따옴표('...')로 감싸는데, 일정 넣기 알림만 큰따옴표("...")를 쓴다.

</details>

[GoalController.java]: ../../../src/main/java/com/planner/goal/GoalController.java
[goals.ts]: ../../../frontend/src/goals.ts
[GoalService.java]: ../../../src/main/java/com/planner/goal/GoalService.java
[GoalsPage.tsx]: ../../../frontend/src/GoalsPage.tsx
[InterviewController.java]: ../../../src/main/java/com/planner/interview/InterviewController.java
[InterviewPage.tsx]: ../../../frontend/src/InterviewPage.tsx
[InterviewPractice.tsx]: ../../../frontend/src/InterviewPractice.tsx
[InterviewService.java]: ../../../src/main/java/com/planner/interview/InterviewService.java
[old-RecommendPage.tsx]: https://github.com/strawberrysusu/smart-planner/blob/7590e9deafdef90dc53a5132cb9ee886853aea41/frontend/src/RecommendPage.tsx
[practice.ts]: ../../../frontend/src/practice.ts
[RecommendController.java]: ../../../src/main/java/com/planner/recommend/RecommendController.java
[RecommendPage.tsx]: ../../../frontend/src/RecommendPage.tsx
[RecommendService.java]: ../../../src/main/java/com/planner/recommend/RecommendService.java
[RouletteWheel.tsx]: ../../../frontend/src/RouletteWheel.tsx
[ScheduleFields.tsx]: https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/ScheduleFields.tsx
