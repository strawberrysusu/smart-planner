# 화면 문구 — 시작 확인, 로그인, 가입, 설문

## 처음 열었을 때 제목이 어디에 보이나요?

같은 `pentask`라도 **탭 제목**, **처음 확인하는 동안의 제목**, **로그인 입력 칸 위의 제목**이 따로 있어요. 아래 순서대로 파일을 열고 Ctrl+F(맥은 ⌘F)로 가운데 칸을 찾아봐요.

| 화면에서 보이는 곳 | 찾아볼 글자 | 확인할 파일 |
| --- | --- | --- |
| 브라우저 탭 | `pentask — 캘린더` | [index.html](../../../frontend/index.html)의 `title`이에요. 코드의 `&amp;`는 화면에 `&`로 보여요. |
| 첫 접속과 계정 확인 | `확인 중...`, `다시 시도` | [App.tsx](../../../frontend/src/App.tsx)가 로그인 상태를 기다리거나 서버에 다시 물어봐요. |
| 로그인 칸 위 제목과 체크 상자 | `pentask</h1>`, `이 기기에서 로그인 유지` | [LoginForm.tsx](../../../frontend/src/LoginForm.tsx)에서 제목과 공용 PC 주의 문장을 같이 확인해요. |
| 이메일 로그인 아래 | `GoogleLoginSlot` | [GoogleLoginEntry.tsx](../../../frontend/src/GoogleLoginEntry.tsx)에 버튼 자리가 있고 [GoogleAuth.tsx](../../../frontend/src/GoogleAuth.tsx)가 로그인 가능 여부를 확인하고 버튼을 준비해요. |
| 처음이면 회원가입 | `비밀번호 확인이 일치하지 않습니다.` | [SignupForm.tsx](../../../frontend/src/SignupForm.tsx)에서 두 입력을 비교해요. 서로 다르면 가입 요청을 보내기 전에 멈춰요. |
| 첫 로그인 후 설문 | `처음 한 번만 물어볼게요`, `시작하기` | [SurveyForm.tsx](../../../frontend/src/SurveyForm.tsx)에 있어요. 이미 설문을 마친 회원은 이 화면을 건너뛰어요. |

### 같은 화면에서 보이는 두 종류의 안내

- `가입이 완료되었습니다. 로그인해 주세요.`는 [App.tsx](../../../frontend/src/App.tsx)가 가입 화면에서 돌아올 때 넘겨주는 값이에요. `onSignedUp`을 찾아보세요.
- `이메일 또는 비밀번호가 올바르지 않습니다.`는 [AuthController.java](../../../src/main/java/com/planner/auth/AuthController.java)의 `login`에서 와요. 두 경우에 같은 문장을 보내서 어떤 이메일이 가입돼 있는지 드러내지 않아요.

**혼자 확인하기**. [googleAuth.test.ts](../../../frontend/tests/googleAuth.test.ts)에서 `설정을 기다리거나 기능이 꺼져 있으면`을 검색해요. 설정 확인 중에는 어떤 안내가 나오고 기능이 꺼졌을 때는 어떤 방식으로 로그인할 수 있는지 읽어 봐요. 실제 Google 계정 연결 없이도 테스트가 기대하는 동작을 살펴볼 수 있어요.

[문구 검색과 테스트 확인 방법으로 돌아가기](README.md)

<details>
<summary>처음 조사한 표와 팀 제안 펼치기</summary>

> 처음 조사한 문구와 팀 제안은 그대로예요(서비스 이름만 지금 이름으로 고쳤어요). 파일 이름을 눌러 열고 옆의 검색어를 찾아보세요. 테스트 이름은 조사 당시 기준이에요.

2026-12-09에 코드에서 모음

- 앱에서 가장 많이 쓰는 말투는 해요체다 (코드 안 문장 끝: 해요체 약 150개, 합니다체 약 70개). 바꿀 문구는 해요체로 맞췄다.
- "다시 시도해 주세요"와 "다시 해 주세요"가 섞여 있어서, 바꿀 문구는 "다시 해 주세요"로 맞췄다.
- 2026-12-11에 자동 테스트와 맞춰 보았다. "어디" 칸에 `테스트: …`가 붙은 문구는 테스트가 그 문장(또는 그 일부)을 그대로 확인한다. 이런 문구를 바꿀 때는 적힌 테스트 파일 안의 같은 문장도 함께 바꿔야 PR 의 테스트가 통과한다. 방법은 이 폴더의 README 에 있다.

