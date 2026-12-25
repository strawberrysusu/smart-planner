# 02. 가입하고 로그인하기

## 가입했는데 왜 다시 로그인해야 할까요?

**가입**은 회원 정보를 처음 기록하는 일이에요. **로그인**은 지금 접속한 사람이 그 회원임을 확인하고, 이후에도 누가 요청하는지 알아볼 수 있게 하는 일이에요. 여기서는 이메일 가입을 따라가요.

### 이메일 가입을 한 번 따라가요

1. [SignupForm.tsx](../../frontend/src/SignupForm.tsx)의 `submit`이 비밀번호와 확인 칸을 비교해요. 둘이 다르면 여기서 멈춰요. 같으면 이메일·비밀번호·닉네임 세 값만 `POST /api/auth/signup`으로 보내요.
2. [AuthController.java](../../src/main/java/com/planner/auth/AuthController.java)를 열어 `@RequestMapping("/api/auth")`과 `@PostMapping("/signup")`을 찾아요. 두 부분을 이으면 방금 본 주소가 돼요. `@`로 시작하는 표시는 스프링이 어느 메서드를 부를지 정하는 데 쓰여요.
3. [SignupValidator.java](../../src/main/java/com/planner/auth/SignupValidator.java)에서 이메일 모양, 비밀번호 길이와 쉬운 조합, 닉네임을 확인해요. 틀린 값은 `400`, 이미 가입한 주소는 `409`로 응답해요.
4. 값이 맞아도 아직 회원을 만들지 않아요. [SignupVerificationService.java](../../src/main/java/com/planner/auth/SignupVerificationService.java)가 6자리 인증번호를 메일로 보내고, 번호와 비밀번호 해시를 10분 동안만 기억해요. 비밀번호는 원문 대신 BCrypt로 만든 해시를 써요. 같은 비밀번호를 새로 해시해도 값이 달라질 수 있어서 로그인할 때는 `matches`를 사용해요.
5. 메일로 받은 번호를 `POST /api/auth/signup/verify`로 보내면 [AuthService.java](../../src/main/java/com/planner/auth/AuthService.java)의 `createUserWithPasswordHash`가 회원을 저장하고 `201`이 돌아와요. [App.tsx](../../frontend/src/App.tsx)의 `onSignedUp`은 로그인 창을 열어요. 아직 내 일정을 읽을 수 있는 상태는 아니에요.

### 다음 요청 때도 내가 누군지 어떻게 알까요?

[LoginForm.tsx](../../frontend/src/LoginForm.tsx)의 `await login`에서 [api.ts](../../frontend/src/api.ts)의 `function login`을 따라가요. 서버의 `AuthController.login`이 입력을 확인하고 `AuthService.login`에 비교를 부탁해요.

| 단계 | 예시와 코드에서 찾을 이름 |
| --- | --- |
| 회원 찾기 | `normalizeEmail`에서 앞뒤 공백을 지우고 소문자로 맞춰요. `findByEmail`이 회원을 찾지 못하면 `Optional`이 비어요. |
| 비밀번호 확인 | 회원이 없거나 비밀번호가 맞지 않으면 같은 문장과 `401`로 답해요. 시도가 너무 잦다면 `429`가 올 수 있어요. |
| 로그인 기록 만들기 | [SessionIssuer.start](../../src/main/java/com/planner/auth/SessionIssuer.java)가 새 세션을 준비해요. 세션은 서버가 기억하는 로그인 기록이에요. 브라우저는 쿠키에 담긴 번호로 그 기록을 다시 찾을 수 있어요. |
| 새로고침 | `App.tsx`에서 `checkAccount('startup')`을 찾아요. `GET /api/auth/me`로 현재 회원을 확인해요. 설문을 마치지 않았으면 설문이 먼저 열려요. |
| 끝내기 | `POST /api/auth/logout`은 현재 로그인과 해당 기기의 복원 정보를 정리해요. 정상 응답은 본문이 없는 `204`예요. |

### 왜 탭 두 개에서 같은 회원이 보일까요?

같은 브라우저 프로필의 일반 탭들은 이 사이트의 쿠키를 공유해요. 왼쪽 탭이 3번 회원을 보여 주는데 오른쪽에서 8번으로 로그인했다면, 왼쪽의 낡은 화면에서 8번의 일정을 고치면 안 돼요.

[WebConfig.java](../../src/main/java/com/planner/config/WebConfig.java)의 `addInterceptors`에서 `.order(`를 검색해요. 값을 바꾸는 요청의 표시, 로그인 여부, 화면과 현재 회원 일치, 실제 사용 기록까지 네 단계가 있어요. **주소마다 적용되는 단계가 달라요.** 로그인 전에도 필요한 가입·이메일 로그인 등은 `PUBLIC_AUTH`에 있어요. 현재 회원을 알아보는 `/me`는 화면과 비교하는 단계를 건너뛰어요.

- 공용 PC에서는 로그인 유지를 끄고, 끝나면 로그아웃해요. 유지하지 않을 때 30분간 사용하지 않으면 다시 로그인해야 해요. 글을 쓰는 동안에는 [sessionActivity.ts](../../frontend/src/sessionActivity.ts)가 키 입력 같은 조작을 감지해요.
- 개인 기기에서 로그인을 유지하면 세션이 사라져도 기기 인증이 유효한 동안 다시 확인할 수 있어요. 서버의 [PersistentLoginService.java](../../src/main/java/com/planner/auth/PersistentLoginService.java)와 [LoginCheckInterceptor.java](../../src/main/java/com/planner/config/LoginCheckInterceptor.java)를 함께 봐요. 자동 조회 자체로 만료를 계속 미루지 않아요.
- Google 로그인은 [선택 기능](../google-login.md)이에요. 서버가 기능을 꺼 둔 경우에는 버튼이 보이지 않아요. 이메일이 일치하는 기존 회원은 처음 한 번 펜타스크 비밀번호를 확인하면 연결돼요.

### 여기까지 이해했는지 확인해요

[AuthApiTests.java](../../src/test/java/com/planner/auth/AuthApiTests.java)에서 `signupLoginMeLogoutFlow`를 실행해요. 가입 후, 로그인 후, 로그아웃 후 중 언제 `/me`가 회원 정보를 줄 수 있는지 설명해 보세요. **회원 기록은 로그아웃해도 DB에 남고, 지금 누구인지 확인하는 로그인 상태는 끝난다**는 차이가 핵심이에요.

[다음 수업에서 설문과 기본 라벨 살펴보기](03-survey-labels.md)

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

