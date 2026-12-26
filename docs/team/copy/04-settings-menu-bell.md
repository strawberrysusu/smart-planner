# 화면 문구 — 설정, 메뉴, 알림 종

## 메뉴에서 시작해서 설정과 종 버튼을 찾아요

현재 화면은 [PlannerApp.tsx](../../../frontend/src/PlannerApp.tsx)가 여러 부품을 합쳐서 보여 줘요. 메뉴에서 기능을 여는 글자는 [SidebarContent.tsx](../../../frontend/src/ui/components/SidebarContent.tsx)의 `더 보기`에서 찾아요. 옛 표에 나온 `MenuPage.tsx`는 이전 메뉴 화면이에요.

| 어디에서 보이나요? | 찾아볼 글자 | 지금 확인할 곳 |
| --- | --- | --- |
| 메뉴 | `팀 관리`, `설정` | [SidebarContent.tsx](../../../frontend/src/ui/components/SidebarContent.tsx)에서 각 항목의 이름과 그림을 확인해요. |
| 설정의 학습 메뉴와 로그아웃 | `vocaUrl`, `t.logout` | [SettingsPage.tsx](../../../frontend/src/SettingsPage.tsx)에서 단어 학습은 주소가 준비됐을 때만 보여요. 문구는 [settingsI18n.ts](../../../frontend/src/settingsI18n.ts)의 `vocabulary`와 `logout`에 있어요. |
| 계정 설정 | `새 비밀번호와 확인이 서로 달라요.` | [SettingsPage.tsx](../../../frontend/src/SettingsPage.tsx)에서 새 비밀번호를 두 번 입력한 값이 같은지 확인해요. |
| Google 계정 연결 | `Google 계정 연결하기` | [SettingsPage.tsx](../../../frontend/src/SettingsPage.tsx)에서 `purpose="link"`를 찾아요. 연결 버튼은 [GoogleAuth.tsx](../../../frontend/src/GoogleAuth.tsx)에 있어요. 기능이 꺼진 경우에는 연결 칸을 숨겨요. |
| 라벨 이름과 순서 | `위로`, `아래로` | [LabelSettings.tsx](../../../frontend/src/LabelSettings.tsx)가 각 라벨 이름도 단추 설명에 넣어요. 예를 들어 ‘수업 위로’처럼 들려요. 아래 표의 새 라벨 입력 칸은 이전 화면에 있던 기능이에요. |
| 안 읽은 알림 수 | `안 읽은 알림`, `아직 알림이 없어요.` | [NotificationBell.tsx](../../../frontend/src/NotificationBell.tsx)에서 종 버튼의 이름과 목록이 비었을 때의 안내를 따로 확인해요. |
| 일정 알림 본문 | `messageOf`, `SCHEDULE_TIME` | [ReminderService.java](../../../src/main/java/com/planner/notification/ReminderService.java)가 시각과 일정 제목을 붙여서 문장을 만들어요. |

### 10분 전 알림에 왜 예약 시각이 적히나요?

12월 9일 오후 2시에 ‘치과’ 일정이 있어요. 10분 전으로 설정하면 오후 1시 50분에 알림을 만들어요. `messageOf`는 일정에서 시작 시각을 꺼내 ‘일정 알림 · 12월 9일 14:00 치과’라고 적어요. 오후 2시 5분에 읽어도 실제 예약 시각이 보여요. 하루 전 알림을 추가로 신청한 경우 그 알림에만 ‘(하루 전 알림)’이 붙어요.

**혼자 확인하기**. [ReminderServiceTests.java](../../../src/test/java/com/planner/notification/ReminderServiceTests.java)에서 `일정 알림 ·`을 찾아 실제 예시를 읽은 뒤, [NotificationBell.tsx](../../../frontend/src/NotificationBell.tsx)의 `item.message`와 연결해 봐요. 목록이 비었을 때의 안내를 고칠지, 서버가 만드는 알림 내용을 고칠지 구분할 수 있으면 돼요.

[문구 검색과 테스트 확인 방법으로 돌아가기](README.md)

<details>
<summary>처음 조사한 표와 팀 제안 펼치기</summary>

> 처음 조사한 문구와 팀 제안은 그대로예요(서비스 이름만 지금 이름으로 고쳤어요). 파일 이름을 눌러 열고 옆의 검색어를 찾아보세요. 테스트 이름은 조사 당시 기준이에요. **당시 코드**는 조사한 버전으로 연결해요.

2026-12-09에 코드에서 모음

- 앱 화면 글은 대부분 해요체다 (프론트에서 해요체 약 130곳, 합니다체 약 15곳). 그래서 바꿀 문구는 해요체로 맞췄다.
- 서버 문구는 해요체와 합니다체가 반씩 섞여 있다. 화면에 그대로 뜨는 것만 적었다.
- 가입 검사(`SignupValidator.java`, `WeakPasswords.java`) 문구는 설정의 닉네임·비밀번호에서도 뜬다. 가입 화면 담당과 같이 바꿔야 한다.
- 2026-12-11에 자동 테스트와 맞춰 보았다. "어디" 칸에 `테스트: …`가 붙은 문구는 테스트가 그 문장(또는 그 일부)을 그대로 확인한다. 이런 문구를 바꿀 때는 적힌 테스트 파일 안의 같은 문장도 함께 바꿔야 PR 의 테스트가 통과한다. 방법은 이 폴더의 README 에 있다.