## 시작 확인 화면

앱을 열면 로그인했는지 먼저 확인하는 화면이다.

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 브라우저 탭 제목 [index.html] `<title>` | `pentask` | | |
| 2 | 제목 [App.tsx] `if (startError !== '')`, `if (me === undefined)` | `pentask` | | |
| 3 | 확인하는 동안 안내 [App.tsx] `확인 중...` | `확인 중...` | `불러오는 중...` | 무엇을 확인하는지 알 수 없다. 설문 화면의 "불러오는 중..."과 맞춘다. |
| 4 | 실패했을 때 버튼 [App.tsx] `tr('다시 시도')` | `다시 시도` | | |
| 5 | 서버에 닿지 못함 [App.tsx] `startErrorMessage` | `서버에 연결할 수 없습니다. 서버가 켜져 있는지 확인한 뒤 다시 시도해 주세요.` | `서버에 연결할 수 없어요. 잠시 뒤 다시 해 주세요.` | 쓰는 사람은 서버를 켤 수 없다. 해요체로. |
| 6 | 서버 오류(500번대) [App.tsx] `startErrorMessage` | `서버 안에서 오류가 났습니다. (상태 코드 {상태}) 잠시 뒤 다시 시도해 주세요.` | `서버에 문제가 생겼어요. 잠시 뒤 다시 해 주세요. (코드 {상태})` | 해요체로. 번호는 맨 뒤로 빼서 문장이 끊기지 않게. |
| 7 | 서버 답이 이상함 [App.tsx] `startErrorMessage` | `서버 응답을 이해하지 못했습니다. 화면 서버의 /api 연결 설정을 확인해 주세요.` | `서버 답을 읽지 못했어요. 잠시 뒤 다시 해 주세요.` | "/api 연결 설정"은 개발자용 말이다. |
| 8 | 그 밖의 실패 [App.tsx] `startErrorMessage` | `로그인 상태를 확인하지 못했습니다. (상태 코드 {상태}) 주소가 맞는지 확인한 뒤 다시 시도해 주세요.` | `로그인 상태를 확인하지 못했어요. 주소가 맞는지 보고 다시 해 주세요. (코드 {상태})` | 해요체로. 번호는 맨 뒤로. |

