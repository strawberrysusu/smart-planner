# 03. 설문과 상황별 기본 라벨

## 대학생을 선택하면 ‘수업’ 라벨은 누가 만들까요?

첫 로그인에서 ‘대학생’과 ‘혼자 쓰기’를 골라 보세요. 이때 본 ‘수업’은 누구나 미리 볼 수 있는 **견본**이에요. ‘시작하기’를 눌러 설문을 끝낸 뒤에는 내가 이름과 색을 바꿀 수 있는 **내 라벨**이 따로 생겨요.

### 목록을 읽을 때와 저장할 때를 나눠요

| 화면에서 일어나는 일 | 실제 파일에서 찾을 이름 | 거기서 읽을 것 |
| --- | --- | --- |
| 설문이 처음 열려요 | [SurveyForm.tsx](../../frontend/src/SurveyForm.tsx)의 `load` | `GET /api/survey/options`로 선택지를 받아요. GET은 값을 읽고 싶을 때 쓰는 요청이에요. |
| 대학생과 수업이 표시돼요 | [SurveyService.java](../../src/main/java/com/planner/survey/SurveyService.java)의 `situationOptions` | 상황을 하나씩 꺼내 그 상황의 견본 라벨을 순서대로 담아요. |
| 시작하기를 눌러요 | [SurveyController.java](../../src/main/java/com/planner/survey/SurveyController.java)의 `submit` | `POST /api/survey`로 온 상황과 사용 방식이 허용된 값인지 확인해요. |
| 두 선택을 저장해요 | `SurveyService.complete` | 회원이 답한 상황과 방식을 기록하고, 라벨이 아직 없다면 견본마다 새 `Label`을 만들어요. |
| 달력이 나와요 | [App.tsx](../../frontend/src/App.tsx)의 `changeMe` | 응답으로 받은 회원 정보에서 두 항목이 채워졌으니 설문을 다시 그리지 않아도 돼요. |

### 화면에는 한글이 보이는데 자바에는 왜 영어가 쓰여 있죠?

[Situation.java](../../src/main/java/com/planner/user/Situation.java)의 `STUDENT("대학생")`을 찾아요. `enum`은 미리 정한 값 가운데 하나만 고르는 타입이에요. 사용자는 ‘대학생’을 보고 선택하고, 화면은 `STUDENT`라는 코드를 보내요.

```json
{ "situation": "STUDENT", "useType": "SOLO" }
```

[PresetLabelSeeder.java](../../src/main/java/com/planner/label/PresetLabelSeeder.java)에서 `"STUDENT", "수업"`을 검색해요. ‘수업’의 색은 `blue`, 순서는 1이에요. 설문을 마치면 이 값들이 내 회원 번호와 함께 새 라벨에 들어가요. 내 ‘수업’을 ‘오전 수업’으로 바꿔도 다음에 가입할 다른 사람의 ‘수업’은 바뀌지 않아요.

### 같은 사람이 탭 두 개에서 동시에 제출하면요?

`complete`에는 `@Transactional`이 붙어 있어요. 회원 정보를 고치는 일과 라벨 복사를 한 단위로 묶어요. 처리 중 저장 오류로 예외가 발생하면 앞에서 바꾼 것까지 되돌릴 수 있어요. 같은 회원의 요청 순서까지 지키기 위해 `findByIdForUpdate`로 그 회원 줄을 먼저 잠가요.

1. 첫 번째 요청이 선택한 값과 라벨을 저장해요.
2. 기다리던 두 번째 요청은 이미 설문 값이 있는 것을 보고 `null`을 반환해요. 컨트롤러가 `409`를 돌려줘요.
3. 화면은 `onAlreadyDone`으로 현재 회원을 다시 확인해요. 늦게 도착한 두 번째 선택으로 첫 번째 답을 덮지 않아요.