## 설정

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| S1 | 위쪽 돌아가기 버튼 [SettingsPage.tsx] `<BackLink` | `← 메뉴로` | | |
| S2 | 화면 제목 [SettingsPage.tsx] `settings-title` | `설정` | | |
| S3 | 처음 불러오는 중 [SettingsPage.tsx] `불러오는 중` | `불러오는 중...` | | |
| S4 | 닉네임 칸 제목 [SettingsPage.tsx] `function NicknameForm` | `닉네임` | | |
| S5 | 닉네임 안내 [SettingsPage.tsx] `function NicknameForm` | `팀원들에게 보이는 이름이에요. 이메일({email})은 바꿀 수 없어요.` | | |
| S6 | 닉네임 입력 칸 이름 [SettingsPage.tsx] `function NicknameForm` | `닉네임 (1~20자)` | | |
| S7 | 닉네임 저장 버튼 [SettingsPage.tsx] `function NicknameForm` | `닉네임 저장` | | |
| S8 | 닉네임 저장 성공 [SettingsPage.tsx] `function NicknameForm` | `닉네임을 바꿨어요.` | | |
| S9 | 서버 오류: 닉네임 비었음 [SignupValidator.java] `nicknameError` · 테스트: `SettingsApiTests` | `닉네임을 입력해 주세요.` | | |
| S10 | 서버 오류: 닉네임 너무 김 [SignupValidator.java] `nicknameError` · 테스트: `SettingsApiTests`, `SignupValidatorTests` | `닉네임은 1~20자로 입력해 주세요.` | | |
| S11 | 서버 오류: 기호만 쓴 닉네임 [SignupValidator.java] `nicknameError` · 테스트: `SettingsApiTests`, `SignupValidatorTests` | `닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.` | `닉네임에는 글자나 숫자를 하나 이상 넣어 주세요.` | 합니다체라 다른 문구와 말투가 다름 |
| S12 | 비밀번호 칸 제목 [SettingsPage.tsx] `function PasswordForm` | `비밀번호` | | |
| S13 | 지금 비밀번호 칸 이름 [SettingsPage.tsx] `function PasswordForm` | `지금 비밀번호` | `현재 비밀번호` | 비밀번호 바꾸기에서는 "현재 비밀번호"가 더 익숙한 말 (서버 문구 S19~S22도 같이) |
| S14 | 새 비밀번호 칸 이름 [SettingsPage.tsx] `function PasswordForm` | `새 비밀번호 (8자 이상, 1234처럼 쉬운 것은 안 돼요)` | `새 비밀번호 (8자 이상, 12345678처럼 쉬운 것은 안 돼요)` | 예로 든 1234는 8자가 안 돼서 길이 때문에 막히는 것처럼 읽힘 |
| S15 | 새 비밀번호 확인 칸 이름 [SettingsPage.tsx] `function PasswordForm` | `새 비밀번호 확인` | | |
| S16 | 비밀번호 바꾸기 버튼 [SettingsPage.tsx] `function PasswordForm` | `비밀번호 바꾸기` | `비밀번호 저장` | 옆 칸 버튼은 "닉네임 저장", "상황 저장"이라 맞춤 |
| S17 | 두 칸이 다를 때 (화면 검사) [SettingsPage.tsx] `새 비밀번호와 확인` | `새 비밀번호와 확인이 서로 달라요.` | `새 비밀번호 두 칸이 서로 달라요.` | "확인"이 무엇인지 한 번에 안 들어옴 |
| S18 | 비밀번호 바꾸기 성공 [SettingsPage.tsx] `비밀번호를 바꿨어요` | `비밀번호를 바꿨어요. 다음 로그인부터 새 비밀번호를 쓰세요.` | `비밀번호를 바꿨어요. 다음 로그인부터 새 비밀번호를 써 주세요.` | "쓰세요"는 명령처럼 들림. 다른 문구는 "~해 주세요" |
| S19 | 서버 오류: 지금 비밀번호 비었음 [SettingsController.java] `지금 비밀번호를 입력` · 테스트: `SettingsApiTests` | `지금 비밀번호를 입력해 주세요.` | `현재 비밀번호를 입력해 주세요.` | S13과 같은 말로 |
| S20 | 서버 오류: 지금 비밀번호 틀림 [SettingsController.java] `지금 비밀번호가 맞지` · 테스트: `SettingsApiTests` | `지금 비밀번호가 맞지 않습니다.` | `현재 비밀번호가 맞지 않아요.` | 합니다체 → 해요체, S13과 같은 말로 |
| S21 | 서버 오류: 너무 많이 틀림 [SettingsController.java] `너무 여러 번 틀렸습니다` + [TooManyAttempts.java] `answer` · 테스트: `LoginLimitApiTests`, `ProdProfileServerTests`, `SettingsApiTests`, `TeamJoinLimitTests` | `지금 비밀번호를 너무 여러 번 틀렸습니다. {분}분 뒤에 다시 시도해 주세요.` | `현재 비밀번호를 너무 여러 번 틀렸어요. {분}분 뒤에 다시 해 주세요.` | 합니다체 → 해요체, 다른 오류는 "다시 해 주세요" |
| S22 | 서버 오류: 그사이 비밀번호가 바뀜 [SettingsController.java] `그사이 다른 곳에서` | `그사이 다른 곳에서 비밀번호가 바뀌어서 바꾸지 않았습니다. 바뀐 비밀번호로 다시 해 주세요.` | `그사이 다른 곳에서 비밀번호가 바뀌어서 바꾸지 않았어요. 바뀐 비밀번호를 현재 비밀번호 칸에 넣고 다시 해 주세요.` | 합니다체 → 해요체, 어느 칸에 넣을지 분명하게 |
| S23 | 서버 오류: 새 비밀번호 비었음 [SignupValidator.java] `String passwordError` | `비밀번호를 입력해 주세요.` | | |
| S24 | 서버 오류: 8자 미만 [SignupValidator.java] `String passwordError` · 테스트: `AuthApiTests`, `SettingsApiTests`, `SignupValidatorTests`, `WeakPasswordTests` | `비밀번호는 8자 이상이어야 합니다.` | `비밀번호는 8자 이상으로 써 주세요.` | 합니다체 → 해요체 |
| S25 | 서버 오류: 너무 김 [SignupValidator.java] `String passwordError` · 테스트: `SignupValidatorTests` | `비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)` | `비밀번호가 너무 길어요. 영문은 72자, 한글은 24자까지 쓸 수 있어요.` | 합니다체 → 해요체, 괄호 대신 문장으로 |
| S26 | 서버 오류: 되풀이 글자 [WeakPasswords.java] `String REPEATED` · 테스트: `WeakPasswordApiTests`, `WeakPasswordTests` | `비밀번호가 너무 쉽습니다. 같은 글자나 짧은 묶음을 되풀이한 비밀번호(예: aaaaaaaa, 12121212)는 쓸 수 없습니다.` | `비밀번호가 너무 쉬워요. 같은 글자를 되풀이한 비밀번호(예: aaaaaaaa, 12121212)는 쓸 수 없어요.` | 합니다체 → 해요체, "짧은 묶음"이 어려움 |
| S27 | 서버 오류: 이어지는 글자 [WeakPasswords.java] `String SEQUENCE` · 테스트: `WeakPasswordApiTests`, `WeakPasswordTests` | `비밀번호가 너무 쉽습니다. 차례대로 이어지는 글자(예: 12345678, abcdefgh, 87654321, qwertyui)는 쓸 수 없습니다.` | `비밀번호가 너무 쉬워요. 차례대로 이어지는 글자(예: 12345678, abcdefgh, qwertyui)는 쓸 수 없어요.` | 합니다체 → 해요체, 예가 많아 김 |
| S28 | 서버 오류: 흔한 비밀번호 [WeakPasswords.java] `String COMMON` · 테스트: `WeakPasswordApiTests`, `WeakPasswordTests` | `비밀번호가 너무 쉽습니다. 많이 쓰는 비밀번호(예: password, qwer1234, iloveyou)나 거기에 숫자·기호만 붙인 것은 쓸 수 없습니다.` | `비밀번호가 너무 쉬워요. 많이 쓰는 비밀번호(예: password, qwer1234)나 거기에 숫자·기호만 붙인 것은 쓸 수 없어요.` | 합니다체 → 해요체 |
| S29 | 상황 칸 제목 [SettingsPage.tsx] `function SituationForm` | `내 상황` | | |
| S30 | 상황 고르기 이름 (서버) [Situation.java] `enum Situation` · 테스트: `SurveyApiTests` | `교대 근무` / `대학생` / `직장인` / `취업 준비 중` | | |
| S31 | 상황마다 보이는 기본 라벨 이름 (서버) [PresetLabelSeeder.java] `saveAll` · 테스트: `LabelApiTests`, `LabelStaleTests`, `SettingsApiTests`, `SurveyApiTests`, `TeamApiTests` | `데이`, `이브닝`, `나이트`, `오프`, `휴가`, `교육` / `수업`, `과제`, `시험`, `알바`, `휴일` / `출근`, `재택`, `회의`, `출장`, `휴가` / `면접`, `서류`, `스터디`, `시험`, `휴일` | | |
| S32 | 기본 라벨 더하기 체크 [SettingsPage.tsx] `function SituationForm` | `고른 상황의 기본 라벨도 내 라벨에 더하기 (이미 있는 이름은 건너뛰어요)` | `기본 라벨도 내 라벨에 더하기 (이미 있는 이름은 건너뛰어요)` | 길다. 서버 오류(S38)가 이 칸을 "'기본 라벨도 더하기'"로 부르니 이름을 맞춤 |
| S33 | 상황 저장 버튼 [SettingsPage.tsx] `function SituationForm` | `상황 저장` | | |
| S34 | 상황 저장 성공 [SettingsPage.tsx] `상황을 바꿨어요` | `상황을 바꿨어요.` | | |
| S35 | 상황 저장 성공 + 라벨 더함 [SettingsPage.tsx] `더할 새 라벨은` | ` 기본 라벨 {개수}개를 더했어요.` | | |
| S36 | 상황 저장 성공 + 더할 것 없음 [SettingsPage.tsx] `더할 새 라벨은` | ` 더할 새 라벨은 없었어요.` | | |
| S37 | 상황 저장 성공 + 개수 제한 [SettingsPage.tsx] `못 더했어요` | ` 라벨이 {최대}개라서 {개수}개는 못 더했어요.` | ` 라벨은 {최대}개까지라서 {개수}개는 못 더했어요.` | 지금 라벨이 {최대}개인 것처럼 읽힘. 한도라는 뜻을 분명하게 |
| S38 | 서버 오류: 기본 라벨 이름이 겹침 [SettingsController.java] `기본 라벨 중에` | `기본 라벨 중에 이미 있는 라벨과 같은 이름이 있어서 바꾸지 못했습니다. '기본 라벨도 더하기'를 끄고 다시 해 주세요.` | `기본 라벨 중에 내 라벨과 같은 이름이 있어서 바꾸지 못했어요. '기본 라벨도 내 라벨에 더하기'를 끄고 다시 해 주세요.` | 합니다체 → 해요체, 체크 칸 이름(S32)과 맞춤 |
| S39 | 서버 오류: 상황 안 고름 [SettingsController.java] `상황을 골라` · 테스트: `SettingsApiTests` | `상황을 골라 주세요.` | | |
| S40 | 쓰는 방식 칸 제목 [SettingsPage.tsx] `use-type-title` | `쓰는 방식` | | |
| S41 | 쓰는 방식 안내 [SettingsPage.tsx] `팀에 들어가고` | `팀에 들어가고 나가는 것은 팀 화면에서 해요. 여기서는 어떻게 쓸지만 적어 둬요.` | | |
| S42 | 팀에 들어가 있을 때 안내 [SettingsPage.tsx] `팀에 들어가 있어서` | `지금 '{팀 이름}' 팀에 들어가 있어서 팀원이 내 라벨과 일정(제목·시간)을 볼 수 있어요. "혼자 쓰기"를 골라도 공유는 멈추지 않아요. 공유를 멈추려면 팀 화면에서 "팀에서 나가기"를 눌러 주세요.` | | |
| S43 | 팀에 없을 때 안내 [SettingsPage.tsx] `팀에 들어가 있지` | `지금은 팀에 들어가 있지 않아서 내 달력은 나만 봐요.` | `지금은 팀에 들어가 있지 않아서 내 캘린더는 나만 봐요.` | 아래 메뉴 이름이 "내 캘린더"라 맞춤 |
| S44 | 쓰는 방식 고르기 이름 (서버) [UseType.java] `enum UseType` | `혼자 쓰기` / `팀과 같이 쓰기` | | |
| S45 | 쓰는 방식 저장 성공 [SettingsPage.tsx] `쓰는 방식을 바꿨어요` | `쓰는 방식을 바꿨어요.` | | |
| S46 | 서버 오류: 쓰는 방식 안 고름 [SettingsController.java] `쓰는 방식을 골라` | `쓰는 방식을 골라 주세요.` | | |
| S47 | 이메일 알림 칸 제목 [SettingsPage.tsx] `email-title` | `이메일 알림` | | |
| S48 | 이메일 알림 체크 [SettingsPage.tsx] `일정 알림을 이메일` | `일정 알림을 이메일({email})로도 받기` | | |
| S49 | 이메일 알림 안내 [SettingsPage.tsx] `켜면 가입한` | `켜면 가입한 이메일로 일정 제목과 시간이 가요. 이메일 주소가 정말 내 것인지는 확인하지 않으니, 주소가 맞는지 먼저 확인해 주세요.` | `켜면 가입한 이메일로 일정 제목과 시간이 가요. 앱에서 주소 인증은 하지 않으니, 위 주소가 맞는지 먼저 봐 주세요.` | 한 문장에 "확인"이 두 번 나와 헷갈림 |
| S50 | 서버가 메일을 못 보낼 때 안내 [SettingsPage.tsx] `지금은 서버에서 메일` | `지금은 서버에서 메일을 보내지 않아요. 켜 두면 서버에서 메일 보내기를 시작한 뒤부터 받아요. 화면 오른쪽 위 종 버튼 알림은 그대로 와요.` | `지금은 메일을 보낼 수 없는 상태예요. 켜 두면 메일 보내기가 시작된 뒤부터 받아요. 오른쪽 위 종 알림은 그대로 와요.` | "서버에서"가 두 번 나오고 김 |
| S51 | 이메일 알림 켬 [SettingsPage.tsx] `이메일 알림을 켰어요` | `이메일 알림을 켰어요.` | | |
| S52 | 이메일 알림 끔 [SettingsPage.tsx] `이메일 알림을 켰어요` | `이메일 알림을 껐어요.` | | |
| S53 | 서버 오류: 켜기/끄기 값 없음 [SettingsController.java] `켜기 또는 끄기` | `켜기 또는 끄기를 골라 주세요.` | | |