## 로그인

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 제목 [LoginForm.tsx] `pentask</h1>` | `pentask` | | |
| 2 | 입력 칸 이름 [LoginForm.tsx] `name="email"` | `이메일` | | |
| 3 | 입력 칸 이름 [LoginForm.tsx] `name="password"` | `비밀번호` | | |
| 4 | 로그인 버튼 [LoginForm.tsx] `sending ? tr('확인 중...')` | `로그인` | | |
| 5 | 로그인 버튼, 보내는 동안 [LoginForm.tsx] `sending ? tr('확인 중...')` | `확인 중...` | `로그인하는 중...` | 가입("가입하는 중..."), 설문("저장하는 중...")과 모양을 맞춘다. |
| 6 | 가입 화면으로 가는 링크 [LoginForm.tsx] `처음이면 회원가입` | `처음이면 회원가입` | `계정이 없나요? 회원가입` | 말이 중간에 끊긴 느낌이다. |
| 7 | 서버 오류: 빈칸 [AuthController.java] `이메일과 비밀번호를` | `이메일과 비밀번호를 입력해 주세요.` | | |
| 8 | 서버 오류: 너무 많이 시도 [AuthController.java] `로그인 시도가 너무` + [TooManyAttempts.java] `answer` · 테스트: `LoginLimitApiTests`, `ProdProfileServerTests`, `SettingsApiTests`, `TeamJoinLimitTests` | `로그인 시도가 너무 많습니다. {분}분 뒤에 다시 시도해 주세요.` | `로그인을 너무 많이 시도했어요. {분}분 뒤에 다시 해 주세요.` | 해요체로. |
| 9 | 서버 오류: 틀림 [AuthController.java] `이메일 또는 비밀번호가` · 테스트: `AuthApiTests`, `LoginLimitApiTests` | `이메일 또는 비밀번호가 올바르지 않습니다.` | `이메일이나 비밀번호가 맞지 않아요.` | 해요체로, 더 쉬운 말로. |
| 10 | 위쪽 안내: 가입 끝 [App.tsx] `가입이 완료되었습니다` | `가입이 완료되었습니다. 로그인해 주세요.` | `가입했어요. 이제 로그인해 주세요.` | 해요체로, 짧게. |
| 11 | 위쪽 안내: 로그아웃함 [App.tsx] `tr('로그아웃했습니다.')` | `로그아웃했습니다.` | `로그아웃했어요.` | 해요체로. |
| 12 | 위쪽 안내: 다른 탭에서 로그아웃 [App.tsx] `why === 'broadcast'` | `다른 탭에서 로그아웃했습니다. 다시 로그인해 주세요.` | `다른 탭에서 로그아웃했어요. 다시 로그인해 주세요.` | 해요체로. |
| 13 | 위쪽 안내: 로그인이 풀림 [App.tsx] `why === 'broadcast'` | `로그인이 풀렸습니다. 다시 로그인해 주세요.` | `로그인이 풀렸어요. 다시 로그인해 주세요.` | 해요체로. |
| 14 | 위쪽 안내: 쓰다가 로그인이 풀림 [App.tsx] `로그인이 만료되었습니다` | `로그인이 만료되었습니다. 다시 로그인해 주세요.` | `로그인이 풀렸어요. 다시 로그인해 주세요.` | 13번과 같은 일을 "만료"라고 다르게 부른다. |
| 15 | 위쪽 안내(서버): 30분 안 씀 [LoginCheckInterceptor.java] `idleLimit.toMinutes()` · 테스트: `SessionEndTests`, `SessionIdleServerTests` | `{분}분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요.` | `{분}분 동안 쓰지 않아서 로그아웃됐어요. 다시 로그인해 주세요.` | 해요체로. |
| 16 | 위쪽 안내(서버): 회원이 없어짐 [LoginCheckInterceptor.java] `String LOGIN_REQUIRED` | `로그인이 필요합니다.` | `로그인이 풀렸어요. 다시 로그인해 주세요.` | 이미 로그인 화면에 떠서 "필요합니다"가 무슨 뜻인지 알기 어렵다. |
| 17 | 위쪽 안내(서버): 비밀번호 바뀜 [LoginCheckInterceptor.java] `LOGIN_ACCESS_CHANGED` · 테스트: `SessionEndTests` | `다른 곳에서 비밀번호가 바뀌어서 로그아웃되었습니다. 새 비밀번호로 다시 로그인해 주세요.` | `다른 곳에서 비밀번호가 바뀌어서 로그아웃됐어요. 새 비밀번호로 다시 로그인해 주세요.` | 해요체로. |
| 18 | 로그인 뒤 위쪽 띠: 저장 안 한 면접 답 [App.tsx] `draftReminder` | `저장하지 않은 면접 답이 이 탭에 남아 있어요. 메뉴 > 면접 연습에서 이어서 쓸 수 있어요.` | | |
| 19 | 로그인 뒤 위쪽 띠: 다른 탭에서 다른 계정 로그인 [App.tsx] `다른 탭에서 {0}` | `다른 탭에서 {닉네임} 계정으로 로그인해서, 이 탭도 {닉네임} 계정 화면으로 바꿨어요.` | | |
| 20 | 위쪽 띠 닫기 버튼 [App.tsx] `tr('닫기')` | `닫기` | | |