두 선택 중 하나를 빼먹으면 화면에서 멈춰요. ‘팀과 같이 쓰기’를 선택한 것만으로 팀 가입까지 되지는 않아요. 팀 만들기와 초대 코드 입력은 [다음 수업](04-calendar-team.md)에서 확인해요.

**혼자 해 보기**. [SurveyApiTests.java](../../src/test/java/com/planner/survey/SurveyApiTests.java)의 `submittingTwiceIsRefusedAndKeepsTheFirstAnswer`에서 첫 요청과 두 번째 요청의 값을 비교해요. 두 번째 답을 거절한 뒤 어떤 값이 남아야 맞는지 말해 보세요.

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

처음 로그인하면 설문이 한 번 나옵니다. "지금 어떤 상황이에요?"(교대 근무, 대학생, 직장인, 취업 준비 중)와 "어떻게 쓸 거예요?"(혼자, 팀)를 고르면, 고른 상황에 맞는 라벨이 내 달력에 준비됩니다. 교대 근무를 고른 사람은 데이·이브닝·나이트·오프·휴가·교육을, 대학생은 수업·과제·시험·알바·휴일을 받습니다. "사용자마다 다르게 보인다"는 우리 기획이 처음으로 코드가 된 부분입니다.

요청이 화면에서 서버로 가는 길(01번 글)과 로그인한 사람을 알아보는 방법(02번 글)은 앞의 글과 같습니다. 여기서는 새로 생긴 것만 설명합니다.

파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드를 볼 수 있습니다. 같은 파일도 설명마다 버전이 다를 수 있습니다.

## 상황별 차이를 어디에 두었나

상황마다 라벨이 다르다는 것을 코드로 만드는 방법은 두 가지가 있습니다.

하나는 코드에 if를 쓰는 것입니다. "교대 근무면 데이·이브닝…, 대학생이면 수업·과제…". 상황이 하나 늘 때마다 코드를 고쳐야 하고, 라벨 이름 하나를 바꾸려 해도 코드를 고쳐야 합니다.

다른 하나는 표에 적어 두고 읽는 것입니다. 우리는 이쪽을 골랐습니다. DB에 `preset_labels`라는 표가 있고, 한 줄에 "어느 상황의, 어떤 이름의, 무슨 색 라벨"이 적혀 있습니다.

| situation | name | color | sort_order |
|---|---|---|---|
| SHIFT_WORKER | 데이 | blue | 1 |
| SHIFT_WORKER | 이브닝 | purple | 2 |
| STUDENT | 수업 | blue | 1 |
| STUDENT | 과제 | purple | 2 |
| … | … | … | … |

코드는 "내 상황의 줄들을 읽어라" 한 가지만 합니다. 상황이 몇 개든 코드는 그대로입니다.

## 새로 생긴 표

| 표 | 한 줄의 뜻 | 코드 |
|---|---|---|
| `preset_labels` | 상황 하나의 기본 라벨 하나 | `label/PresetLabel.java` |
| `labels` | 회원 한 명이 가진 라벨 하나 | `label/Label.java` |