## 설정 — 라벨 관리

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| L1 | 칸 제목 + 개수 [LabelSettings.tsx] `label-settings-title` | `라벨 관리 {개수} / {최대}` | | |
| L2 | 칸 안내 [LabelSettings.tsx] `여기서 정한 순서대로` | `달력 날짜에 붙이는 라벨이에요. 순서는 캘린더의 라벨 고르기 순서와 같아요.` | `캘린더 날짜에 붙이는 라벨이에요. 순서는 캘린더에서 라벨을 고를 때의 순서와 같아요.` | 한 문장 안에 "달력"과 "캘린더"가 섞임. "라벨 고르기 순서"가 어색 |
| L3 | 라벨이 없을 때 [LabelSettings.tsx] `저장된 라벨이 없어요` | `라벨이 없어요. 아래에서 새로 만들어 주세요.` | | |
| L4 | 라벨이 붙은 날 수 [LabelSettings.tsx] `label-days` | `날짜 {개수}개` | `{개수}일에 붙음` | "날짜 3개"는 무엇을 세는지 바로 안 보임 |
| L5 | 아무 날에도 안 붙음 [LabelSettings.tsx] `label-days` | `안 씀` | `아직 안 붙임` | "안 씀"은 라벨을 끈 것처럼 읽힘 |
| L6 | 위로 옮기기 버튼 (화면 읽기) [LabelSettings.tsx] `{0} 위로` | `{라벨 이름} 위로` | `{라벨 이름} 위로 옮기기` | 무엇을 하는 버튼인지 동작이 빠짐 |
| L7 | 아래로 옮기기 버튼 (화면 읽기) [LabelSettings.tsx] `{0} 아래로` | `{라벨 이름} 아래로` | `{라벨 이름} 아래로 옮기기` | L6과 같음 |
| L8 | 고치기 버튼 + 화면 읽기 [LabelSettings.tsx] `{0} 고치기` | `고치기` / `{라벨 이름} 고치기` | | |
| L9 | 지우기 버튼 + 화면 읽기 [LabelSettings.tsx] `{0} 지우기` | `지우기` / `{라벨 이름} 지우기` | | |
| L10 | 고치기 칸 이름 입력 [LabelSettings.tsx] `이름 ({0}자 이하)` | `이름 ({최대 글자}자 이하)` | | |
| L11 | 고치기 저장 / 취소 버튼 [LabelSettings.tsx] `tr('저장')`, `tr('취소')` | `저장` / `취소` | | |
| L12 | 고치기 성공 [LabelSettings.tsx] `라벨을 고쳤어요` | `라벨을 고쳤어요.` | | |
| L13 | 다른 화면에서 바뀐 뒤 안내 [LabelSettings.tsx] `지금 값` | `지금 값: '{이름}', {색}. 그래도 위처럼 바꾸려면 다시 저장해 주세요.` | `지금은 '{이름}', {색}이에요. 그래도 위처럼 바꾸려면 다시 저장해 주세요.` | "지금 값:"은 딱딱한 표 말투. 바로 위에 서버 오류(L27)도 같이 떠서 겹침 |
| L14 | 지우기 확인 창 [LabelSettings.tsx] `function remove` | `'{라벨 이름}' 라벨을 지울까요?` (+ 붙은 날이 있으면 `\n이 라벨을 붙인 날짜 {개수}개에서도 라벨이 빠져요.`) | `'{라벨 이름}' 라벨을 지울까요?` (+ `\n이 라벨을 붙인 {개수}일에서도 라벨이 빠져요.`) | L4와 같은 셈 말로 |
| L15 | 지우기 확인 창, 다시 물을 때 앞줄 [LabelSettings.tsx] `function remove` | `그사이 다른 화면에서 이 라벨을 붙인 날짜가 바뀌었어요.\n` | | |
| L16 | 지우기 성공 [LabelSettings.tsx] `라벨을 지웠어요` | `'{라벨 이름}' 라벨을 지웠어요.` | | |
| L17 | 순서 바꾸기 성공 [LabelSettings.tsx] `순서를 바꿨어요` | `순서를 바꿨어요.` | | |
| L18 | 새 라벨 칸 제목 **당시 코드** [LabelSettings.tsx][old-LabelSettings.tsx] `<h3>새 라벨</h3>` | `새 라벨` | | |
| L19 | 라벨이 가득 찼을 때 **당시 코드** [LabelSettings.tsx][old-LabelSettings.tsx] `라벨은 {limit}개` | `라벨은 {최대}개까지 만들 수 있어요. 새로 만들려면 하나를 지워 주세요.` | | |
| L20 | 새 라벨 이름 입력 **당시 코드** [LabelSettings.tsx][old-LabelSettings.tsx] `value={newName}` | `이름 ({최대 글자}자 이하)` | | |
| L21 | 새 라벨 이름 placeholder **당시 코드** [LabelSettings.tsx][old-LabelSettings.tsx] `야근, 운동` | `예: 야근, 운동` | | |
| L22 | 만들기 버튼 **당시 코드** [LabelSettings.tsx][old-LabelSettings.tsx] `onSubmit={create}` | `만들기` | | |
| L23 | 새 라벨 만들기 성공 **당시 코드** [LabelSettings.tsx][old-LabelSettings.tsx] `새 라벨을 만들었어요` | `새 라벨을 만들었어요.` | | |
| L24 | 색 고르기 제목 [LabelSettings.tsx] `<legend>` | `색` | | |
| L25 | 색 이름 [labelColors.ts] `COLOR_CHOICES` | `파랑` / `보라` / `초록` / `주황` / `청록` / `노랑` / `회색` | | |
| L26 | 서버 오류: 같은 이름 [LabelController.java] `이미 같은 이름의 라벨`, [LabelService.java] `sameName` · 테스트: `LabelApiTests` | `이미 같은 이름의 라벨이 있습니다.` | `이미 같은 이름의 라벨이 있어요.` | 합니다체 → 해요체 |
| L27 | 서버 오류: 다른 화면에서 라벨이 바뀜 [LabelService.java] `다른 화면에서 이 라벨이` · 테스트: `LabelStaleTests` | `다른 화면에서 이 라벨이 '{지금 이름}'(으)로 바뀌었어요. 바꾸지 않았으니, 지금 이름과 색을 보고 다시 저장해 주세요.` | `다른 화면에서 이 라벨이 바뀌었어요. 저장하지 않았으니, 지금 이름과 색을 보고 다시 저장해 주세요.` | 색만 바뀌어도 이름이 바뀐 것처럼 읽힘. "(으)로"가 어색. 지금 값은 L13이 보여 줌 |
| L28 | 서버 오류: 붙은 날 수가 바뀜 [LabelService.java] `그사이 이 라벨을` | `그사이 이 라벨을 붙인 날짜가 {개수}개로 바뀌었어요. 지우지 않았으니, 다시 확인한 뒤 지워 주세요.` | | |
| L29 | 서버 오류: 개수 제한 [LabelService.java] `MAX_PER_USER` · 테스트: `LabelApiTests` | `라벨은 {최대}개까지 만들 수 있습니다.` | `라벨은 {최대}개까지 만들 수 있어요.` | 합니다체 → 해요체, 화면 문구(L19)와 맞춤 |
| L30 | 서버 오류: 라벨 없음 [LabelService.java] `notFound` | `라벨을 찾을 수 없습니다.` | `이 라벨은 이미 지워졌어요.` | 합니다체. 다른 화면에서 지운 경우라 까닭을 알려 줌 |
| L31 | 서버 오류: 목록이 바뀜 [LabelService.java] `stale` | `라벨 목록이 바뀌었습니다. 새로고침한 뒤 다시 해 주세요.` | `라벨 목록이 바뀌어서 새로 불러왔어요. 다시 해 주세요.` | 합니다체. 화면이 목록을 스스로 다시 받으므로 새로고침할 필요 없음 |
| L32 | 서버 오류: 화면이 오래됨 [LabelController.java] `OLD_SCREEN` | `화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.` | `화면이 최신이 아니에요. 새로고침한 뒤 다시 해 주세요.` | 합니다체 → 해요체, "오래되었다"가 어색 |
| L33 | 서버 오류: 이름 비었음 [LabelController.java] `validate` · 테스트: `LabelApiTests`, `VisibleNameTests` | `라벨 이름을 입력해 주세요.` | | |
| L34 | 서버 오류: 이름 너무 김 [LabelController.java] `validate` · 테스트: `LabelApiTests` | `라벨 이름은 {최대 글자}자 이하여야 합니다.` | `라벨 이름은 {최대 글자}자까지 쓸 수 있어요.` | 합니다체 → 해요체 |
| L35 | 서버 오류: 색 잘못됨 [LabelController.java] `validate` · 테스트: `LabelApiTests` | `색을 다시 골라 주세요.` | | |