## 가입

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 제목 [SignupForm.tsx] `tr('회원가입')` | `회원가입` | | |
| 2 | 입력 칸 이름 [SignupForm.tsx] `name="email"` | `이메일` | | |
| 3 | 입력 칸 이름 [SignupForm.tsx] `name="password"` | `비밀번호 (8자 이상, 1234처럼 쉬운 것은 안 돼요)` | `비밀번호 (8자 이상, 12345678처럼 쉬운 것은 안 돼요)` | 1234는 8자보다 짧아서 "쉬운 것"의 예로 맞지 않는다. |
| 4 | 입력 칸 이름 [SignupForm.tsx] `name="passwordConfirm"` | `비밀번호 확인` | | |
| 5 | 입력 칸 이름 [SignupForm.tsx] `name="nickname"` | `닉네임 (20자 이하)` | | |
| 6 | 두 비밀번호가 다름 [SignupForm.tsx] `비밀번호 확인이 일치하지` | `비밀번호 확인이 일치하지 않습니다.` | `두 비밀번호가 서로 달라요.` | 해요체로, 쉬운 말로. |
| 7 | 가입 버튼 [SignupForm.tsx] `가입하는 중` | `가입하기` | | |
| 8 | 가입 버튼, 보내는 동안 [SignupForm.tsx] `가입하는 중` | `가입하는 중...` | | |
| 9 | 로그인 화면으로 가는 링크 [SignupForm.tsx] `이미 가입했으면 로그인` | `이미 가입했으면 로그인` | `이미 계정이 있나요? 로그인` | 말이 중간에 끊긴 느낌이다. 로그인 화면 링크와 짝을 맞춘다. |
| 10 | 서버 오류: 빈칸 [SignupValidator.java] `validate` · 테스트: `AuthApiTests`, `SignupValidatorTests` | `입력값을 확인해 주세요.` | `이메일, 비밀번호, 닉네임을 모두 적어 주세요.` | 무엇을 고쳐야 하는지 알 수 없다. 이 문장은 빈칸이 있을 때만 나온다. |
| 11 | 서버 오류: 이메일 너무 김 [SignupValidator.java] `validate` · 테스트: `SignupValidatorTests` | `이메일은 100자 이하여야 합니다.` | `이메일은 100자까지 쓸 수 있어요.` | 해요체로. |
| 12 | 서버 오류: 이메일 모양 [SignupValidator.java] `validate` · 테스트: `SignupValidatorTests` | `이메일 형식이 올바르지 않습니다.` | `이메일 주소가 맞지 않아요. (예: name@example.com)` | 해요체로. 예를 보여 주면 바로 고칠 수 있다. |
| 13 | 서버 오류: 비밀번호 빈칸 [SignupValidator.java] `String passwordError` | `비밀번호를 입력해 주세요.` | | |
| 14 | 서버 오류: 비밀번호 짧음 [SignupValidator.java] `String passwordError` · 테스트: `AuthApiTests`, `SettingsApiTests`, `SignupValidatorTests`, `WeakPasswordTests` | `비밀번호는 8자 이상이어야 합니다.` | `비밀번호는 8자 이상으로 적어 주세요.` | 해요체로. |
| 15 | 서버 오류: 비밀번호 너무 김 [SignupValidator.java] `String passwordError` · 테스트: `SignupValidatorTests` | `비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)` | `비밀번호가 너무 길어요. (영문 72자, 한글 24자까지)` | 해요체로. |
| 16 | 서버 오류: 되풀이 비밀번호 [WeakPasswords.java] `String REPEATED` · 테스트: `WeakPasswordApiTests`, `WeakPasswordTests` | `비밀번호가 너무 쉽습니다. 같은 글자나 짧은 묶음을 되풀이한 비밀번호(예: aaaaaaaa, 12121212)는 쓸 수 없습니다.` | `비밀번호가 너무 쉬워요. 같은 글자나 짧은 묶음을 되풀이한 것(예: aaaaaaaa, 12121212)은 쓸 수 없어요.` | 해요체로. "비밀번호"가 두 번 나와서 줄인다. |
| 17 | 서버 오류: 차례대로 비밀번호 [WeakPasswords.java] `String SEQUENCE` · 테스트: `WeakPasswordApiTests`, `WeakPasswordTests` | `비밀번호가 너무 쉽습니다. 차례대로 이어지는 글자(예: 12345678, abcdefgh, 87654321, qwertyui)는 쓸 수 없습니다.` | `비밀번호가 너무 쉬워요. 차례대로 이어지는 글자(예: 12345678, abcdefgh, 87654321, qwertyui)는 쓸 수 없어요.` | 해요체로. |
| 18 | 서버 오류: 흔한 비밀번호 [WeakPasswords.java] `String COMMON` · 테스트: `WeakPasswordApiTests`, `WeakPasswordTests` | `비밀번호가 너무 쉽습니다. 많이 쓰는 비밀번호(예: password, qwer1234, iloveyou)나 거기에 숫자·기호만 붙인 것은 쓸 수 없습니다.` | `비밀번호가 너무 쉬워요. 많이 쓰는 비밀번호(예: password, qwer1234, iloveyou)나 거기에 숫자·기호만 붙인 것은 쓸 수 없어요.` | 해요체로. |
| 19 | 서버 오류: 닉네임 빈칸 [SignupValidator.java] `nicknameError` · 테스트: `SettingsApiTests` | `닉네임을 입력해 주세요.` | | |
| 20 | 서버 오류: 닉네임 너무 김 [SignupValidator.java] `nicknameError` · 테스트: `SettingsApiTests`, `SignupValidatorTests` | `닉네임은 1~20자로 입력해 주세요.` | `닉네임은 20자까지 쓸 수 있어요.` | 이 문장은 20자를 넘을 때만 나와서 "1~"는 필요 없다. |
| 21 | 서버 오류: 닉네임에 글자 없음 [SignupValidator.java] `nicknameError` · 테스트: `SettingsApiTests`, `SignupValidatorTests` | `닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.` | `닉네임에 글자나 숫자를 하나 이상 넣어 주세요.` | 해요체로, 할 일을 알려 준다. |
| 22 | 서버 오류: 이미 있는 이메일 [AuthController.java] `signup`, `이미 가입된 이메일입니다.` · 테스트: `AuthApiTests` | `이미 가입된 이메일입니다.` | `이미 가입한 이메일이에요. 로그인해 주세요.` | 해요체로. 다음에 할 일을 알려 준다. |

