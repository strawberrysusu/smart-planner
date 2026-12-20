# 10. 면접 연습 (쉬운 판)

## 90초를 골랐는데 40초 만에 끝내면 몇 번으로 셀까요?

사이드바의 **면접 연습**에서 질문 하나를 펼쳐요. 처음 연습하는 질문이라고 할게요.
**1분 30초**를 고르고 **연습 시작**을 눌러요. 답을 말하다가 50초가 남았을 때 멈췄어요.
이제 어느 버튼을 누르느냐에 따라 결과가 달라져요.

| 내가 한 일 | 서버에 기록하는 내용 | 처음 0번이던 연습 횟수 |
| --- | --- | --- |
| **다 말했어요**를 눌러요 | 이 질문을 한 번 연습했다고 알려요 | 저장에 성공하면 1번 |
| **그만두기**를 눌러요 | 이번 연습 기록을 보내지 않아요 | 그대로 0번 |
| 아무것도 누르지 않고 연습 칸을 계속 열어 둬요 | 시계가 0초에 도달하면 한 번 연습했다고 알려요 | 저장에 성공하면 1번 |

마이크로 소리를 녹음하거나 말한 내용을 채점하지 않아요. 다음에 읽어 볼 답은 직접 쓰고 **답 저장**을 눌러요.

### 시간과 횟수를 따로 따라가요

파일을 열어 Windows에서는 `Ctrl+F`, Mac에서는 `⌘F`로 아래 이름을 찾아요.

1. [질문 목록](../../frontend/src/InterviewPage.tsx)의 `ready`를 찾아요. `GET /api/interview`로 내 질문을 읽고 아직 준비되지 않았으면 `POST /api/interview/start`로 기본 질문을 준비해요. 이때 시계는 돌지 않아요.
2. [연습 칸](../../frontend/src/InterviewPractice.tsx)의 `function start`는 연습 시작 버튼에 연결돼요. `Date.now()`로 시작 시각을 읽어 `startedAt`에 넣어요. 이때 쓰는 단위인 밀리초는 1초를 1,000조각으로 나눈 한 조각이에요.
3. [시계 계산](../../frontend/src/practice.ts)의 `secondsLeft`는 끝날 시각에서 지금 시각을 빼요. 90초 중 40초가 지나면 `90,000 - 40,000 = 50,000`밀리초, 즉 50초가 남아요. `clockText`가 이를 `0:50`으로 바꿔요.
4. 화면은 약 250밀리초마다 현재 시각을 다시 읽어요. 브라우저가 잠시 멈췄다 돌아와도 실제로 지난 시간만큼 줄일 수 있어요. 0.2초가 남으면 `Math.ceil`이 소수점을 올려 아직 1초로 보여 줘요.
5. 연습 칸의 `finish`는 `record`를 불러요. 7번 질문이라면 `POST /api/interview/questions/7/practice`로 한 번 기록을 부탁해요. `cancel`에는 이 호출이 없어요.
6. [자바에서 요청을 받는 곳](../../src/main/java/com/planner/interview/InterviewController.java)의 `practice`에서 [연습 규칙](../../src/main/java/com/planner/interview/InterviewService.java)의 `practice`로 이동해요. `findMine`이 내 질문인지 확인한 뒤 횟수와 마지막 연습 날짜를 기록해요.
7. 화면은 서버가 돌려준 `practiceCount`를 읽어요. 연습 횟수만 늘 때는 저장된 답의 버전을 나타내는 `answerRevision`이 그대로예요.

### 같은 질문에 두 탭에서 답을 쓰면

- 연습 칸에서 `saveAnswer`를 찾아요. `PUT /api/interview/questions/7/answer`는 7번 질문의 답을 바꾸는 요청이에요. `answer`에는 방금 쓴 글을 담아요. `revision`에는 처음 답을 읽을 때 받은 버전 번호를 담아요.
- 두 탭에서 모두 0번 버전을 읽었어요. A에서 먼저 새 답을 저장하면 1번이 돼요. B에서 0번을 보내면 자바의 `saveAnswer`가 `409`로 거절해요. 먼저 저장한 글을 모르는 사이에 지우지 않게 막은 거예요.
- 최신 답을 다시 읽는 데 성공하면 위 칸에는 A의 글이, 아래 **저장하지 못한 내 글**에는 B의 글이 보여요. 둘을 비교하고 B의 글을 쓰려면 **답 칸에 다시 넣기**를 누른 뒤 **답 저장**까지 눌러요.
- [초안을 맡기는 코드](../../frontend/src/drafts.ts)의 `saveDraft`는 작성 중인 글을 지금 탭에 임시로 보관해요. 브라우저가 저장을 막을 수도 있어요. 다음에 다른 기기에서도 읽으려면 답 저장에 성공했는지 확인해요.