## 메뉴 (+ 앱 틀)

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| M1 | 화면 제목 [MenuPage.tsx] `<h1>메뉴</h1>` | `메뉴` | | |
| M2 | 내 정보 칸 제목 [MenuPage.tsx] `me-title` | `내 정보` | | |
| M3 | 내 정보 항목 이름 [MenuPage.tsx] `<dt>` | `닉네임` / `이메일` / `상황` / `쓰는 방식` | | |
| M4 | 쓰는 방식 값 [MenuPage.tsx] `me.useType` | `팀과 같이 쓰기` / `혼자 쓰기` | | |
| M5 | 메뉴 항목 묶음 (화면 읽기) [MenuPage.tsx] `메뉴 항목` | `메뉴 항목` | | |
| M6 | 목표 항목 [MenuPage.tsx] `>목표</span>` | `목표` / `이루고 싶은 것과 날짜, 며칠 남았는지 (D-day)` | `목표` / `이루고 싶은 일과 남은 날(D-day) 보기` | 늘어놓기만 해서 어색. 다른 항목은 "~하기"로 끝남 |
| M7 | 면접 연습 항목 [MenuPage.tsx] `>면접 연습</span>` | `면접 연습` / `질문마다 시간을 재며 말해 보고, 답을 적어 두기` | | |
| M8 | 단어 학습 항목 [MenuPage.tsx] `>단어 학습</span>` | `단어 학습` / `영어 단어 외우기 사이트를 새 탭으로 열어요` | `단어 학습` / `영어 단어 외우기 (새 탭으로 열려요)` | 다른 항목 설명은 "~하기" 꼴인데 이것만 문장 |
| M9 | 설정 항목 [MenuPage.tsx] `>설정</span>` | `설정` / `닉네임, 비밀번호, 상황, 라벨, 이메일 알림` | `설정` / `닉네임, 비밀번호, 상황, 쓰는 방식, 라벨, 이메일 알림` | 설정 안에 있는 "쓰는 방식"이 빠짐 |
| M10 | 로그아웃 버튼 [MenuPage.tsx] `로그아웃` | `로그아웃` | | |
| M11 | 로그아웃 실패 알림 창 [App.tsx] `window.alert(result.message)` | `{서버나 연결 오류 문장}` | | |
| M12 | 왼쪽/아래 메뉴 묶음 (화면 읽기) [SidebarContent.tsx] `더 보기` | `메뉴` | `주 메뉴` | 그 안의 "메뉴" 칸과 이름이 같아 화면 읽기에서 헷갈림 |
| M13 | 왼쪽 메뉴 위 앱 이름 [PentaskLogo.tsx] `pentask` | `pentask` | | |
| M14 | 메뉴 칸 이름 [SidebarContent.tsx] `내 달력`, `팀 달력`, `추천` · [TopBar.tsx] `menuLabel` | `내 캘린더` / `팀` / `추천` / `메뉴` | | |
| M15 | 위쪽 안내 닫기 버튼 [App.tsx] `tr('닫기')` | `닫기` | | |
| M16 | 위쪽 안내: 저장 안 한 면접 답 [App.tsx] `draftReminder` | `저장하지 않은 면접 답이 이 탭에 남아 있어요. 메뉴 > 면접 연습에서 이어서 쓸 수 있어요.` | | |
| M17 | 위쪽 안내: 다른 탭에서 다른 계정 로그인 [App.tsx] `다른 탭에서 {0}` | `다른 탭에서 {닉네임} 계정으로 로그인해서, 이 탭도 {닉네임} 계정 화면으로 바꿨어요.` | | |
| M18 | 처음 확인 중 [App.tsx] `확인 중...` | `pentask` / `확인 중...` | `pentask` / `불러오는 중...` | 무엇을 확인하는지 안 보임. 다른 화면은 "불러오는 중..." |
| M19 | 처음 확인 실패: 서버에 못 닿음 [App.tsx] `startErrorMessage` | `서버에 연결할 수 없습니다. 서버가 켜져 있는지 확인한 뒤 다시 시도해 주세요.` | `서버에 연결할 수 없어요. 잠시 뒤 다시 시도해 주세요.` | 합니다체. 쓰는 사람은 서버를 켤 수 없음 |
| M20 | 처음 확인 실패: 서버 오류 [App.tsx] `startErrorMessage` | `서버 안에서 오류가 났습니다. (상태 코드 {코드}) 잠시 뒤 다시 시도해 주세요.` | `서버에 문제가 생겼어요. 잠시 뒤 다시 시도해 주세요. (상태 코드 {코드})` | 합니다체 → 해요체, 코드는 맨 뒤로 |
| M21 | 처음 확인 실패: 답을 못 읽음 [App.tsx] `startErrorMessage` | `서버 응답을 이해하지 못했습니다. 화면 서버의 /api 연결 설정을 확인해 주세요.` | `서버 답을 읽지 못했어요. 잠시 뒤 다시 시도해 주세요.` | 합니다체. "/api 연결 설정"은 개발자 말 |
| M22 | 처음 확인 실패: 그 밖 [App.tsx] `startErrorMessage` | `로그인 상태를 확인하지 못했습니다. (상태 코드 {코드}) 주소가 맞는지 확인한 뒤 다시 시도해 주세요.` | `로그인 상태를 확인하지 못했어요. 주소가 맞는지 본 뒤 다시 시도해 주세요. (상태 코드 {코드})` | 합니다체 → 해요체, 코드는 맨 뒤로 |
| M23 | 처음 확인 실패 다시 버튼 [App.tsx] `tr('다시 시도')` | `다시 시도` | | |
| M24 | 로그인 화면 안내: 다른 탭에서 로그아웃 [App.tsx] `why === 'broadcast'` | `다른 탭에서 로그아웃했습니다. 다시 로그인해 주세요.` | `다른 탭에서 로그아웃했어요. 다시 로그인해 주세요.` | 합니다체 → 해요체 |
| M25 | 로그인 화면 안내: 로그인 풀림 [App.tsx] `why === 'broadcast'` | `로그인이 풀렸습니다. 다시 로그인해 주세요.` | `로그인이 풀렸어요. 다시 로그인해 주세요.` | 합니다체 → 해요체 |
| M26 | 로그인 화면 안내: 쓰다가 로그인 풀림 [App.tsx] `로그인이 만료되었습니다` | `로그인이 만료되었습니다. 다시 로그인해 주세요.` | `로그인이 풀렸어요. 다시 로그인해 주세요.` | 같은 일을 M25는 "풀렸다", 여기는 "만료"라고 부름 |
| M27 | 로그인 화면 안내: 직접 로그아웃 [App.tsx] `tr('로그아웃했습니다.')` | `로그아웃했습니다.` | `로그아웃했어요.` | 합니다체 → 해요체 |
| M28 | 로그인 화면 안내: 가입 끝 [App.tsx] `가입이 완료되었습니다` | `가입이 완료되었습니다. 로그인해 주세요.` | `가입했어요. 로그인해 주세요.` | 합니다체, "완료되었습니다"가 딱딱함 |
| M29 | 서버 안내: 오래 안 써서 로그아웃 [LoginCheckInterceptor.java] `idleLimit.toMinutes()` · 테스트: `SessionEndTests`, `SessionIdleServerTests` | `{분}분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요.` | `{분}분 동안 쓰지 않아서 로그아웃됐어요. 다시 로그인해 주세요.` | 합니다체 → 해요체 |
| M30 | 서버 안내: 로그인 판 번호 없음 [LoginCheckInterceptor.java] `String LOGIN_REQUIRED` | `로그인이 필요합니다.` | `로그인이 풀렸어요. 다시 로그인해 주세요.` | 합니다체. 쓰다가 로그인 화면으로 와서 보는 문장이라 까닭과 할 일을 알려 줌 |
| M31 | 서버 안내: 다른 곳에서 비밀번호 바뀜 [LoginCheckInterceptor.java] `LOGIN_ACCESS_CHANGED` · 테스트: `SessionEndTests` | `다른 곳에서 비밀번호가 바뀌어서 로그아웃되었습니다. 새 비밀번호로 다시 로그인해 주세요.` | `다른 곳에서 비밀번호가 바뀌어서 로그아웃됐어요. 새 비밀번호로 다시 로그인해 주세요.` | 합니다체 → 해요체 |
| M32 | 서버 오류: 로그인 안 함 [LoginCheckInterceptor.java] `String LOGIN_REQUIRED` · 테스트: `AuthApiTests` | `로그인이 필요합니다.` | `로그인이 필요해요.` | 합니다체 → 해요체 |
| M33 | 서버 오류: 다른 탭에서 계정이 바뀜 [AccountMatchInterceptor.java] `accountChanged` · 테스트: `AccountMatchApiTests` | `다른 탭에서 계정이 바뀌었습니다. 화면을 다시 불러옵니다.` | `다른 탭에서 계정이 바뀌었어요. 화면을 다시 불러올게요.` | 합니다체 → 해요체 |
| M34 | 서버 오류: 요청 머리글 없음 [CsrfHeaderInterceptor.java] `preHandle` · 테스트: `AuthApiTests` | `잘못된 요청입니다.` | `요청이 올바르지 않아요. 새로고침한 뒤 다시 해 주세요.` | 합니다체. 할 일을 알려 줌 |
| M35 | 서버 오류: 다른 요청과 겹침 [LockConflictAdvice.java] `lockFailed` · 테스트: `TeamJoinLimitTests` | `다른 요청과 겹쳐서 처리하지 못했습니다. 잠시 후 다시 해 주세요.` | `다른 요청과 겹쳐서 처리하지 못했어요. 잠시 뒤 다시 해 주세요.` | 합니다체 → 해요체, 다른 문구는 "잠시 뒤" |