## 설문

처음 로그인했을 때 한 번 나오는 화면이다.

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 제목 [SurveyForm.tsx] `처음 한 번만` | `처음 한 번만 물어볼게요` | | |
| 2 | 제목 아래 안내 [SurveyForm.tsx] `고른 상황에 맞춰` | `고른 상황에 맞춰 달력에 채울 라벨이 달라져요.` | `고른 상황에 맞춰 캘린더에 쓸 라벨이 달라져요.` | 아래 메뉴는 "내 캘린더"라고 부른다. "채울"도 어색하다. |
| 3 | 첫 질문 [SurveyForm.tsx] `지금 어떤 상황` | `지금 어떤 상황이에요?` | | |
| 4 | 상황 목록 불러오는 동안 [SurveyForm.tsx] `불러오는 중` | `불러오는 중...` | | |
| 5 | 상황 이름(서버) [Situation.java] `SHIFT_WORKER` · 테스트: `SurveyApiTests` | `교대 근무` | | |
| 6 | 상황 이름(서버) [Situation.java] `STUDENT` | `대학생` | | |
| 7 | 상황 이름(서버) [Situation.java] `OFFICE_WORKER` | `직장인` | | |
| 8 | 상황 이름(서버) [Situation.java] `JOB_SEEKER` | `취업 준비 중` | | |
| 9 | 교대 근무 기본 라벨(서버) [PresetLabelSeeder.java] `SHIFT_WORKER` · 테스트: `SurveyApiTests` | `데이` `이브닝` `나이트` `오프` `휴가` `교육` | | |
| 10 | 대학생 기본 라벨(서버) [PresetLabelSeeder.java] `STUDENT` · 테스트: `LabelApiTests`, `LabelStaleTests`, `SettingsApiTests`, `SurveyApiTests`, `TeamApiTests` | `수업` `과제` `시험` `알바` `휴일` | | |
| 11 | 직장인 기본 라벨(서버) [PresetLabelSeeder.java] `OFFICE_WORKER` · 테스트: `VisibleNameTests` | `출근` `재택` `회의` `출장` `휴가` | | |
| 12 | 취업 준비 중 기본 라벨(서버) [PresetLabelSeeder.java] `JOB_SEEKER` · 테스트: `SettingsApiTests` | `면접` `서류` `스터디` `시험` `휴일` | | |
| 13 | 둘째 질문 [SurveyForm.tsx] `어떻게 쓸 거예요` | `어떻게 쓸 거예요?` | | |
| 14 | 고르기 이름 [SurveyForm.tsx] `혼자 쓰기` | `혼자 쓰기` | | |
| 15 | 고르기 설명 [SurveyForm.tsx] `내 달력만` | `내 달력만 써요.` | `내 캘린더만 써요.` | 아래 메뉴 이름 "내 캘린더"와 맞춘다. |
| 16 | 고르기 이름 [SurveyForm.tsx] `팀과 같이 쓰기` | `팀과 같이 쓰기` | | |
| 17 | 고르기 설명 [SurveyForm.tsx] `다음 화면에서 팀을` | `다음 화면에서 팀을 만들거나 초대 코드로 들어가요. 팀원끼리 라벨과 일정(제목·시간)을 같이 봐요.` | | |
| 18 | 안 고르고 누름 [SurveyForm.tsx] `상황과 쓰는 방식을` | `상황과 쓰는 방식을 골라 주세요.` | | |
| 19 | 서버 오류: 안 고름 [SurveyController.java] `submit` · 테스트: `SurveyApiTests` | `상황과 쓰는 방식을 골라 주세요.` | | |
| 20 | 서버 오류: 다른 탭에서 이미 마침 [SurveyController.java] `submit` · 테스트: `SurveyApiTests` | `이미 설문을 마쳤어요. 상황과 쓰는 방식은 메뉴 > 설정에서 바꿀 수 있어요.` | | |
| 21 | 상황 목록을 못 받았을 때 오류 뒤에 붙는 말 [SurveyForm.tsx] `잠시 뒤 새로고침` | `{오류 문장} 잠시 뒤 새로고침해 주세요.` | `상황 목록을 불러오지 못했어요. 잠시 뒤 새로고침해 주세요.` | 앞 오류가 "…잠시 뒤 다시 시도해 주세요."이면 같은 말이 두 번 나온다. 무엇을 못 받았는지도 알려 준다. |
| 22 | 시작 버튼 [SurveyForm.tsx] `저장하는 중` | `시작하기` | | |
| 23 | 시작 버튼, 보내는 동안 [SurveyForm.tsx] `저장하는 중` | `저장하는 중...` | | |
| 24 | 로그아웃 버튼 [SurveyForm.tsx] `로그아웃` | `로그아웃` | | |
| 25 | 로그아웃 실패 알림창 [App.tsx] `window.alert(result.message)` | `{오류 문장}` (아래 "세 화면에 같이 뜨는 오류"의 문장이 그대로 뜬다) | | |