### 기다리지 않고 직접 확인해요

1. 내 연습용 질문에 한 문장을 저장해요. 한 번은 **그만두기**, 다음 한 번은 **다 말했어요**를 눌러요. 다시 열어 답은 같고 횟수만 한 번 늘었는지 확인해요.
2. [시계 시험](../../frontend/tests/practice.test.ts)의 `89_001`은 읽기 쉽게 밑줄을 넣은 숫자 89001이에요. 90초 중 89,001밀리초가 지나면 999밀리초가 남아 1초로 보여야 해요. `frontend` 폴더의 터미널에서 `node --test tests/practice.test.ts`를 실행해요.
3. IntelliJ에서 [InterviewApiTests](../../src/test/java/com/planner/interview/InterviewApiTests.java)의 `practiceCountsAndRemembersTheDay` 옆 ▶를 눌러요. 횟수가 0 → 1 → 2로 변하는지 검사해요. 다른 탭의 답을 보호하는 시험은 `anAnswerFromAStaleScreenDoesNotOverwriteANewerOne`이에요.

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

메뉴 화면에 "면접 연습"이 생겼습니다. AI 없이 혼자 연습하는 쉬운 판입니다. 질문 목록에서 하나를 누르면 그 아래에 연습 칸이 펼쳐지고, 여기서 두 가지를 합니다.

첫째, 시간을 정하고(1분, 1분 30초, 2분) "연습 시작"을 눌러 소리 내어 답해 봅니다. 큰 시계가 거꾸로 흐르고, 시간이 끝나거나 "다 말했어요"를 누르면 연습 한 번으로 적어 둡니다. 목록에는 "연습 3번 · 마지막 12월 9일"처럼 보입니다. "그만두기"를 누르면 세지 않습니다.

둘째, 답을 글로 적어 저장해 둡니다(2000자까지). 연습하는 동안에는 적어 둔 답을 가려서, 보고 읽지 않고 말해 보게 했습니다.

질문은 상황마다 다른 기본 질문 9~10개를 처음에 받습니다(취업 준비 중이면 "1분 동안 자기소개를 해 주세요.", "우리 회사에 지원한 이유는 무엇인가요?" ...). 주로 취업 준비 중인 사람에게 쓸모가 있지만, 대학생(인턴·동아리·장학금 면접), 직장인(이직 면접), 교대 근무(옮길 곳의 면접)도 자기에게 맞는 질문을 받습니다. 질문은 50개까지 더하고 지울 수 있습니다.

파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드를 볼 수 있습니다. 같은 파일도 설명마다 버전이 다를 수 있습니다.

## 파일 지도

서버 쪽 (`src/main/java/com/planner/`)

| 파일 | 하는 일 |
|---|---|
| `interview/PresetInterviewQuestion.java` | 상황별 기본 질문 한 줄 (견본) |
| `interview/PresetInterviewSeeder.java` | 서버가 켜질 때 견본 표가 비어 있으면 채움 |
| `interview/InterviewQuestion.java` | 회원 한 명의 질문 하나와 그 답, 연습 기록 |
| `interview/InterviewService.java` | 질문 읽기, 처음 한 번 복사, 더하기·지우기, 답 저장, 연습 기록 |
| `interview/InterviewController.java` | 면접 연습 화면의 요청을 받는 곳 |
| `interview/InterviewResponses.java` | 화면과 주고받는 값의 모양 |
| `common/PresetCopy.java` | "기본 질문을 이미 받았다"는 표시 (09번 글의 추천과 같이 씀) |

화면 쪽 (`frontend/src/`)

| 파일 | 하는 일 |
|---|---|
| `MenuPage.tsx` | 메뉴에 "면접 연습" 항목 |
| `InterviewPage.tsx` | 질문 목록, 질문 더하기·지우기, 펼친 질문 고르기 |
| `InterviewPractice.tsx` | 펼친 질문 하나의 연습 칸 (시간 재기 + 답 적기) |
| `practice.ts` | 시계 글자, 남은 초, 연습 기록 글자, 늦은 답 합치기 |
| `letters.ts` | 글자 수 세기 (서버와 같은 방법) |
| `leaveGuard.ts`, `App.tsx` | 저장하지 않은 답이 있을 때 아래·왼쪽 메뉴로 다른 칸에 가기 전에 묻기 |