## 알림 종

| 번호 | 어디 | 지금 문구 | 바꿀 문구 | 왜 |
|---|---|---|---|---|
| B1 | 종 버튼 (화면 읽기, 안 읽은 것 없음) [NotificationBell.tsx] `안 읽은 알림` | `알림` | | |
| B2 | 종 버튼 (화면 읽기, 안 읽은 것 있음) [NotificationBell.tsx] `안 읽은 알림` | `알림, 안 읽은 알림 {개수}개` | | |
| B3 | 종 위 숫자 (100개 넘음) [NotificationBell.tsx] `bell-badge` | `99+` | | |
| B4 | 목록 칸 이름 (화면 읽기) [NotificationBell.tsx] `알림 목록` | `알림 목록` | | |
| B5 | 목록 제목 [NotificationBell.tsx] `<h2>` | `알림` | | |
| B6 | 불러오는 중 [NotificationBell.tsx] `불러오는 중` | `불러오는 중...` | | |
| B7 | 알림이 없을 때 [NotificationBell.tsx] `아직 알림이` | `아직 알림이 없어요. 일정을 넣을 때 알림을 고르면 그 시각에 여기에 떠요.` | | |
| B8 | 못 본 알림이 남았을 때 [NotificationBell.tsx] `아직 못 본 알림이` | `아직 못 본 알림이 {개수}개 더 있어요. 닫았다가 다시 열면 보여요.` | | |
| B9 | 안 읽은 알림 앞 (화면 읽기) [NotificationBell.tsx] `새 알림` | `새 알림: ` | | |
| B10 | 알림 문장 (서버) [ReminderService.java] `messageOf` · 테스트: `ReminderMailTests`, `ReminderServiceTests` | `{남은 시간} 일정: {월}월 {일}일 {시:분} {일정 제목}` | | |
| B11 | 알림 문장의 남은 시간 (서버) [ReminderService.java] `String lead` (현재는 추가 알림 표시) · 테스트: `ReminderMailTests`, `ReminderServiceTests` | `{분}분 뒤` / `{시}시간 뒤` / `{시}시간 {분}분 뒤` / `하루 뒤` | `{분}분 뒤` (0분이면 `곧`) / `{시}시간 뒤` / `{시}시간 {분}분 뒤` / `하루 뒤` | 시작 직전에 알리면 "0분 뒤 일정"이 나올 수 있음 |
| B12 | 일정 알림 고르기 값 (캘린더 일정 칸에서 씀) [reminders.ts] `REMIND_CHOICES`, `remindText` · 테스트: `reminders.test.ts` | `알림 없음` / `5분 전` / `10분 전` / `30분 전` / `1시간 전` / `하루 전` (그 밖: `{분}분 전`) | | |
| B13 | 알림 메일 제목 (서버) [ReminderMailer.java] `[펜타스크] 일정 알림` · 테스트: `ReminderMailTests` | `[펜타스크] 일정 알림` | | |
| B14 | 알림 메일 끝줄 (서버) [ReminderMailer.java] `이메일 알림을 켠` | `펜타스크에서 이메일 알림을 켠 분께 보내는 메일입니다.\n그만 받으려면 메뉴 > 설정에서 이메일 알림을 꺼 주세요.` | | |