## 세 화면에 같이 뜨는 오류

로그인, 가입, 설문 어디서든 요청이 실패하면 뜰 수 있는 문장이다.

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| 1 | 서버에 닿지 못함 [api.ts] `async function api`, [api.ts] `function pickMessage` · 테스트: `api.test.ts` | `서버에 연결할 수 없습니다.` | `서버에 연결할 수 없어요. 잠시 뒤 다시 해 주세요.` | 해요체로. 다음에 할 일을 알려 준다. |
| 2 | 서버 답이 이상함 [api.ts] `invalidResponse` · 테스트: `api.test.ts` | `서버 응답을 이해하지 못했습니다. 잠시 뒤 다시 시도해 주세요.` | `서버 답을 읽지 못했어요. 잠시 뒤 다시 해 주세요.` | 해요체로. |
| 3 | 그 밖의 실패 [api.ts] `function pickMessage` · 테스트: `api.test.ts` | `요청을 처리하지 못했습니다.` | `처리하지 못했어요. 잠시 뒤 다시 해 주세요.` | 해요체로. "요청"은 개발자 말에 가깝다. |
| 4 | 답이 너무 늦음 [api.ts] `TIMED_OUT_MESSAGE` · 테스트: `api.test.ts` | `응답이 너무 늦어서 기다리기를 멈췄어요. 저장하던 중이었다면 새로고침해서 저장됐는지 확인한 뒤 다시 해 주세요.` | `응답이 너무 늦어요. 저장하던 중이었다면 새로고침해서 저장됐는지 본 뒤 다시 해 주세요.` | "기다리기를 멈췄어요"가 어색하다. |
| 5 | 그사이 계정이 바뀜 [api.ts] `function staleResult` | `계정이 바뀌어서 예전 화면의 요청 결과는 쓰지 않았습니다.` | `계정이 바뀌어서 방금 한 일은 반영하지 않았어요.` | 해요체로. "요청 결과"는 개발자 말에 가깝다. |
| 6 | 서버 오류: 보안 머리글 없음 [CsrfHeaderInterceptor.java] `preHandle` · 테스트: `AuthApiTests` | `잘못된 요청입니다.` | `처리하지 못했어요. 새로고침한 뒤 다시 해 주세요.` | 쓰는 사람이 무엇을 잘못했는지 알 수 없다. 할 일을 알려 준다. |
| 7 | 서버 오류: 요청이 겹침 [LockConflictAdvice.java] `lockFailed` · 테스트: `TeamJoinLimitTests` | `다른 요청과 겹쳐서 처리하지 못했습니다. 잠시 후 다시 해 주세요.` | `다른 요청과 겹쳐서 처리하지 못했어요. 잠시 뒤 다시 해 주세요.` | 해요체로. "잠시 후"와 "잠시 뒤"가 섞여 있어 "잠시 뒤"로 맞춘다. |