> **로그인 유지 업데이트:** 아래의 30분 만료 설명은 일반 세션 기준입니다. 새 로그인 화면에서 ‘이 기기에서 로그인 유지’를 켜면 일반 세션이 끝나더라도 같은 기기의 유효한 로그인 유지 쿠키로 복원합니다. 알림의 자동 조회만으로 장기 유효기간이 늘어나지는 않습니다. [현재 사용자 동작](../../README.md#로그인-유지)

> **Google 로그인(선택):** 아래는 이메일 가입·로그인 경로를 설명합니다. Google을 켜면 브라우저가 Google 팝업에서 받은 ID 토큰을 우리 서버로 전달하고, 검증에 성공하면 같은 플래너 세션·로그인 유지 경로를 사용합니다. 기존 회원 연결과 운영 설정은 [Google 로그인 가이드](../google-login.md)를 참고하세요.

두 번째 기능입니다. 회원가입을 하고, 로그인을 하고, 새로고침을 해도 로그인이 유지되고, 로그아웃을 할 수 있습니다. 그리고 로그인하지 않은 사람은 서버의 기능을 쓰지 못하게 막았습니다. 뒤에 만들 캘린더와 팀 기능은 전부 "지금 요청을 보낸 사람이 누구인가"를 알아야 하므로, 이 기능이 그 바탕이 됩니다.

화면에서 서버로 요청이 가는 길 자체는 01번 글(`01-request-flow.md`)과 같습니다. 여기서는 그 위에 새로 얹힌 것만 설명합니다.

파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드를 볼 수 있습니다. 같은 파일도 설명마다 버전이 다를 수 있습니다.

## 먼저 알아둘 낱말

쿠키는 서버가 브라우저에게 맡기는 작은 쪽지입니다. 브라우저는 쪽지를 받아 두었다가, 같은 사이트에 요청을 보낼 때마다 알아서 다시 붙여 보냅니다.

세션은 서버가 기억하는 사물함입니다. 로그인에 성공하면 서버는 사물함 하나를 만들어 "이 사물함의 주인은 3번 회원"이라고 적어 두고, 사물함 번호표만 쿠키로 브라우저에게 줍니다. 쿠키 이름은 `JSESSIONID`입니다. 브라우저가 가진 것은 번호표뿐이고, 누구인지는 서버만 압니다.

해시는 되돌릴 수 없게 갈아 버린 값입니다. 비밀번호 `sunny-day-2026`을 해시로 바꾸면 `$2a$10$...`로 시작하는 60글자가 나오는데, 이 60글자를 가지고 원래 비밀번호를 알아낼 수는 없습니다. DB에는 이 값만 저장합니다.

문지기는 컨트롤러 앞에 서서 요청을 먼저 살펴보는 코드입니다. 스프링에서는 인터셉터라고 부릅니다. 통과시키거나, 그 자리에서 돌려보냅니다.

## 파일 지도

서버 쪽 (`src/main/java/com/planner/`)

| 파일 | 하는 일 |
|---|---|
| `user/User.java` | DB의 users 표 한 줄을 나타내는 클래스 |
| `user/UserRepository.java` | users 표에서 찾고 저장하는 창구 |
| `auth/AuthController.java` | 가입, 로그인, 내 정보, 로그아웃 요청을 받는 곳 |
| `auth/AuthService.java` | 비밀번호를 해시로 바꾸고, 저장하고, 맞는지 비교하는 곳 |
| `auth/SignupValidator.java` | 가입할 때 입력값이 규칙에 맞는지 검사 |
| `auth/WeakPasswords.java` | 너무 쉬운 비밀번호(같은 글자 되풀이, 차례대로 이어지는 글자, 많이 쓰는 비밀번호)를 알아봄 |
| `auth/LoginSession.java` | 세션에서 회원 번호를 꺼내는 곳 |
| `auth/SignupRequest.java`, `LoginRequest.java` | 화면이 보내는 값을 담는 상자 |
| `auth/UserResponse.java`, `MessageResponse.java` | 화면에 돌려주는 값을 담는 상자 |
| `config/PasswordConfig.java` | 비밀번호 해시 도구(BCrypt)를 등록 |
| `config/CsrfHeaderInterceptor.java` | 문지기 1. 바꾸는 요청에 약속한 헤더가 있는지 확인 |
| `config/LoginCheckInterceptor.java` | 문지기 2. 로그인했는지 확인 |
| `config/AccountMatchInterceptor.java` | 문지기 3. 화면이 믿는 회원과 지금 로그인한 회원이 같은지 확인 (다른 탭에서 계정이 바뀐 경우) |
| `config/WebConfig.java` | 세 문지기를 어느 주소 앞에 세울지 정함 |

화면 쪽 (`frontend/src/`)

| 파일 | 하는 일 |
|---|---|
| `api.ts` | 서버에 요청을 보내는 함수 하나. 화면의 모든 요청이 여기를 지나감 |
| `App.tsx` | 로그인했는지에 따라 어떤 화면을 보여 줄지 정함 |
| `LoginForm.tsx` | 로그인 화면 |
| `SignupForm.tsx` | 회원가입 화면 |

주소는 네 개입니다.

| 주소 | 하는 일 | 로그인 필요 |
|---|---|---|
| `POST /api/auth/signup` | 회원가입 | 아니오 |
| `POST /api/auth/login` | 로그인 | 아니오 |
| `GET /api/auth/me` | 지금 로그인한 사람이 누구인지 | 예 |
| `POST /api/auth/logout` | 로그아웃 | 예 |

## DB에 생긴 것

회원 정보는 MySQL의 `smart_planner` DB 안 `users` 표에 들어갑니다. 열은 다섯 개입니다.

| 열 | 내용 | 코드 (`User.java`) |
|---|---|---|
| `id` | 회원 번호. DB가 1, 2, 3 순서로 붙임 | 18~20줄 |
| `email` | 이메일. 비어 있을 수 없고 같은 값이 두 번 들어갈 수 없음 | 23~24줄 |
| `password_hash` | 비밀번호를 해시로 바꾼 60글자 | 27~28줄 |
| `nickname` | 화면에 보여 줄 이름 | 31~32줄 |
| `created_at` | 가입한 시각 | 35~36줄 |

운영 MySQL에서는 [Flyway V1 2~20줄](https://github.com/strawberrysusu/smart-planner/blob/290904193d02a57f25a7b018a78c35d7e6130201/src/main/resources/db/migration/V1__planner_schema.sql#L2-L20)에 회원 표 정의가 있습니다. 로컬 개발 환경에서는 [`application.properties` 7~8줄](https://github.com/strawberrysusu/smart-planner/blob/290904193d02a57f25a7b018a78c35d7e6130201/src/main/resources/application.properties#L7-L8)의 설정에 따라 Hibernate가 서버를 켤 때 `User.java`를 보고 표를 만듭니다. 자바의 `passwordHash`는 DB의 `password_hash` 열에 대응합니다.

## 가입: 버튼에서 DB까지

가입 화면에 이메일 `Susu@Example.com`, 비밀번호 `sunny-day-2026`, 닉네임 `수수`를 넣고 "가입하기"를 눌렀다고 하고 따라가 보겠습니다.

1. [`SignupForm.tsx` 45줄](https://github.com/strawberrysusu/smart-planner/blob/9040c63b0bdc6a412e85339e2529bfb080ceb596/frontend/src/SignupForm.tsx#L45)의 `onSubmit={submit}` 때문에 18줄의 `submit` 함수가 실행됩니다.
2. 23줄에서 비밀번호와 비밀번호 확인이 같은지 봅니다. 다르면 서버에 보내지 않고 여기서 끝납니다.
3. 30줄에서 `api('POST', '/api/auth/signup', { email, password, nickname })`를 부릅니다.
4. [`api.ts` 230줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/api.ts#L230)의 `fetch`가 요청을 보냅니다. 233줄의 `JSON.stringify`가 세 값을 `{"email":"Susu@Example.com","password":"password1","nickname":"수수"}`라는 글자로 바꿔서 요청 안에 넣습니다. 213줄과 215줄은 요청에 붙이는 표시(헤더) 두 개입니다.
5. 요청은 01번 글에서 본 대로 화면 서버(5173)를 거쳐 스프링 서버(8080)로 갑니다.
6. 문지기 1이 먼저 봅니다. POST 요청이므로 [`CsrfHeaderInterceptor.java` 23줄](https://github.com/strawberrysusu/smart-planner/blob/2b77c3e1678459f88416b00d15a70163d34fcac9/src/main/java/com/planner/config/CsrfHeaderInterceptor.java#L23)에서 `X-Requested-With` 헤더가 있는지 확인하고, 있으니 통과시킵니다.
7. 문지기 2는 가입 주소를 검사하지 않습니다. `WebConfig.java`의 `PUBLIC_AUTH`에서 이메일 가입 주소를 공개 경로로 지정했기 때문입니다. 가입하려는 사람은 아직 로그인할 수가 없으니까요.
8. [`AuthController.java` 56줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/auth/AuthController.java#L56)의 `signup` 메서드가 실행됩니다. 스프링이 요청 안의 글자를 `SignupRequest` 상자에 담아서 넘겨줍니다.
9. 58줄에서 `SignupValidator.validate`로 입력값을 검사합니다. 문제가 있으면 60줄에서 400과 안내 문장을 돌려주고 끝납니다.
10. 64줄에서 이미 가입된 이메일인지 봅니다. 있으면 65줄에서 409와 "이미 가입된 이메일입니다."를 돌려줍니다.
11. 73줄에서 `authService.createUser`를 부릅니다.
12. [`AuthService.java` 44줄](https://github.com/strawberrysusu/smart-planner/blob/2b77c3e1678459f88416b00d15a70163d34fcac9/src/main/java/com/planner/auth/AuthService.java#L44)에서 비밀번호를 해시로 바꿉니다. 45줄에서 이메일을 소문자로 맞추고 `User`를 만듭니다. 46줄의 `userRepository.save(user)`가 DB에 저장합니다.
13. [`AuthController.java` 82줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/auth/AuthController.java#L82)에서 201과 회원 정보를 돌려줍니다. 이 회원 정보(`UserResponse`)에는 번호, 이메일, 닉네임만 있고 비밀번호와 관련된 값은 없습니다.
14. 화면으로 돌아와서 [`SignupForm.tsx` 35줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/SignupForm.tsx#L35)이 `onSignedUp()`을 부르고, [`App.tsx` 292~293줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L292-L293)이 "가입이 완료되었습니다. 로그인해 주세요."라는 안내와 함께 로그인 화면으로 바꿉니다.

값이 어떻게 바뀌는지만 따로 보면 이렇습니다.

| 어디서 | 이메일 | 비밀번호 |
|---|---|---|
| 화면에 입력한 값 | `Susu@Example.com` | `password1` |
| [`AuthService.java` 44~45줄](https://github.com/strawberrysusu/smart-planner/blob/2b77c3e1678459f88416b00d15a70163d34fcac9/src/main/java/com/planner/auth/AuthService.java#L44-L45)을 지난 뒤 | `susu@example.com` | `$2a$10$`로 시작하는 60글자 |
| DB에 저장된 값 | `susu@example.com` | 위와 같은 60글자 |

이메일을 소문자로 맞추는 것은 [`AuthService.java` 32~34줄](https://github.com/strawberrysusu/smart-planner/blob/2b77c3e1678459f88416b00d15a70163d34fcac9/src/main/java/com/planner/auth/AuthService.java#L32-L34)의 `normalizeEmail`입니다. 가입할 때와 로그인할 때 모두 이 메서드를 거치기 때문에 `Susu@Example.com`으로 가입하고 `susu@example.com`으로 로그인해도 같은 사람으로 봅니다.

### 가입 규칙

[`SignupValidator.java` 14~66줄](https://github.com/strawberrysusu/smart-planner/blob/df7d673171db678d9c0ef1a349eda2e5c68117b9/src/main/java/com/planner/auth/SignupValidator.java#L14-L66)에 if문으로 적혀 있습니다. 위에서부터 차례로 검사하고, 처음 걸린 규칙의 문장을 돌려줍니다.

| 규칙 | 걸렸을 때 화면에 뜨는 문장 | 줄 |
|---|---|---|
| 세 칸 중 빈 칸이 없어야 함 | 입력값을 확인해 주세요. | 16~18 |
| 이메일은 100자 이하 | 이메일은 100자 이하여야 합니다. | 21~23 |
| 이메일은 `글자@글자.글자` 모양 | 이메일 형식이 올바르지 않습니다. | 24~26 |
| 비밀번호는 8자 이상 | 비밀번호는 8자 이상이어야 합니다. | 41~43 |
| 비밀번호는 영문 72자, 한글 24자 이하 | 비밀번호가 너무 깁니다. | 45~47 |
| 비밀번호가 너무 쉬우면 안 됨 (아래) | 비밀번호가 너무 쉽습니다. ... | 49, `WeakPasswords.java` |
| 닉네임은 20자 이하 | 닉네임은 1~20자로 입력해 주세요. | 58~60 |
| 닉네임에 글자나 숫자가 하나는 있어야 함 | 닉네임에는 글자나 숫자가 하나 이상 있어야 합니다. | 62~64 |

#### 너무 쉬운 비밀번호

예전에는 비밀번호의 길이(8자 이상)만 봐서 `12345678`, `aaaaaaaa`, `password1`도 가입할 수 있었습니다. 남의 이메일을 아는 사람이 이런 흔한 비밀번호 몇 개만 넣어 봐도 들어올 수 있습니다(독립 리뷰 D9). 그래서 길이가 맞으면 [`WeakPasswords.java` 72줄](https://github.com/strawberrysusu/smart-planner/blob/df7d673171db678d9c0ef1a349eda2e5c68117b9/src/main/java/com/planner/auth/WeakPasswords.java#L72)의 `reason`이 세 가지를 더 봅니다. 대소문자는 구별하지 않습니다.

| 막는 것 | 예 | 화면에 뜨는 문장 |
|---|---|---|
| 같은 글자나 4글자까지의 짧은 묶음을 되풀이한 것 (77줄) | `aaaaaaaa`, `12121212`, `abcabcab`, `qwerqwer` | 비밀번호가 너무 쉽습니다. 같은 글자나 짧은 묶음을 되풀이한 비밀번호(예: aaaaaaaa, 12121212)는 쓸 수 없습니다. |
| 차례대로 이어지는 글자, 앞으로든 거꾸로든 (82줄, 줄은 25줄) | `12345678`, `87654321`, `1234567890`, `abcdefgh`, `qwertyui`(키보드 한 줄), `가나다라마바사아` | 비밀번호가 너무 쉽습니다. 차례대로 이어지는 글자(예: 12345678, abcdefgh, 87654321, qwertyui)는 쓸 수 없습니다. |
| 많이 쓰는 비밀번호, 그리고 그 뒤에 숫자·기호만 붙인 것 (86줄, 목록은 46줄) | `password`, `Password1!`, `qwer1234`, `1q2w3e4r`, `iloveyou2`, `dkssudgktpdy`(한글 자판으로 친 "안녕하세요") | 비밀번호가 너무 쉽습니다. 많이 쓰는 비밀번호(예: password, qwer1234, iloveyou)나 거기에 숫자·기호만 붙인 것은 쓸 수 없습니다. |

앞의 두 가지는 앞이나 뒤에 한 글자만 덧붙인 것도 막습니다(`a1234567`, `12345678!`, `aaaaaaa1`). 많이 쓰는 비밀번호 목록은 세계에서 가장 많이 쓰인다는 비밀번호 목록들의 윗부분과 한국에서 많이 쓰는 것에서 골랐고, 일부러 짧게 두었습니다. 그래서 "절대 뚫리지 않는 비밀번호"를 보장하지는 않고, 누구나 먼저 넣어 볼 만한 것만 막습니다. 이미 가입한 사람의 비밀번호는 로그인 때 검사하지 않으므로, 예전에 쉬운 비밀번호로 가입한 사람도 그대로 로그인됩니다. 설정의 비밀번호 바꾸기도 같은 규칙을 씁니다(06번 글). 쉬운 새 비밀번호는 지금 비밀번호를 확인하기 전에 막히므로 "틀린 시도"로 세지 않습니다.

화면 쪽에는 "비밀번호 확인이 같은지" 말고는 검사가 없습니다. 규칙을 화면과 서버 두 군데에 적으면 한쪽만 고쳤을 때 어긋나기 때문에 서버 한 곳에만 두었습니다. 그리고 화면의 검사는 믿을 수가 없습니다. 화면을 거치지 않고 서버로 직접 요청을 보내는 방법이 얼마든지 있어서, 막는 일은 반드시 서버가 해야 합니다.

## 비밀번호는 어떻게 저장되나

[`AuthService.java` 44줄](https://github.com/strawberrysusu/smart-planner/blob/2b77c3e1678459f88416b00d15a70163d34fcac9/src/main/java/com/planner/auth/AuthService.java#L44) 한 줄이 전부입니다.

```java
String passwordHash = passwordEncoder.encode(rawPassword);
```

`passwordEncoder`는 [`PasswordConfig.java` 15줄](https://github.com/strawberrysusu/smart-planner/blob/df7d673171db678d9c0ef1a349eda2e5c68117b9/src/main/java/com/planner/config/PasswordConfig.java#L15)에서 등록한 BCrypt라는 도구입니다. `encode`에 `sunny-day-2026`을 넣으면 60글자가 나오고, 원래 비밀번호는 이 줄을 지나면 어디에도 남지 않습니다. DB가 통째로 새어 나가도 비밀번호 자체는 알 수 없게 하려는 것입니다.

같은 비밀번호를 두 번 넣어도 결과는 매번 다릅니다. BCrypt가 넣을 때마다 무작위 값(소금이라고 부릅니다)을 섞기 때문입니다. 그래서 두 사람이 같은 비밀번호를 써도 DB에서는 서로 다른 값으로 보입니다.

그러면 로그인할 때는 어떻게 비교할까요. 저장된 60글자 안에 그때 쓴 소금이 같이 들어 있어서, 입력한 비밀번호를 같은 소금으로 다시 갈아 보고 결과가 같은지 봅니다. 이 일을 하는 것이 [`AuthService.java` 74줄](https://github.com/strawberrysusu/smart-planner/blob/0f9b709dc4eaf779080cb054b320273c50f069c4/src/main/java/com/planner/auth/AuthService.java#L74)의 `passwordEncoder.matches`입니다.

## 로그인: 번호표를 받기까지

1. [`LoginForm.tsx` 38줄](https://github.com/strawberrysusu/smart-planner/blob/2b77c3e1678459f88416b00d15a70163d34fcac9/frontend/src/LoginForm.tsx#L38)의 `onSubmit={submit}` 때문에 17줄의 `submit`이 실행되고, 23줄에서 `api('POST', '/api/auth/login', { email, password })`를 부릅니다.
2. 문지기 1은 헤더가 있으니 통과시키고, 문지기 2는 로그인 주소를 검사하지 않습니다.
3. [`AuthController.java` 87줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/auth/AuthController.java#L87)의 `login` 메서드가 실행됩니다. 103줄에서 `authService.login`을 부릅니다. 그 전에 97줄에서 로그인 시도 횟수를 먼저 봅니다(9단계에서 넣음). 짧은 시간에 너무 여러 번 틀렸으면 비밀번호를 비교하지 않고 429로 돌려보냅니다. 자세한 것은 [07번 글](07-deploy.md)에 있습니다.
4. [`AuthService.java` 61줄](https://github.com/strawberrysusu/smart-planner/blob/0f9b709dc4eaf779080cb054b320273c50f069c4/src/main/java/com/planner/auth/AuthService.java#L61)에서 이메일이 가입 때와 같은 모양(영문·숫자 등, 100자 이하)인지 보고, 66줄에서 이메일로 회원을 찾고, 74줄에서 비밀번호를 비교합니다. 맞으면 그 회원을, 틀리면 `null`을 돌려줍니다.
5. `null`이면 [`AuthController.java` 105줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/auth/AuthController.java#L105)에서 401과 "이메일 또는 비밀번호가 올바르지 않습니다."를 돌려줍니다. 이메일이 없는 경우와 비밀번호가 틀린 경우에 같은 문장을 씁니다. 다르게 답하면 아무 이메일이나 넣어 보면서 누가 가입했는지 알아낼 수 있기 때문입니다.
6. 맞으면 109줄에서 시도 기록을 지우고 110줄에서 `startSession`을 부릅니다.

`startSession`은 [`AuthController.java` 140~151줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/auth/AuthController.java#L140-L151)입니다.

```java
endSession(httpRequest);

HttpSession session = httpRequest.getSession(true);
session.setAttribute(LoginSession.USER_ID, userId);
```

- 142줄 `endSession`은 예전 세션이 있으면 버립니다.
- 147줄 `getSession(true)`는 새 세션(사물함)을 만듭니다.
- 148줄 `setAttribute`는 그 사물함에 "주인은 몇 번 회원"이라고 적습니다. 149줄은 로그인 판 번호(비밀번호를 바꿀 때마다 1씩 느는 번호), 150줄은 "사람이 마지막으로 무언가를 한 시각"을 적습니다. 둘 다 아래 "로그인이 풀리는 때"에서 씁니다.

이때 서버의 답에는 아래와 같은 줄이 붙어서 나갑니다.

```
Set-Cookie: JSESSIONID=(긴 번호); Path=/; HttpOnly; SameSite=Lax
```

이 줄을 만들어 붙이는 코드는 우리 저장소에 없습니다. 스프링 안에 들어 있는 웹 서버(톰캣)가 147줄을 보고 알아서 합니다. 브라우저는 이 줄을 보고 번호표를 저장합니다. `HttpOnly`와 `SameSite=Lax`는 [`application.properties` 18~20줄](https://github.com/strawberrysusu/smart-planner/blob/290904193d02a57f25a7b018a78c35d7e6130201/src/main/resources/application.properties#L18-L20)의 설정에서 온 것이고, 뜻은 아래 "번호표를 지키는 설정"에 적었습니다.

마지막으로 화면에서는 [`LoginForm.tsx` 27줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/LoginForm.tsx#L27)이 `onLoggedIn`을 부르고, [`App.tsx` 312줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L312)의 `setMe(user)`로 로그인한 사람이 기록되어, 343줄부터의 달력·팀·메뉴 화면이 보입니다(설문을 아직 안 했으면 325줄에서 설문부터). 같은 줄 근처의 `setCurrentUserId`(297줄)는 "이 탭은 이 회원의 화면"이라고 적어 두는 일이고, `tellOtherTabs`(302줄)는 같은 브라우저의 다른 탭에 로그인했다고 알리는 일입니다.

## 새로고침해도 로그인이 유지되는 이유

새로고침(F5)을 하면 화면이 기억하던 값은 전부 사라집니다. [`App.tsx` 46줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L46)의 `me`도 처음 값으로 돌아갑니다. 그런데도 로그인이 유지되는 것은 세 곳이 기억하는 것이 서로 다르기 때문입니다.

| 누가 | 무엇을 기억하나 | 새로고침하면 |
|---|---|---|
| 화면 (React) | 로그인한 사람의 이름 등 | 사라짐 |
| 브라우저 | 번호표 (JSESSIONID 쿠키) | 남아 있음 |
| 서버 | 번호표의 주인이 몇 번 회원인지 | 남아 있음 |

그래서 화면이 처음 뜰 때마다 서버에 "지금 로그인한 사람이 누구야?" 하고 물어봅니다.

1. [`App.tsx` 70줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L70)의 `useEffect`는 화면이 처음 뜰 때 실행되는 부분입니다. 73줄에서 `/api/auth/me`를 부릅니다.
2. 브라우저가 이 요청에 번호표 쿠키를 알아서 붙입니다. 우리 코드에는 쿠키를 붙이는 줄이 없습니다.
3. 문지기 2([`LoginCheckInterceptor.java` 44줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/config/LoginCheckInterceptor.java#L44))가 `LoginSession.getUserId`로 회원 번호를 꺼내 봅니다. [`LoginSession.java` 28줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/auth/LoginSession.java#L28)에서 번호표에 맞는 세션을 찾고, 33줄에서 거기 적힌 회원 번호를 꺼냅니다.
4. 번호가 있으면 통과해서 [`AuthController.java` 116줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/auth/AuthController.java#L116)의 `me` 메서드가 회원 정보를 돌려주고, [`App.tsx` 79줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L79)의 `setMe`로 화면이 다시 로그인 상태가 됩니다.
5. 번호가 없으면 문지기 2가 401을 돌려주고, [`App.tsx` 83줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L83)에서 `me`가 `null`이 되어 로그인 화면이 보입니다.

[`App.tsx` 34줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/frontend/src/App.tsx#L34)의 `me`는 세 가지 값을 가집니다.

| `me`의 값 | 뜻 | 보이는 화면 |
|---|---|---|
| `undefined` | 서버에 물어보는 중 | "확인 중..." (272줄) |
| `null` | 로그인하지 않음 | 로그인 또는 가입 화면 (277줄, 292줄) |
| 회원 정보 | 로그인함 | 달력·팀·메뉴 화면 (332줄부터) |

"확인 중"을 따로 둔 이유가 있습니다. 이 단계가 없으면 로그인한 사람이 새로고침을 할 때마다 로그인 화면이 잠깐 보였다가 사라집니다.

## 로그인하지 않은 사람 막기

문지기 세 명을 세우는 곳이 [`WebConfig.java` 38~57줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/config/WebConfig.java#L38-L57)입니다. 셋 다 `/api`로 시작하는 모든 주소 앞에 섭니다. 문지기 3은 아래 "다른 탭에서 계정이 바뀌었을 때"에서 설명합니다.

문지기 2부터 보겠습니다. [`LoginCheckInterceptor.java` 37~95줄](https://github.com/strawberrysusu/smart-planner/blob/91b5f0ff101a71aee2553b109eda3c43212a5556/src/main/java/com/planner/config/LoginCheckInterceptor.java#L37-L95)입니다. 세션에서 회원 번호를 꺼내 보고(43줄), 세션과 로그인 유지 정보가 모두 없으면 401과 "로그인이 필요합니다."를 돌려주고 `false`를 반환합니다. `false`면 요청은 컨트롤러까지 가지 못합니다. 이메일 가입·로그인과 Google 공개 설정·로그인·nonce 발급 요청은 공통 로그인 검사에서 예외입니다(`WebConfig.java`의 `PUBLIC_AUTH`). 단, 연결 목적 nonce는 현재 회원을 별도로 확인하고, Google 연결 API 자체도 로그인한 회원만 호출할 수 있습니다.

이 방식의 좋은 점은 새 기능을 만들 때 드러납니다. 앞으로 `/api/schedules` 같은 주소를 만들면 로그인 검사 코드를 한 줄도 쓰지 않아도 로그인하지 않은 요청은 401이 됩니다. 처음부터 전부 막아 놓고 필요한 공개 인증 주소만 열어 두었기 때문입니다. 01번 글에서 만든 `/api/hello`도 이제는 로그인해야 쓸 수 있습니다.

문지기 1은 [`CsrfHeaderInterceptor.java` 15~32줄](https://github.com/strawberrysusu/smart-planner/blob/2b77c3e1678459f88416b00d15a70163d34fcac9/src/main/java/com/planner/config/CsrfHeaderInterceptor.java#L15-L32)입니다. 조금 낯선 문제를 막습니다. 내가 우리 사이트에 로그인해 둔 채로 다른 사이트를 구경하고 있다고 해 봅시다. 그 사이트가 몰래 우리 서버로 "일정을 지워라" 같은 요청을 보내면, 브라우저는 우리 사이트의 번호표를 붙여서 보낼 수 있습니다. 서버 입장에서는 내가 보낸 것처럼 보입니다. 이런 공격을 CSRF라고 합니다.

그래서 무언가를 바꾸는 요청(POST 등)에는 우리 화면만 붙일 수 있는 표시를 요구합니다. [`api.ts` 215줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/api.ts#L215)의 `'X-Requested-With': 'fetch'`가 그 표시이고, 문지기 1은 23줄에서 이 표시가 없으면 403을 돌려줍니다. 다른 사이트의 페이지는 우리 서버로 가는 요청에 이런 표시를 붙일 수 없습니다. 브라우저가 막기 때문입니다. 읽기만 하는 요청(GET)은 19줄에서 그냥 통과시킵니다.

당시 새 기능을 만들 때 지키던 규칙입니다. 현재 주소별 검사 범위는 [WebConfig.java](../../src/main/java/com/planner/config/WebConfig.java)의 `addInterceptors`에서 확인할 수 있습니다.

- 새 주소는 반드시 `/api` 아래에 만든다. `/api` 밖에는 문지기가 없다.
- 로그인 없이 쓸 수 있는 주소는 가입과 로그인 둘뿐이다. 함부로 늘리지 않는다.
- GET 요청에서는 데이터를 바꾸지 않는다. GET은 문지기 1이 검사하지 않기 때문이다.

한 가지 더 있습니다. 문지기 2는 "로그인했다"는 것만 확인합니다. "이 일정의 주인이 맞는가", "이 팀의 팀원이 맞는가"는 확인하지 않습니다. 그 검사는 캘린더와 팀 기능을 만들 때 기능마다 따로 넣어야 합니다.

### 다른 탭에서 계정이 바뀌었을 때 (문지기 3)

같은 브라우저의 탭들은 번호표 쿠키를 같이 씁니다. 탭 A에 Alpha의 달력을 띄워 둔 채로 탭 B에서 로그아웃하고 Beta로 로그인하면, 쿠키는 Beta의 번호표로 바뀌는데 탭 A의 화면은 여전히 Alpha의 달력입니다. 그 화면에서 "일정 추가"를 누르면 예전에는 Beta의 달력에 저장됐습니다(Codex 검산에서 재현됨).

그래서 화면은 모든 요청에 "나는 몇 번 회원의 화면이다"를 `X-Planner-User` 머리글로 실어 보냅니다([`api.ts` 207~219줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/api.ts#L207-L219)). 문지기 3([`AccountMatchInterceptor.java` 28~43줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/config/AccountMatchInterceptor.java#L28-L43))은 이 번호가 세션의 회원 번호와 다르면 아무것도 하지 않고 409와 `"code":"ACCOUNT_CHANGED"`를 돌려줍니다. 화면은 이 답을 받으면([`api.ts` 284줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/api.ts#L284)) 지금 누구인지 다시 묻고, 그 계정의 화면으로 새로 그립니다. 자세한 순서는 [08번 글](08-concurrency.md)에 있습니다.

머리글이 없는 요청(자동 테스트, curl)은 그대로 통과합니다. 남을 막는 장치가 아니라 우리 화면이 엇갈린 계정에 쓰지 않게 하는 장치입니다. 남의 것을 막는 일은 여전히 문지기 2와 "회원 번호는 세션에서만 꺼낸다"는 규칙이 합니다.

### 번호표를 지키는 설정

[`application.properties` 17~20줄](https://github.com/strawberrysusu/smart-planner/blob/290904193d02a57f25a7b018a78c35d7e6130201/src/main/resources/application.properties#L17-L20)입니다.

- 17줄 `timeout=30m`: 30분 동안 아무 요청이 없으면 서버가 세션을 지웁니다. 로그인이 풀립니다. 종 버튼의 1분 조회처럼 사람이 누르지 않은 요청만 오는 경우는 문지기 2가 따로 30분을 셉니다(아래 "로그인이 풀리는 때").
- 18줄 `http-only=true`: 화면의 자바스크립트가 번호표 쿠키를 읽지 못합니다. 나쁜 스크립트가 끼어들어도 번호표를 훔쳐 가기 어렵게 합니다.
- 20줄 `same-site=lax`: 다른 사이트가 몰래 보내는 POST 같은 요청에는 브라우저가 번호표를 붙이지 않습니다. 다만 다른 사이트의 링크를 눌러서 넘어오는 GET에는 붙습니다. 위에서 "GET에서는 데이터를 바꾸지 않는다"고 한 이유가 이것입니다.

## 로그아웃

메뉴 화면의 로그아웃 버튼([`MenuPage.tsx` 110줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/MenuPage.tsx#L110))을 누르면 [`App.tsx` 236줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L236)의 `logout` 함수가 실행되고, 237줄에서 `POST /api/auth/logout`을 보냅니다. 설문 화면에도 같은 함수를 부르는 로그아웃 버튼이 있습니다(03번 글).

서버에서는 [`AuthController.java` 134줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/auth/AuthController.java#L134)의 `logout`이 135줄에서 `endSession`을 부릅니다. `endSession`(154~159줄)의 157줄 `session.invalidate()`가 서버의 사물함을 없앱니다. 브라우저에 번호표가 남아 있어도 서버에 그 번호의 사물함이 없으므로 더는 쓸 수 없습니다.

화면은 [`App.tsx` 249~254줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L249-L254)에서 `me`를 `null`로 바꾸고 "로그아웃했습니다."와 함께 로그인 화면을 보여 줍니다. 그리고 255줄에서 같은 브라우저의 다른 탭에 "로그인 상태가 바뀌었다"고 알립니다. 다른 탭들도 바로 로그인 화면으로 바뀝니다.

다른 탭에서 이미 다른 계정으로 로그인해 있으면, 이 탭의 로그아웃은 문지기 3에게 409로 막힙니다. 이 탭이 Alpha의 화면을 보여 주는 동안 Beta를 로그아웃시키면 안 되기 때문입니다. 이때 화면은 로그아웃하지 않고 Beta의 화면으로 다시 맞춥니다(239~241줄).

쓰는 도중에 로그인이 풀리는 경우도 있습니다. 30분이 지났거나 다른 탭에서 로그아웃한 경우입니다. 그 상태에서 버튼을 누르면 서버가 401을 돌려주고, [`api.ts` 290~307줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/api.ts#L290-L307)이 이것을 알아챕니다. 바로 로그아웃시키지 않고 "나 누구야"(`/api/auth/me`)를 한 번 더 물어서(`checkLoginAgain`), 정말 아무도 로그인해 있지 않을 때만 [`App.tsx` 156줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L156)에 등록해 둔 함수를 부릅니다. 같은 계정이 그대로 로그인해 있으면(비밀번호를 바꾸는 순간 번호표가 바뀌어 옛 번호표로 간 요청 등, 독립 리뷰 C14) 로그아웃하지 않고 그 요청을 한 번 다시 보냅니다. 화면은 "로그인이 만료되었습니다. 다시 로그인해 주세요."와 함께 로그인 화면으로 바뀝니다. 서버가 끝낸 까닭을 같이 보냈으면(아래) 그 문장을 보여 줍니다.

### 로그인이 풀리는 때 (독립 리뷰 A4·C2·D5)

학원 PC에 로그인해 둔 채 창을 띄워 놓고 집에 갔다고 해 봅시다. 예전에는 이 로그인이 영영 풀리지 않았습니다. 종 버튼이 1분마다 알림을 조회하는데(05번 글), 서버는 그 조회도 "요청"으로 보고 30분을 매번 새로 셌기 때문입니다. 집에서 비밀번호를 바꿔도 바꾼 쪽의 번호표만 새것이 되고, 학원 PC의 로그인은 그대로였습니다. 다음 사람이 그 PC로 내 일정(나만 보기 제목까지)을 보고 지울 수 있었습니다.

지금은 문지기 2(`LoginCheckInterceptor.java`)가 두 가지를 더 봅니다.

| 무엇을 보나 | 코드 | 걸리면 |
|---|---|---|
| 사람이 마지막으로 무언가를 한 뒤 30분이 지났나 | 53줄. 종 버튼의 조회처럼 화면이 `X-Planner-Background` 머리글을 붙여 보낸 요청은 이 시각을 바꾸지 않음(71줄) | 세션을 지우고 401 "30분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요." |
| 세션에 적힌 로그인 판 번호가 DB와 같은가 | 60~66줄. 비밀번호를 바꾸면 DB의 번호가 1 올라감(`User.java`의 `changePasswordHash`) | 세션을 지우고 401 "다른 곳에서 비밀번호가 바뀌어서 로그아웃되었습니다. 새 비밀번호로 다시 로그인해 주세요." |

두 401에는 `"code":"SESSION_ENDED"`가 붙어서, 화면이 그 문장을 로그인 화면에 그대로 보여 줍니다. 비밀번호를 바꾼 그 창은 로그인이 그대로입니다. 바꾸는 동안 "곧 바뀔 번호"를 세션에 적어 두었다가(`SettingsController.java`) 바꾼 뒤 새 번호를 적기 때문입니다. 같은 브라우저의 다른 탭도 같은 번호표를 쓰므로 그대로입니다. 운영 DB에는 `users.session_version` 칸이 비어 있는(NULL) 채로 덧붙여지고, 비어 있으면 0으로 봅니다.

내 PC에서 확인한 것: 브라우저로 로그인해 둔 계정의 비밀번호를 다른 곳(스크립트)에서 바꾼 뒤, 브라우저에서 "다음 달"을 누르니 401과 함께 위의 문장이 뜬 로그인 화면으로 바뀌었습니다. 로그인 유지 시간을 3초로 줄인 자동 테스트(`SessionIdleServerTests`)에서는 종 버튼의 조회만 1초마다 보낸 브라우저는 3~4초 뒤 401을 받았고, 사람이 누른 요청을 1초마다 보낸 브라우저는 6초 내내 그대로였습니다.

## 상태 코드

서버는 답할 때마다 숫자 하나를 같이 보냅니다. 이 기능에서 쓰는 것은 여덟 개입니다.

| 숫자 | 뜻 | 언제 |
|---|---|---|
| 200 | 잘 됨 | 로그인 성공, 내 정보 |
| 201 | 새로 만들었음 | 가입 성공 |
| 204 | 잘 됐고 돌려줄 내용은 없음 | 로그아웃 |
| 400 | 보낸 값이 잘못됨 | 가입 규칙에 걸림, 빈 칸 |
| 401 | 누구인지 모름 | 로그인하지 않음, 이메일이나 비밀번호가 틀림 |
| 403 | 이 요청은 받지 않음 | 약속한 표시(헤더)가 없는 POST |
| 409 | 지금 상태와 맞지 않음 | 이미 가입된 이메일, 다른 탭에서 계정이 바뀜(문지기 3) |
| 429 | 너무 자주 시도함 | 같은 이메일로 15분에 5번, 같은 IP에서 15분에 100번 로그인 시도 |

## 코드에 없는 일은 누가 하나

"이건 어디에 있는 코드예요?"라고 물었을 때 우리 저장소에서 보여 줄 줄이 없는 일들입니다. 누가 대신 하는지 적어 두었습니다.

| 일 | 대신 하는 것 | 우리 코드에 보이는 것 |
|---|---|---|
| 번호표 쿠키를 만들어 답에 붙이고, 다음 요청의 번호표로 세션을 찾기 | 톰캣 (스프링 안의 웹 서버) | [`AuthController.java` 147줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/auth/AuthController.java#L147) `getSession(true)` |
| 번호표를 저장했다가 요청마다 붙이기 | 브라우저 | 없음 |
| 로컬에서 users 표 만들기 | Hibernate | `User.java`, [`application.properties` 7~8줄](https://github.com/strawberrysusu/smart-planner/blob/290904193d02a57f25a7b018a78c35d7e6130201/src/main/resources/application.properties#L7-L8) |
| `findByEmail`, `existsByEmail`, `save`가 실제로 실행하는 SQL | Spring Data JPA와 Hibernate | [`UserRepository.java` 16줄](https://github.com/strawberrysusu/smart-planner/blob/9040c63b0bdc6a412e85339e2529bfb080ceb596/src/main/java/com/planner/user/UserRepository.java#L16), 19줄 (`save`는 `JpaRepository`에 들어 있어서 우리 파일에는 없음) |
| 요청 안의 글자를 `SignupRequest` 상자로, 상자를 다시 글자로 바꾸기 | 스프링 | `AuthController.java`의 `@RequestBody` |
| 문지기를 컨트롤러보다 먼저 부르기 | 스프링 | [`WebConfig.java` 40~56줄](https://github.com/strawberrysusu/smart-planner/blob/44632e4d20252c1ced35e6095f7752eb3c0ed936/src/main/java/com/planner/config/WebConfig.java#L40-L56) |
| 비밀번호를 가는 계산 | BCrypt 라이브러리 | [`AuthService.java` 44줄](https://github.com/strawberrysusu/smart-planner/blob/0f9b709dc4eaf779080cb054b320273c50f069c4/src/main/java/com/planner/auth/AuthService.java#L44), 74줄 |
| `new AuthController(...)`처럼 객체를 만들고 서로 이어 주기 | 스프링 | `@RestController`, `@Service` 같은 표시 |

콘솔에 찍히는 SQL을 보면 Hibernate가 무엇을 실행했는지 확인할 수 있습니다. [`application.properties` 10~11줄](https://github.com/strawberrysusu/smart-planner/blob/290904193d02a57f25a7b018a78c35d7e6130201/src/main/resources/application.properties#L10-L11)이 그 출력을 켜는 설정입니다(운영 서버에서는 끕니다). 값 자리는 `?`로만 찍혀서 비밀번호 해시는 보이지 않습니다.

## DB 비밀번호는 어디에 있나

MySQL에 접속하는 비밀번호는 `application.properties`에 없습니다. `config/secret.properties`라는 파일에만 있고, 이 파일은 `.gitignore`에 적혀 있어서 깃허브에 올라가지 않습니다. [`application.properties` 5줄](https://github.com/strawberrysusu/smart-planner/blob/290904193d02a57f25a7b018a78c35d7e6130201/src/main/resources/application.properties#L5)이 그 파일을 읽어 오라는 설정입니다.

깃허브에 올라가는 것은 견본 파일 `config/secret.properties.example`입니다. 다른 PC에서 서버를 켜려면 이 견본을 `secret.properties`로 복사하고 자기 비밀번호를 적으면 됩니다. 순서는 `README.md`에 있습니다.

서버가 MySQL에 접속할 때 쓰는 계정도 root가 아니라 `planner`라는 전용 계정입니다. 이 계정은 `smart_planner` DB만 만질 수 있습니다.

## 잘 안 될 때

서버를 켤 때 `Access denied for user 'planner'@'localhost' (using password: NO)`가 나오면 `config/secret.properties`를 읽지 못한 것입니다. 파일이 있는지 봅니다.

같은 문장인데 끝이 `(using password: YES)`이면 파일은 읽었는데 MySQL에 `planner` 계정이 없거나 비밀번호가 다른 것입니다. `docs/db/01_create_database.sql`을 실행했는지 봅니다.

화면을 처음 열 때 로그인 상태를 묻다가 실패하면, 까닭에 따라 문장이 다릅니다([`App.tsx` 401줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L401) `startErrorMessage`). 어느 경우든 "다시 시도" 버튼으로 새로고침 없이 다시 물어볼 수 있습니다.

| 화면 문장 | 까닭 |
|---|---|
| "서버에 연결할 수 없습니다. 서버가 켜져 있는지 확인한 뒤 다시 시도해 주세요." | 스프링 서버(8080)가 꺼져 있음 (화면 서버나 nginx 가 502·503·504 를 줌, 또는 요청이 닿지 못함) |
| "서버 안에서 오류가 났습니다. (상태 코드 500) 잠시 뒤 다시 시도해 주세요." | 서버는 켜져 있는데 안에서 오류가 남. 서버 콘솔의 빨간 줄을 봅니다 |
| "로그인 상태를 확인하지 못했습니다. (상태 코드 404) ..." | 주소나 화면 서버의 `/api` 연결 설정이 틀림 |

로그인하지 않은 상태로 화면을 열면 개발자 도구(F12) 콘솔에 `/api/auth/me` 401이 빨갛게 찍힙니다. 고장이 아닙니다. "로그인하지 않았다"는 서버의 정상 답을 브라우저가 빨갛게 보여 주는 것뿐입니다.

`npm run dev`로 켰을 때는 `/api/auth/me`가 두 번 나갑니다. React가 개발할 때만 일부러 두 번 실행해 보는 것이라 이것도 정상입니다.

## 직접 해 보기

두 서버를 켜고 `http://localhost:5173`에서 아래 순서대로 눌러 보면 이 글의 내용을 눈으로 확인할 수 있습니다.

1. "처음이면 회원가입"을 누르고 가입합니다.
2. MySQL Workbench에서 `SELECT * FROM smart_planner.users;`를 실행합니다. `password_hash` 칸에 입력한 비밀번호가 아니라 `$2a$10$`로 시작하는 긴 글자가 들어 있습니다.
3. 로그인합니다.
4. F12를 누르고 Application 탭의 Cookies에서 `JSESSIONID`를 찾습니다. HttpOnly에 체크가 있고 SameSite가 Lax입니다.
5. F5를 누릅니다. 로그인이 유지됩니다.
6. 로그아웃하고 F5를 누릅니다. 로그인 화면이 그대로입니다.

## 배포하면서 바뀐 것 (9단계)

이 글의 설정은 내 PC에서 개발할 때를 기준으로 한 것입니다. 인터넷에 올리기 전에 해야 했던 네 가지는 9단계에서 아래처럼 했습니다. 자세한 것은 [07번 글](07-deploy.md)에 있습니다.

| 해야 했던 일 | 한 곳 |
|---|---|
| 주소를 https로 하고, 번호표 쿠키가 https에서만 오가게 하기 | 서버 앞의 nginx가 https를 받고(`deploy/nginx/smart-planner.conf`), 운영 설정 `application-prod.properties`에서 쿠키에 `Secure`를 켬 |
| 비밀번호를 여러 번 틀리면 잠시 막기 | `auth/LoginAttemptLimiter.java` (같은 이메일 15분에 5번, 같은 IP 15분에 100번) |
| SQL 출력(`show-sql`) 끄기, `ddl-auto` 다시 정하기 | [`application-prod.properties` 2~9줄](https://github.com/strawberrysusu/smart-planner/blob/290904193d02a57f25a7b018a78c35d7e6130201/src/main/resources/application-prod.properties#L2-L9)에서 SQL 출력을 끄고 Flyway 실행 뒤 `ddl-auto=validate`로 표와 열을 확인함 |
| DB 비밀번호를 파일 대신 환경변수로 | 운영 서버의 `planner.env` 파일(서버에만 있음)에서 `SPRING_DATASOURCE_PASSWORD`로 받음 |

</details>