## 공통으로 본 점

- 화면(프론트) 글은 거의 해요체인데, 서버가 보내는 오류와 App.tsx의 로그인·시작 안내는 합니다체가 많다. 한 화면에서 "바꿨어요" 다음에 "맞지 않습니다"가 뜨는 식이라, 서버 문구를 해요체로 맞추는 것이 가장 큰 일이다.
- 같은 것을 다르게 부른다: "달력"과 "캘린더"(L2, S43), 로그인이 "풀렸다"와 "만료되었다"(M25, M26), "다시 해 주세요"와 "다시 시도해 주세요"(S21 등), "잠시 후"와 "잠시 뒤"(M35).
- 같은 일을 하는 버튼 이름이 다르다: "닉네임 저장", "상황 저장"인데 비밀번호만 "비밀번호 바꾸기"(S16).
- 서버 오류가 화면의 칸 이름을 다르게 부른다: "'기본 라벨도 더하기'"(S38)와 실제 체크 칸 글(S32).
- 서버가 "새로고침한 뒤 다시"라고 하는데 화면은 이미 목록을 다시 받아 온다(L31). 사람이 하지 않아도 되는 일을 시키지 않게 맞추면 좋다.
- 시작 실패 안내(M19~M22)에 "서버가 켜져 있는지", "/api 연결 설정"처럼 개발자에게만 맞는 말이 있다.