## 공통으로 본 점

- 말투가 섞여 있다. 화면(프런트) 안내는 대부분 해요체인데, 서버가 보내는 오류와 로그인 화면 위쪽 안내는 거의 다 합니다체다. 한 화면 안에서 두 말투가 번갈아 나온다.
- 같은 일을 다르게 부른다. 로그인이 끝난 것을 "풀렸습니다", "만료되었습니다", "로그인이 필요합니다"로 부르고, 캘린더를 "달력"과 "캘린더"로 부른다. 메뉴 이름이 "내 캘린더"이니 "캘린더"로 맞추면 좋다.
- "다시 시도해 주세요", "다시 해 주세요"와 "잠시 뒤", "잠시 후"가 섞여 있다. 하나로 정하면 좋다 (이 표는 "잠시 뒤 다시 해 주세요"로 맞췄다).
- 시작 확인 화면 오류에 "서버가 켜져 있는지", "/api 연결 설정" 같은 개발자용 말이 그대로 나온다.
- 링크 두 개("처음이면 회원가입", "이미 가입했으면 로그인")와 버튼의 "확인 중..."은 짧지만 뜻이 끊겨 보인다. 가입, 설문 버튼은 "~하는 중..." 모양이라 로그인도 맞추면 좋다.
- `common/Letters.java`에는 화면에 뜨는 문장이 없다. 글자 수를 세는 규칙만 있고, 그 결과 문장은 `SignupValidator.java`에 있다.

</details>

[api.ts]: ../../../frontend/src/api.ts
[App.tsx]: ../../../frontend/src/App.tsx
[AuthController.java]: ../../../src/main/java/com/planner/auth/AuthController.java
[CsrfHeaderInterceptor.java]: ../../../src/main/java/com/planner/config/CsrfHeaderInterceptor.java
[index.html]: ../../../frontend/index.html
[LockConflictAdvice.java]: ../../../src/main/java/com/planner/config/LockConflictAdvice.java
[LoginCheckInterceptor.java]: ../../../src/main/java/com/planner/config/LoginCheckInterceptor.java
[LoginForm.tsx]: ../../../frontend/src/LoginForm.tsx
[PresetLabelSeeder.java]: ../../../src/main/java/com/planner/label/PresetLabelSeeder.java
[SignupForm.tsx]: ../../../frontend/src/SignupForm.tsx
[SignupValidator.java]: ../../../src/main/java/com/planner/auth/SignupValidator.java
[Situation.java]: ../../../src/main/java/com/planner/user/Situation.java
[SurveyController.java]: ../../../src/main/java/com/planner/survey/SurveyController.java
[SurveyForm.tsx]: ../../../frontend/src/SurveyForm.tsx
[TooManyAttempts.java]: ../../../src/main/java/com/planner/common/TooManyAttempts.java
[WeakPasswords.java]: ../../../src/main/java/com/planner/auth/WeakPasswords.java