그리고 `users` 표에 열이 두 개 늘었습니다([`user/User.java` 40줄](https://github.com/strawberrysusu/smart-planner/blob/e5875d21837b6389472a6e17e415abd26570422b/src/main/java/com/planner/user/User.java#L40), 44줄).

| 열 | 뜻 | 비어 있으면 |
|---|---|---|
| `situation` | 고른 상황 (예: `SHIFT_WORKER`) | 아직 설문을 안 한 회원 |
| `use_type` | `SOLO` 또는 `TEAM` | 아직 설문을 안 한 회원 |

`preset_labels`는 모든 사람이 같이 보는 견본이고, `labels`는 회원마다 따로 가진 복사본입니다. 견본을 바로 쓰지 않고 복사하는 이유는, 나중에 설정 화면에서 "내 라벨 이름 바꾸기"나 "라벨 하나 더 만들기"를 하더라도 다른 사람의 라벨이 같이 바뀌지 않게 하려는 것입니다.

## 견본 라벨은 누가 넣나

`preset_labels` 표를 처음 채우는 것은 `label/PresetLabelSeeder.java`입니다.

- 13줄 `implements ApplicationRunner`는 "서버가 다 켜진 뒤에 이 클래스의 `run`을 한 번 실행해 달라"는 표시입니다.
- 23줄에서 표에 줄이 이미 있으면 아무것도 하지 않고 끝냅니다.
- 27줄부터 상황마다 라벨을 넣습니다. 29줄의 `new PresetLabel("SHIFT_WORKER", "데이", "blue", 1)`이 위 표의 첫 줄입니다.

표가 비어 있을 때만 넣기 때문에, 이 목록을 고친 뒤 반영하려면 Workbench에서 `preset_labels` 표를 비우고 서버를 다시 켜야 합니다.

상황의 목록 자체(교대 근무, 대학생, 직장인, 취업 준비 중)는 [`user/Situation.java` 8~11줄](https://github.com/strawberrysusu/smart-planner/blob/e5875d21837b6389472a6e17e415abd26570422b/src/main/java/com/planner/user/Situation.java#L8-L11)에 있습니다. DB에는 `SHIFT_WORKER` 같은 영어 이름이 저장되고, 화면에는 옆에 적힌 한국어 이름이 보입니다.

## 설문: 버튼에서 DB까지

1. [`App.tsx` 325줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L325): 로그인한 회원의 `situation`이나 `useType`이 비어 있으면, 달력 대신 327줄의 설문 화면(`SurveyForm`)을 보여 줍니다. 로그인할 때 받은 회원 정보(02번 글의 `/api/auth/me`)에 이 두 값이 같이 들어 있습니다.
2. [`SurveyForm.tsx` 28줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/frontend/src/SurveyForm.tsx#L28)의 `useEffect`가 화면이 뜰 때 31줄에서 `GET /api/survey/options`를 부릅니다. 상황 목록과 상황마다의 기본 라벨을 받아 옵니다.
3. 서버에서는 [`survey/SurveyController.java` 32줄](https://github.com/strawberrysusu/smart-planner/blob/e5875d21837b6389472a6e17e415abd26570422b/src/main/java/com/planner/survey/SurveyController.java#L32)이 이 요청을 받고, [`survey/SurveyService.java` 34줄](https://github.com/strawberrysusu/smart-planner/blob/e5875d21837b6389472a6e17e415abd26570422b/src/main/java/com/planner/survey/SurveyService.java#L34)의 `situationOptions`가 답을 만듭니다. 36줄에서 상황을 하나씩 돌며, 38줄에서 그 상황의 기본 라벨을 `preset_labels` 표에서 읽어 담습니다.
4. 화면은 받은 목록으로 고르기 칸을 그립니다([`SurveyForm.tsx` 84줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/SurveyForm.tsx#L84)의 라디오 버튼). 상황마다 기본 라벨을 색깔 있는 작은 이름표로 보여 주는데, 색 이름(`blue`)을 실제 색으로 바꾸는 것은 94줄의 `colorOf`이고, 그 색표는 [`labelColors.ts` 3줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/labelColors.ts#L3)에 있습니다.
5. "시작하기"를 누르면 [`SurveyForm.tsx` 47줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/SurveyForm.tsx#L47)의 `submit`이 56줄에서 `POST /api/survey`로 고른 두 값을 보냅니다. 예: `{"situation":"SHIFT_WORKER","useType":"TEAM"}`. 보내는 동안에는 고르기 칸이 잠깁니다. 예전에는 "혼자"를 보낸 뒤 답이 오기 전에 "팀"을 누를 수 있어서, 저장은 혼자인데 화면은 팀으로 보였습니다(Codex 3차 5번).
6. 서버의 [`SurveyController.java` 38줄](https://github.com/strawberrysusu/smart-planner/blob/e5875d21837b6389472a6e17e415abd26570422b/src/main/java/com/planner/survey/SurveyController.java#L38)이 받습니다. 41~42줄에서 보낸 글자가 목록에 있는 값인지 확인합니다. `Situation.find`([`Situation.java` 24줄](https://github.com/strawberrysusu/smart-planner/blob/e5875d21837b6389472a6e17e415abd26570422b/src/main/java/com/planner/user/Situation.java#L24))는 목록에 없는 글자면 `null`을 돌려주고, 그러면 44줄에서 400과 "상황과 쓰는 방식을 골라 주세요."로 답합니다.
7. 48줄에서 회원 번호를 세션에서 꺼냅니다(02번 글과 같은 방법). 화면이 보낸 번호는 쓰지 않습니다.
8. 49줄에서 `surveyService.complete`를 부릅니다.
9. [`SurveyService.java` 53줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/src/main/java/com/planner/survey/SurveyService.java#L53)의 `complete`가 59줄에서 회원에게 설문 결과를 적고([`User.java` 105줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/src/main/java/com/planner/user/User.java#L105) `completeSurvey`), 62줄에서 이 회원에게 아직 라벨이 하나도 없으면 63~64줄에서 내 상황의 기본 라벨을 한 줄씩 읽어 `labels` 표에 복사합니다.
10. [`SurveyController.java` 55줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/survey/SurveyController.java#L55)이 바뀐 회원 정보를 돌려주고, 화면은 [`SurveyForm.tsx` 60줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/SurveyForm.tsx#L60)의 `onDone`으로 그 정보를 `App.tsx`에 넘깁니다. 이제 `situation`이 비어 있지 않으므로 설문 대신 달력이 보입니다. 팀으로 쓰겠다고 골랐으면 [`App.tsx` 332줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L332)에서 팀 화면부터 보여 줍니다.

교대 근무를 고른 3번 회원이 설문을 마쳤을 때 `labels` 표에는 이렇게 들어갑니다.

| id | user_id | name | color | sort_order |
|---|---|---|---|---|
| 1 | 3 | 데이 | blue | 1 |
| 2 | 3 | 이브닝 | purple | 2 |
| 3 | 3 | 나이트 | green | 3 |
| 4 | 3 | 오프 | orange | 4 |
| 5 | 3 | 휴가 | teal | 5 |
| 6 | 3 | 교육 | yellow | 6 |

## @Transactional

[`SurveyService.java` 52줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/src/main/java/com/planner/survey/SurveyService.java#L52)의 `@Transactional`은 "이 메서드 안의 저장은 전부 되거나, 전부 안 된다"는 표시입니다. 설문 결과를 적은 다음 라벨 6개를 복사하다가 4번째에서 문제가 생기면, 앞에서 저장한 설문 결과와 라벨 3개도 모두 취소됩니다. 그래서 "설문은 했는데 라벨이 반만 있는 회원" 같은 어중간한 상태가 생기지 않습니다. 이 취소를 해 주는 코드는 우리 저장소에 없고, 스프링이 이 표시를 보고 대신 합니다.

## 설문을 두 번 보내면

설문은 처음 한 번만 받습니다. [`SurveyService.java` 56줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/src/main/java/com/planner/survey/SurveyService.java#L56)에서 이미 상황과 쓰는 방식이 적혀 있는 회원이면 아무것도 바꾸지 않고, [`SurveyController.java` 50줄](https://github.com/strawberrysusu/smart-planner/blob/d3543ed7e369c25a4b8deecc9eb394253976ed25/src/main/java/com/planner/survey/SurveyController.java#L50)에서 409("이미 설문을 마쳤어요. 상황과 쓰는 방식은 메뉴 > 설정에서 바꿀 수 있어요.")로 답합니다. 상황을 바꾸는 것은 설정 화면이 맡습니다(06번 글).

예전에는 다시 보낸 설문도 받아서 상황과 쓰는 방식을 새 값으로 덮어썼습니다. 새 계정으로 탭 두 개에 설문을 띄워 두고 1번 탭에서 직장인으로 마친 뒤 2번 탭에서 대학생으로 보내면, 라벨은 직장인 것인데 상황은 대학생인 어긋난 계정이 됐습니다(독립 리뷰 C5). 2번 탭으로 돌아와도 App이 "회원 번호가 같으니 그대로"라고 보고 설문 화면을 계속 보여 줬기 때문입니다. 지금은 두 가지가 바뀌었습니다.

- 2번 탭에서 보내면 409를 받고, [`SurveyForm.tsx` 64줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/SurveyForm.tsx#L64)에서 App에 알립니다. App은 지금 회원 정보를 다시 받아 와서([`App.tsx` 334줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L334)) 설문 대신 달력을 보여 줍니다.
- App은 탭에 돌아왔을 때 받은 회원 정보가 같은 회원의 것이어도, 내용이 바뀌었으면 새 정보로 바꿉니다([`App.tsx` 131줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/App.tsx#L131)). 그래서 2번 탭은 보내기 전에, 탭을 고르는 순간 설문 화면이 닫힙니다. 다른 탭에서 닉네임을 바꿨을 때 메뉴의 "내 정보"에 예전 닉네임이 남던 것도 같이 고쳐졌습니다.

그런데 탭 두 개에서 거의 같은 순간에 "시작하기"를 누르면 어떻게 될까요. 두 요청이 동시에 65줄에 와서 둘 다 "아직 설문 전"이라고 보고, 둘 다 라벨을 복사해서 데이가 두 개씩 생길 수 있습니다. 이것을 막는 것이 [`SurveyService.java` 55줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/survey/SurveyService.java#L55)의 `findByIdForUpdate`입니다([`UserRepository.java` 23~25줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/user/UserRepository.java#L23-L25)). 회원 줄을 읽으면서 그 줄에 자물쇠를 겁니다. 두 번째 요청은 첫 번째 요청이 끝나 자물쇠가 풀릴 때까지 기다렸다가 읽기 때문에, 그때는 설문이 이미 끝난 것을 보고 409로 돌려보냅니다. 내 PC의 MySQL로 같은 회원의 설문을 동시에 4번 보내 보면(세 번 되풀이) 매번 200이 한 번, 409가 세 번이고 라벨은 5개(대학생)만 생겼습니다. 콘솔의 SQL을 보면 이 읽기에만 `for update`가 붙어 있습니다.

## 설문 화면에서 로그아웃

설문 화면 맨 아래에 "로그아웃" 버튼이 있습니다([`SurveyForm.tsx` 155줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/SurveyForm.tsx#L155), App의 `logout`을 그대로 씁니다). 예전에는 로그아웃 버튼이 설문을 마친 뒤에 보이는 메뉴 화면에만 있었습니다. 여럿이 쓰는 PC에서 잘못된 계정으로 로그인해 설문 화면에 오면, 빠져나가는 방법이 설문을 마치거나(그 계정에 상황과 라벨이 들어감) 쿠키를 지우거나 30분을 기다리는 것뿐이었고, 그사이 PC 앞의 누구나 그 계정을 쓸 수 있었습니다(독립 리뷰 A7).

## 직접 해 보기

1. 새로 가입하고 로그인하면 설문이 보입니다.
2. 아무것도 고르지 않고 "시작하기"를 누르면 "상황과 쓰는 방식을 골라 주세요."가 보입니다.
3. 교대 근무와 혼자 쓰기를 고르고 시작하면 달력 위에 데이·이브닝·나이트… 라벨이 보입니다.
4. Workbench에서 `SELECT * FROM smart_planner.labels;`를 실행하면 내 회원 번호로 라벨 6줄이 들어 있습니다.
5. 다른 이메일로 가입해 대학생을 고르면 수업·과제·시험·알바·휴일이 보입니다. 같은 코드인데 사람마다 다르게 보입니다.

</details>