</details>

[AccountMatchInterceptor.java]: ../../../src/main/java/com/planner/config/AccountMatchInterceptor.java
[App.tsx]: ../../../frontend/src/App.tsx
[CsrfHeaderInterceptor.java]: ../../../src/main/java/com/planner/config/CsrfHeaderInterceptor.java
[labelColors.ts]: ../../../frontend/src/labelColors.ts
[LabelController.java]: ../../../src/main/java/com/planner/label/LabelController.java
[LabelService.java]: ../../../src/main/java/com/planner/label/LabelService.java
[LabelSettings.tsx]: ../../../frontend/src/LabelSettings.tsx
[LockConflictAdvice.java]: ../../../src/main/java/com/planner/config/LockConflictAdvice.java
[LoginCheckInterceptor.java]: ../../../src/main/java/com/planner/config/LoginCheckInterceptor.java
[MenuPage.tsx]: https://github.com/strawberrysusu/pentask/blob/4041200ba750ead60907851ef8deb9d75a284114/frontend/src/MenuPage.tsx
[NotificationBell.tsx]: ../../../frontend/src/NotificationBell.tsx
[old-LabelSettings.tsx]: https://github.com/strawberrysusu/pentask/blob/7590e9deafdef90dc53a5132cb9ee886853aea41/frontend/src/LabelSettings.tsx
[PentaskLogo.tsx]: ../../../frontend/src/ui/components/PentaskLogo.tsx
[PresetLabelSeeder.java]: ../../../src/main/java/com/planner/label/PresetLabelSeeder.java
[ReminderMailer.java]: ../../../src/main/java/com/planner/notification/ReminderMailer.java
[reminders.ts]: ../../../frontend/src/reminders.ts
[ReminderService.java]: ../../../src/main/java/com/planner/notification/ReminderService.java
[SettingsController.java]: ../../../src/main/java/com/planner/settings/SettingsController.java
[SettingsPage.tsx]: ../../../frontend/src/SettingsPage.tsx
[SidebarContent.tsx]: ../../../frontend/src/ui/components/SidebarContent.tsx
[SignupValidator.java]: ../../../src/main/java/com/planner/auth/SignupValidator.java
[Situation.java]: ../../../src/main/java/com/planner/user/Situation.java
[TooManyAttempts.java]: ../../../src/main/java/com/planner/common/TooManyAttempts.java
[TopBar.tsx]: ../../../frontend/src/ui/components/TopBar.tsx
[UseType.java]: ../../../src/main/java/com/planner/user/UseType.java
[WeakPasswords.java]: ../../../src/main/java/com/planner/auth/WeakPasswords.java