## 새로 생긴 표

| 표 | 한 줄의 뜻 | 코드 |
|---|---|---|
| `preset_interview_questions` | 상황 하나의 기본 질문 하나 | `PresetInterviewQuestion.java` |
| `interview_questions` | 회원 한 명의 질문 하나 (답과 연습 기록 포함) | `InterviewQuestion.java` |

`interview_questions` 한 줄에는 질문 글 말고도 이런 칸이 있습니다.

| 열 | 뜻 |
|---|---|
| `answer` | 적어 둔 답. 안 적었으면 비어 있음 ([`InterviewQuestion.java` 42줄](https://github.com/strawberrysusu/smart-planner/blob/ae66f3debb73dfb673f94c4064edf21594a3eb7d/src/main/java/com/planner/interview/InterviewQuestion.java#L42)) |
| `answer_revision` | 답을 몇 번 저장했는지. 처음 0 (48줄) |
| `practice_count` | 연습한 횟수 (52줄) |
| `last_practiced_on` | 마지막으로 연습한 날, 한국 날짜 (55줄) |

## 주소

| 주소 | 하는 일 |
|---|---|
| `GET /api/interview` | 내 질문 전부 (아직 기본 질문을 받기 전이면 `ready: false`) |
| `POST /api/interview/start` | 처음 쓰기: 내 상황의 기본 질문을 복사해 줌 (이미 받았으면 그대로) |
| `POST /api/interview/questions` | 질문 더하기 |
| `DELETE /api/interview/questions/7` | 7번 질문 지우기 (답과 연습 기록도 같이 없어짐) |
| `PUT /api/interview/questions/7/answer` | 7번 질문의 답 저장 (읽어 간 판 번호를 같이 보냄) |
| `POST /api/interview/questions/7/practice` | 7번 질문을 한 번 연습했다고 적기 |

처음 한 번만 복사하는 방법은 09번 글의 추천과 똑같습니다. 화면([`InterviewPage.tsx` 77줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/frontend/src/InterviewPage.tsx#L77))이 `GET`으로 받아 보고 `ready`가 `false`면 80줄에서 `POST /api/interview/start`를 보냅니다. 서버([`InterviewService.java` 63줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewService.java#L63))는 회원 줄을 잠그고, `preset_copies` 표시가 없을 때만 내 상황의 견본을 복사합니다. 그래서 탭 두 개가 동시에 열어도 한 번만 복사되고, 질문을 다 지워도 되살아나지 않습니다. 견본 표가 비어 있어서 복사할 것이 없으면 표시를 남기지 않는 것도 같습니다(75줄). 견본은 [`PresetInterviewSeeder.java` 32~68줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/PresetInterviewSeeder.java#L32-L68)에 상황별로 적혀 있고, 25줄에서 표가 비어 있을 때만 넣습니다.

## 따라가 보기: 시간 재며 연습하기

1. 목록의 질문([`InterviewPage.tsx` 303줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/frontend/src/InterviewPage.tsx#L303))을 누르면 164줄의 `toggle`이 그 질문을 펼치고, 321줄에서 연습 칸 `InterviewPractice`를 그립니다. `key`(322줄)가 질문 번호라서 질문마다 연습 칸이 새로 만들어집니다.
2. 시간을 고르고 "연습 시작"을 누르면 [`InterviewPractice.tsx` 163줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/frontend/src/InterviewPractice.tsx#L163)의 `start`가 "시작한 때"를 적어 둡니다.
3. 92줄의 `useEffect`가 0.25초마다 남은 시간을 다시 계산해서([`practice.ts` 28줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/practice.ts#L28) `secondsLeft`) 시계를 바꿉니다. 남은 시간을 "1초마다 1씩 빼기"가 아니라 "시작한 때부터 몇 초 지났나"로 계산하기 때문에, 다른 탭을 보느라 브라우저가 타이머를 늦게 불러도 시간이 밀리지 않습니다.
4. 101줄에서 남은 시간이 0이 되면 멈추고 56줄의 `record`가 `POST .../practice`를 보냅니다. "다 말했어요"(173줄)도 같은 `record`를 부르고, "그만두기"(180줄)는 부르지 않습니다.
5. 서버의 [`InterviewService.java` 134줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewService.java#L134) `practice`가 135줄에서 회원 줄을 잠그고, 137줄에서 횟수를 1 늘리고 마지막 연습 날을 오늘(한국 날짜, `Clock`)로 적습니다. 바뀐 질문을 돌려주면 화면이 목록의 "연습 N번 · 마지막 ..."을 바꿉니다.

시계는 1초마다 바뀌어서 화면 읽기 프로그램이 계속 읽으면 시끄럽기 때문에 읽지 않게 했고(300줄), 끝났을 때의 안내만 읽게 했습니다.

시간을 재는 중에 다른 질문을 누르거나, "← 메뉴로"를 누르거나, 아래·왼쪽 메뉴로 다른 칸에 가려 하면 "연습 시간을 재고 있어요. 멈추고 넘어갈까요?"를 묻습니다([`InterviewPage.tsx` 135줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/InterviewPage.tsx#L135) `canLeave`). 넘어가면 연습 칸이 사라지면서 타이머도 멈추고, 그 연습은 세지 않습니다.

## 따라가 보기: 답 저장과 "옛 화면" 막기

같은 질문의 답을 탭 두 개(또는 휴대폰과 PC)에서 고치는 경우를 생각해 봅니다.

| 순서 | 탭 A | 탭 B |
|---|---|---|
| 1 | 답을 열어 둠 (판 번호 1) | 같은 답을 열어 둠 (판 번호 1) |
| 2 | 답을 고쳐 저장 → 판 번호 2 | |
| 3 | | 탭 A가 고친 것을 모른 채 자기 글을 저장 |

아무 장치가 없으면 3번에서 탭 B의 글이 탭 A가 저장한 새 답을 말없이 덮어씁니다. 그래서 답에는 "판 번호"(`answer_revision`)가 있습니다.

1. 화면은 답을 받을 때 판 번호도 같이 받아 둡니다(`InterviewPractice.tsx`의 `base`).
2. "답 저장"을 누르면 191줄의 `saveAnswer`가 204줄에서 "내가 읽어 간 판 번호"를 같이 보냅니다.
3. 서버의 [`InterviewService.java` 120줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewService.java#L120) `saveAnswer`는 121줄에서 회원 줄을 잠근 뒤, 123줄에서 지금 판 번호가 보낸 번호와 다르면 409("다른 곳에서 이 답을 먼저 고쳤습니다. ...")로 거절합니다. 같으면 127줄에서 답을 바꾸고 판 번호를 1 늘립니다([`InterviewQuestion.java` 95줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewQuestion.java#L95)).
4. 409를 받은 화면(239줄)은 243줄에서 내 질문을 다시 받아 와 최신 답(탭 A의 답)을 답 칸에 넣고, 내가 쓴 글은 246줄에서 "저장하지 못한 내 글" 상자에 남겨 둡니다. 다시 받아 오는 동안에도 답 칸은 잠겨 있어서, 그사이 쓴 글이 최신 답에 덮이지 않습니다. 내가 쓴 글은 사라지지 않습니다. 내 글이 맞다면 "답 칸에 다시 넣기"를 누른 뒤 다시 저장하면 됩니다. 이때는 최신 답을 본 뒤에 사람이 고른 것이라 "말없이 덮어쓰기"가 아닙니다.

잠금이 왜 필요할까요. 같은 판 번호로 저장 두 개가 같은 순간에 오면, 잠금이 없을 때는 둘 다 "번호가 같네" 하고 통과합니다. 회원 줄을 먼저 잠그면 하나씩 차례로 처리되어 뒤에 온 쪽은 이미 늘어난 번호를 보고 409가 됩니다. 진짜 MySQL에서 같은 판 번호로 저장 두 개를 동시에 10번 보냈을 때 10번 모두 하나는 200, 하나는 409였고 남은 답은 이긴 쪽의 답이었습니다. 잠금이나 번호 비교를 일부러 빼고 자동 테스트를 돌리면 테스트가 실패합니다.

연습 기록은 판 번호를 늘리지 않습니다. 탭 B에서 연습만 했다면 탭 A의 답 저장은 그대로 됩니다.

답 칸의 다른 규칙들:

| 규칙 | 어디서 |
|---|---|
| 2000자까지 (사람이 보는 글자로 셈, 이모지도 한 글자) | [`InterviewController.java` 109줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/src/main/java/com/planner/interview/InterviewController.java#L109), 숫자는 [`InterviewQuestion.java` 27줄](https://github.com/strawberrysusu/smart-planner/blob/b88304eaf943c9aef86d647874d8c6b83b1ade9a/src/main/java/com/planner/interview/InterviewQuestion.java#L27). 화면은 `letters.ts`로 같은 방법으로 세어 "123 / 2000자"를 보여 주고, 답 칸도 `letterLimit`으로 2000자에서 막음(붙여 넣은 긴 글은 들어갈 만큼만, 한글은 조합이 끝날 때). 화면의 숫자는 칸에 쓴 그대로(앞뒤 빈칸 포함) 세므로 서버가 세는 수와 같거나 조금 큼. 다시 넣은 초안 등으로 이미 넘친 글은 빨갛게 보이고 저장이 막히며, 더 칠 수는 없고 지우기만 됨 (Codex 3차 14번) |
| 앞뒤 빈칸은 뗌. 빈 답을 저장하면 적어 둔 답을 지움 | [`InterviewController.java` 107줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewController.java#L107) |
| 답이나 판 번호가 빠진 요청은 400 | 100줄, 103줄 |
| 저장하는 동안 답 칸, 저장, 연습 시작, 지우기가 잠김 | `InterviewPractice.tsx`의 `saving` |
| 저장하지 않은 글이 있으면 다른 질문을 펼치거나, "← 메뉴로"를 누르거나, 아래·왼쪽 메뉴로 다른 칸에 갈 때 물어봄 | [`InterviewPage.tsx` 135줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/InterviewPage.tsx#L135) `canLeave`, 150줄에서 `leaveGuard.ts`에 등록, App 은 [`App.tsx` 211줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L211) `goTo`에서 물어봄 |
| 저장하지 않은 글이 있으면 새로고침하거나 브라우저 탭을 닫을 때 브라우저가 "떠날까요?"를 물음 | [`InterviewPage.tsx` 156줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/InterviewPage.tsx#L156) (`beforeunload`) |

## 질문 더하기와 지우기

| 규칙 | 어디서 |
|---|---|
| 질문 1~100자, 글자나 숫자가 하나 이상 | [`InterviewController.java` 134줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewController.java#L134), 숫자는 [`InterviewQuestion.java` 24줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewQuestion.java#L24) |
| 한 사람 50개까지 | [`InterviewService.java` 90줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewService.java#L90), 숫자는 [`InterviewQuestion.java` 21줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewQuestion.java#L21) |
| 같은 질문 금지 (대소문자 무시) | [`InterviewService.java` 96줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewService.java#L96), DB 약속은 [`InterviewQuestion.java` 17줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewQuestion.java#L17) |
| 남의 질문 번호는 없는 것처럼 404 (답 저장, 연습, 지우기 모두) | [`InterviewService.java` 142줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/interview/InterviewService.java#L142) `findMine` |

질문을 지우면 그 질문의 답과 연습 기록도 같이 지워지므로 확인 창으로 한 번 묻습니다([`InterviewPage.tsx` 207줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/InterviewPage.tsx#L207)).

지울 때는 화면이 본 답의 판 번호도 같이 보냅니다(`DELETE /api/interview/questions/7?revision=2`). 서버는 회원 줄을 잠근 뒤 지금 판 번호와 비교해서, 다르면 아무것도 지우지 않고 409("다른 곳에서 이 질문의 답이 바뀌었어요. 지우지 않았으니, 새 답을 확인한 뒤 다시 지워 주세요.")로 답합니다(`InterviewService.java` 의 `deleteQuestion`). 예전에는 답이 비어 있던 옛 화면에서 지우기를 누르면, 그사이 다른 탭에서 저장한 답까지 보지도 못한 채 같이 지워졌습니다(Codex 3차 7번). 409를 받은 화면은 목록을 다시 받아 새 답을 보여 줍니다. 펼쳐 둔 칸이 있으면 그 칸의 답도 새 답으로 바뀌고, 쓰던 글은 "저장하지 못한 내 글" 상자로 옮겨집니다. 사람이 새 답을 본 뒤에 다시 지울지 고릅니다. 판 번호를 보내지 않은 예전 화면은 400("화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.")입니다. 연습 기록은 판 번호를 올리지 않으므로, 연습만 한 질문은 그대로 지워집니다.

## 늦은 답과 옛 화면

08번 글의 규칙을 그대로 따릅니다.

- 목록을 받아 오거나 바꾸는 요청마다 번호를 매기고([`InterviewPage.tsx` 39줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/InterviewPage.tsx#L39) `latest`), 그 뒤에 보낸 요청이 있으면 늦은 답은 버립니다.
- 연습 기록이나 답 저장의 답이 늦게 와서 목록에 넣을 때는 [`practice.ts` 147줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/frontend/src/practice.ts#L147)의 `mergeQuestion`이 "더 새 값"만 받아들입니다. 판 번호와 연습 횟수는 늘기만 하므로 더 큰 쪽이 더 새 값입니다. 그래서 연습 기록 답이 늦게 와도 그사이 저장한 새 답을 옛 답으로 되돌리지 않습니다.
- 질문 목록 전부를 다시 받을 때(질문 더하기·지우기, 다시 불러오기)도 같은 규칙으로 질문마다 합칩니다([`practice.ts` 55줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/practice.ts#L55) `mergeList`, [`InterviewPage.tsx` 112줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/InterviewPage.tsx#L112), 186줄). 답을 저장하는 사이에 질문을 더하면, 저장 전에 읽힌 목록이 늦게 도착할 수 있는데, 그래도 방금 저장한 답이 옛 답으로 돌아가지 않습니다.
- 다른 탭에서 이미 지운 질문에 연습·답 저장·지우기를 하면 404가 옵니다. 화면은 목록을 다시 받아 오고([`InterviewPage.tsx` 100줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/frontend/src/InterviewPage.tsx#L100) `reload`), 그 질문이 없어졌으면 연습 칸을 접고 "질문을 찾을 수 없습니다."를 목록 위에 보여 줍니다([`InterviewPractice.tsx` 84줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/frontend/src/InterviewPractice.tsx#L84), 253줄). 그 질문에 쓰던 글은 버리지 않고 아래 "쓰던 글이 사라지지 않게"의 상자로 옮깁니다.
- 답 저장을 누르고 답이 오기 전에 다른 질문을 펼쳐도("저장하지 않고 넘어갈까요?"에 그렇다고 함), 서버에는 저장되고 목록에도 들어갑니다. 닫힌 칸의 늦은 답은 지금 펼친 질문의 "저장하지 않은 글" 표시를 건드리지 않습니다([`InterviewPractice.tsx` 63줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/InterviewPractice.tsx#L63) `alive`).

## 쓰던 글이 사라지지 않게 (Codex 3차 1·2번)

답을 오래 쓰다 보면 두 가지 일로 글이 사라졌습니다. 첫째, 글을 쓰는 동안에는 서버에 요청이 하나도 가지 않아서 30분이 지나면 로그아웃되었고, "답 저장"을 누르는 순간 로그인 화면으로 가면서 글이 없어졌습니다. 같은 계정으로 다시 로그인해도 돌아오지 않았습니다. 둘째, 다른 탭에서 그 질문을 지운 뒤 저장을 누르면 404가 오고 칸이 닫히면서 글도 같이 없어졌습니다. 지금은 이렇게 막습니다.

1. 글자를 칠 때마다 쓰던 글을 이 브라우저 탭의 sessionStorage 에 맡겨 둡니다(`InterviewPractice.tsx` 의 `remember`, 맡기는 곳은 `drafts.ts`). 열쇠 이름에 회원 번호와 질문 번호가 들어가서, 다른 계정의 화면은 이 글을 읽지 않습니다. 탭을 닫으면 브라우저가 지우고, 저장에 성공하거나 "로그아웃"을 직접 누르면 화면이 지웁니다.
2. 질문 칸을 열 때 맡겨 둔 글이 있으면 다시 넣어 줍니다(`practice.ts` 의 `restoreAnswerDraft`). 그사이 다른 곳에서 답이 저장됐으면(판 번호가 다름) 409 때와 같이 최신 답을 답 칸에 넣고, 쓰던 글은 "저장하지 못한 내 글" 상자에 둡니다. 다시 로그인하면 화면 위쪽에 "저장하지 않은 면접 답이 이 탭에 남아 있어요"가 보이고, 질문 목록에는 "저장하지 않은 글 있음"이 붙습니다.
3. 글을 쓰는 동안 몇 분에 한 번 "아직 쓰고 있어요"(`GET /api/auth/alive`)를 보냅니다(`api.ts` 의 `noteUserActivity`, 보이는 탭에서 입력·클릭·키보드·스크롤을 감지합니다). 사람이 한 요청이라 서버의 30분 시계가 처음부터 다시 셉니다. 서버가 알려 준 시간(30분)의 3분의 1, 많아야 5분에 한 번만 보내고, 문지기 셋(로그인·30분·계정 확인)을 다른 요청과 똑같이 지납니다. 기기 로그인 유지가 켜져 있고 유효하면 짧은 세션이 끝나도 복원합니다. 복원할 수 없으면 로그인 화면으로 가지만, 글은 1번처럼 남아 있습니다.
4. 질문 목록을 새로 받을 때마다, 맡겨 둔 글 중 목록에 없는 질문(다른 곳에서 지움)의 글은 목록 위의 "저장하지 못한 내 글" 상자로 옮깁니다(`InterviewPage.tsx` 의 `keepOrphans`). 지워진 질문이 무엇이었는지와 글이 보이고, "복사"로 다른 질문에 붙여 넣거나 "버리기"로 지울 수 있습니다.

## 휴대폰과 PC

질문 한 줄 전체가 누르는 버튼이라 손가락으로 누르기 쉽습니다. 375px 폭에서도 가로로 넘치는 곳이 없고, "1분 30초" 고르기도 한 줄에 들어가게 여백을 줄였습니다(`App.css`의 "면접 연습" 구역).

## 자동 테스트

| 테스트 | 확인하는 것 |
|---|---|
| `InterviewApiTests` (서버, 14개) | 상황마다 기본 질문 8~10개가 규칙에 맞음, 시더를 다시 돌려도 늘지 않음, 처음 쓰기는 한 번만(다 지워도 되살아나지 않음, 견본이 비어 있을 때는 표시를 남기지 않음), 설문 전 400, 더하기·지우기, 지운 질문에 답·연습·지우기 404, 잘못된 질문 400과 이모지 100자는 됨, 같은 질문 409, 50개 제한, 옛 판 번호로 저장하면 409이고 새 답이 그대로 남음, 답 2000자 제한·빈 답·줄바꿈, 연습 횟수와 한국 날짜, 남의 질문 404, 동시에 처음 쓰기 4번·질문 4개·같은 질문 2개·같은 판 번호 저장 2개(10번)·연습 5번, 로그인·헤더 |
| `practice.test.ts` (화면) | 연습 시간 글자, 시계 글자, 남은 초(늦게 불려도, 시계가 뒤로 가도), 연습 기록 글자, 늦은 답 합치기(질문 하나, 목록 전부) |
| `letters.test.ts` (화면) | 이모지·드문 한자도 한 글자, 칸 제한(`letterLimit`): 𠮷 30개·이모지 50개가 다 들어감, 끝·가운데에 넣기, 붙여 넣기, 고른 글 바꿔 쓰기, 이미 넘친 글, 이모지를 반으로 자르지 않음, 한글 조합 중에는 자르지 않고 끝날 때 자름 |

## 직접 해 보기

1. 메뉴 > 면접 연습을 열면 내 상황의 질문이 보입니다.
2. 질문을 눌러 1분을 고르고 "연습 시작"을 누릅니다. 시계가 줄어들고, "다 말했어요"를 누르면 목록에 "연습 1번 · 마지막 오늘 날짜"가 보입니다.
3. 답을 적고 "답 저장"을 누릅니다. 다른 질문을 눌렀다가 돌아와도 답이 있습니다.
4. 같은 창에 탭 두 개를 열어 같은 질문을 펼치고, 탭 A에서 답을 고쳐 저장한 뒤 탭 B에서 저장해 봅니다. 탭 B에 최신 답이 들어오고, 탭 B에서 쓴 글은 "저장하지 못한 내 글"에 남습니다.

## 아직 없는 것

AI가 답을 평가해 주는 기능, 녹음, 연습할 때마다의 기록 목록(지금은 횟수와 마지막 날만), 질문 순서 바꾸기는 없습니다. 저장하지 않은 글은 그 브라우저 탭에만 맡겨 두므로, 다른 브라우저나 다른 탭에서는 이어 쓸 수 없고 탭을 닫으면 사라집니다. 같은 PC 의 같은 탭을 다른 사람이 쓰면 그 사람의 화면에는 보이지 않지만, 개발자 도구로 sessionStorage 를 열면 읽을 수 있습니다(직접 "로그아웃"을 누르면 지워집니다).

</details>
