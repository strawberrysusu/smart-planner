# 09. 추천 룰렛

캘린더에서 **추천** 창을 열고, 음식을 고를 때는 **메뉴** 탭을 선택하세요. 인기 메뉴 10개가 기본으로 사용되고, 그 밖의 내 상황에 맞는 음식은 처음에는 **사용 안 함**으로 들어 있어요. 목록에서 켜고 끌 수 있고 직접 추가한 음식도 후보에 남아요. 이름이 같은 음식은 목록에 한 번만 보이고 원판에서도 한 칸만 차지해요. **할 일**은 음식과 섞이지 않는 별도 목록이에요. 룰렛 칸이 10개를 넘으면 이름을 방사형으로 두 줄까지 보여 주고, 왼쪽 반원은 읽기 방향을 뒤집어 글자가 거꾸로 보이지 않게 해요.

## 돌리는 방법

1. 목록을 고르세요. **판 섞기**를 누르면 저장된 목록은 그대로 두고 원판 위 위치만 바뀌어요. 이전 당첨 표시는 사라지고 각 항목의 당첨 확률은 그대로예요. 항목을 추가하거나 지울 수 있고, 빈 목록은 항목을 하나 이상 넣어야 돌릴 수 있어요.
2. **돌리기**를 누르면 12시 방향의 포인터는 그대로 있고 원판만 3초 동안 시계 방향으로 네 바퀴 반 이상 다섯 바퀴 반 미만 돌아요. 기기에서 **동작 줄이기**를 켜면 회전 없이 바로 결과가 나와요.
3. 원판이 멈추면 포인터가 가리키는 항목의 이름이 원판 위에 표시되고 목록에서도 강조돼요.
4. `Esc` 키를 누르거나 **닫기** 버튼 또는 모달 바깥을 클릭하세요. 창을 닫으면 보고 있던 캘린더로 돌아가요. 캘린더에는 일정이 추가되지 않아요.

## 인기 메뉴 기본 10종

김치찌개, 돈가스, 비빔밥, 짜장면, 떡볶이, 제육볶음, 햄버거, 짬뽕, 김밥, 불고기

[한국갤럽의 2024년 조사](https://www.gallup.co.kr/gallupdb/reportContent.asp?seqNo=1480)와 엠브레인 트렌드모니터의 2024년 직장인 점심식사 조사를 참고해 구성했어요. 나열 순서는 인기 순위가 아니에요.

## 내 메뉴는 어떻게 합쳐지나요?

- **새 회원**은 처음부터 메뉴와 할 일, 두 목록을 받아요. 인기 메뉴만 따로 담는 세 번째 목록은 만들지 않아요.
- **기존 회원**은 데이터베이스(DB)에 저장된 목록을 일괄 변경하지 않아요. 추천 창을 열면 예전 인기 메뉴와 내 음식 목록을 합쳐서 보여 줄 뿐이에요. 직접 넣은 음식은 그대로이고, 전에 지운 기본 항목을 다시 채우지도 않아요.
- **지우기:** 예전 두 음식 목록에 ‘김밥’이 하나씩 있다면 화면에는 하나만 보여요. 통합 메뉴에서 그 ‘김밥’을 직접 지울 때만 내 음식 목록들에 저장된 ‘김밥’이 함께 지워져요. 할 일 목록에 같은 이름이 있어도 그 항목은 남아요.
- **더하기:** 내 음식 목록을 합쳐 항목이 30개 미만일 때만 새 음식을 넣을 수 있어요. 29개일 때 하나를 더할 수 있고, 이미 30개 이상이면 기존 항목은 남지만 더 넣을 수는 없어요. 할 일은 이 개수에 포함하지 않아요.

## 세 가지 일을 나눠서 읽어요

아래 링크에서 파일을 열고 `Ctrl+F`(Mac은 `⌘F`)로 이름을 찾으세요. 자바는 서버에서, `.ts`와 `.tsx` 파일의 화면 코드는 브라우저에서 동작해요.

| 할 일 | 어디를 보나요? | 무엇이 바뀌나요? |
| --- | --- | --- |
| 내 목록 불러오기 | [RecommendPage](../../frontend/src/RecommendPage.tsx)의 `function load` | `GET /api/recommend`로 내 목록을 읽고, 처음이면 `POST /api/recommend/start`로 기본 목록을 준비해요. |
| 메뉴 하나 고르기 | 같은 파일의 `startSpin`과 [roulette.ts](../../frontend/src/roulette.ts)의 `pickIndex` | 후보 중 몇 번째 항목을 보여 줄지 정해요. 서버에 일정을 보내지 않아요. |
| 회전하고 멈추기 | [RouletteWheel](../../frontend/src/RouletteWheel.tsx)과 `landingAngle` | 원판이 현재 위치에서 네 바퀴 반 이상 돌고 선택한 칸이 처음 12시 방향에 올 때 멈춰요. |

`GET`은 정보를 읽고 싶을 때, `POST`는 서버에 새 작업을 요청할 때 사용해요.
[RecommendService](../../src/main/java/com/planner/recommend/RecommendService.java)의 `list`는 목록을 읽고, `start`는 처음 쓸 기본 목록을 준비해요. `ready`는 항목이 남아 있는지가 아니라 기본 목록을 이미 준비했는지를 알려 줘요. 그래서 후보를 전부 지운 뒤 다시 열어도 빈 목록이 그대로 남아요.

### 무작위 선택을 종이에 계산해 봐요

| 목록의 자리 | 0 | 1 | 2 |
| --- | --- | --- | --- |
| 항목 | 김밥 | 우동 | 카레 |
| 예시 항목 번호 `id` | 15 | 21 | 38 |

1. 순서가 있는 목록에서 칸을 찾는 숫자를 **인덱스**라고 불러요. 첫 칸이 0이라서 세 번째 칸이 2예요.
2. 3칸이면 0부터 254까지의 난수를 3으로 나눈 나머지로 칸을 정해요. 255는 다시 뽑아 각 칸에 85개씩 배정해요. 예를 들어 4를 3으로 나눈 나머지는 1이므로 우동이 뽑혀요.
3. `landingAngle`은 우동을 가리킬 회전 각도를 구해요. 세 칸이면 한 칸이 120도예요. 첫 회전에 0도에서 출발해 시계 방향으로 1680도를 돌면, 120도에 있던 우동이 위로 와요. 기기에서 동작 줄이기를 켰다면 바로 결과를 보여 줘요.
4. 다음 회차에도 우동은 1/3 확률로 뽑혀요. 김밥을 지우면 우동과 카레의 확률은 각각 1/2이에요.

### 결과가 이상해 보인다면

- 후보가 0개면 고를 수 없어서 `startSpin`이 멈춰요. 1개면 매번 같은 항목이 나와도 맞아요.
- 통합 메뉴에 이미 있는 이름을 또 추가하면 서버가 409(중복)를 돌려줘요. 예전 인기 메뉴와 내 음식 목록 중 어느 쪽에 들어 있든 같은 음식은 다시 넣을 수 없어요.

### 서버를 켜지 않고도 직접 시험해요

1. [자바 연습 3](../team/practice/answers/Answer3Roulette.java)을 실행해요. 목록 크기와 자리의 관계를 연습하는 버전이라 같은 메뉴가 연달아 나올 수도 있어요.
2. `frontend` 폴더의 터미널에서 `node --test tests/roulette.test.ts`를 실행해요. [시험 파일](../../frontend/tests/roulette.test.ts)에서 1~30칸의 난숫값 전수 검사를 확인하세요.
3. IntelliJ에서는 [RecommendApiTests](../../src/test/java/com/planner/recommend/RecommendApiTests.java)의 `firstUseCopiesTheListsOfMySituationOnce` 옆 ▶를 눌러요. 기본 목록을 두 번 요청해도 중복되지 않는지 확인해요.

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 **개편 전** 개발 기록이에요. 글자만 바뀌던 방식과 오늘 일정 추가는 현재 사용하지 않아요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

아래(휴대폰)·왼쪽(PC) 메뉴에 "추천"이 생겼습니다. 메뉴 칸은 이제 내 캘린더 · 팀 · 추천 · 메뉴 네 개이고, 더 늘리지 않습니다. 앞으로 생기는 면접 연습, 목표 같은 것은 "메뉴" 화면 안에 들어갑니다.

추천 화면에서는 목록(예: "저녁 메뉴", "오늘 할 일")을 하나 고르고 "돌리기"를 누릅니다. 목록 안의 항목 하나가 무작위로 골라져 크게 보입니다. 마음에 들면 "오늘 일정에 넣기"로 바로 내 캘린더의 오늘 일정이 됩니다. 목록의 항목은 화면 아래에서 더하고 지울 수 있습니다.

목록은 03번 글의 기본 라벨처럼 상황마다 다릅니다. 교대 근무는 "근무 전후 식사"(나이트 전 든든한 비빔밥, 퇴근 후 따뜻한 야채죽 ...)와 "쉬는 날 할 일", 대학생은 "오늘 뭐 먹지"와 "공강 시간 할 일", 직장인은 "점심 메뉴"와 "퇴근 후 할 일", 취업 준비 중은 "저녁 메뉴"와 "오늘 할 일"(자기소개서 한 문단 고치기, 채용 공고 세 개 찾아보기 ...)을 받습니다.

파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드를 볼 수 있습니다. 같은 파일도 설명마다 버전이 다를 수 있습니다.

## 파일 지도

서버 쪽 (`src/main/java/com/planner/`)

| 파일 | 하는 일 |
|---|---|
| `recommend/PresetRecommendItem.java` | 상황별 기본 추천 항목 한 줄 (견본) |
| `recommend/PresetRecommendSeeder.java` | 서버가 켜질 때 견본 표가 비어 있으면 채움 |
| `recommend/RecommendCategory.java` | 회원 한 명의 목록 하나 (예: 저녁 메뉴) |
| `recommend/RecommendItem.java` | 회원 한 명의 목록에 든 항목 하나 (예: 김치볶음밥) |
| `recommend/RecommendService.java` | 내 목록 읽기, 처음 한 번 복사하기, 항목 더하기·지우기 |
| `recommend/RecommendController.java` | 추천 화면의 요청을 받는 곳 |
| `recommend/RecommendResponses.java` | 화면과 주고받는 값의 모양 |
| `common/PresetCopy.java` | "이 회원은 기본 목록을 이미 받았다"는 표시 (면접 연습도 같이 씀) |
| `common/RuleException.java` | 규칙에 어긋났을 때 서비스가 던지는 예외 (면접 연습, 목표도 같이 씀) |

화면 쪽 (`frontend/src/`)

| 파일 | 하는 일 |
|---|---|
| `App.tsx` | 메뉴에 "추천" 칸을 더함 |
| `RecommendPage.tsx` | 추천 화면 전부 |
| `roulette.ts` | 무작위로 고르는 계산 (화면과 떨어져 있어서 테스트하기 쉬움) |
| `koreaTime.ts` | 한국 시간으로 오늘 날짜, 다음 정각 |
| `App.css` | "추천 (룰렛)" 구역 |

## 새로 생긴 표

| 표 | 한 줄의 뜻 | 코드 |
|---|---|---|
| `preset_recommend_items` | 상황 하나, 목록 하나의 기본 항목 하나 | `PresetRecommendItem.java` |
| `recommend_categories` | 회원 한 명의 목록 하나 | `RecommendCategory.java` |
| `recommend_items` | 회원 한 명의 항목 하나 | `RecommendItem.java` |
| `preset_copies` | 회원 한 명이 어떤 기본 목록을 이미 받았는지 | `common/PresetCopy.java` |

모두 새 표라서 운영 서버에서도 서버를 켜면 저절로 만들어집니다. 원래 있던 표는 하나도 바꾸지 않았습니다.

`preset_recommend_items`는 모두가 같이 보는 견본이고, `recommend_categories`·`recommend_items`는 회원마다 따로 가진 복사본입니다. 라벨과 같은 까닭입니다. 내가 "마라탕"을 지워도 다른 사람의 목록에서는 지워지지 않아야 하니까요.

## 주소

| 주소 | 하는 일 |
|---|---|
| `GET /api/recommend` | 내 목록 전부 (아직 기본 목록을 받기 전이면 `ready: false`) |
| `POST /api/recommend/start` | 처음 쓰기: 내 상황의 기본 목록을 복사해 줌 (이미 받았으면 그대로) |
| `POST /api/recommend/categories/3/items` | 3번 목록에 항목 더하기 |
| `DELETE /api/recommend/items/12` | 12번 항목 지우기 |

일정은 새 주소를 만들지 않고 04번 글의 `POST /api/schedules`를 그대로 씁니다. 그래서 "오늘 일정에 넣기"로 만든 일정도 제목 50자, 시각 검사, 알림 같은 규칙을 그대로 따릅니다.

## 처음 한 번만 복사하기

라벨은 설문을 마칠 때 복사했습니다(03번 글). 추천 목록은 이번에 새로 생겼기 때문에, 이미 설문을 마친 회원도 받을 수 있게 "추천 화면을 처음 열 때" 복사합니다.

그런데 화면을 여는 요청은 `GET`이고, 우리 규칙은 "GET 에서는 데이터를 바꾸지 않는다"입니다([`config/WebConfig.java` 20줄](https://github.com/strawberrysusu/smart-planner/blob/c359df864855a8c4d85076bba733f16f9cee8ef0/src/main/java/com/planner/config/WebConfig.java#L20)). 그래서 두 번에 나눕니다.

1. [`RecommendPage.tsx` 75줄](https://github.com/strawberrysusu/smart-planner/blob/f83b21f177b98d3c0404b56ec1ad80583e1eeb64/frontend/src/RecommendPage.tsx#L75): `GET /api/recommend`로 내 목록을 받습니다. 서버의 [`RecommendService.java` 53줄](https://github.com/strawberrysusu/smart-planner/blob/f83b21f177b98d3c0404b56ec1ad80583e1eeb64/src/main/java/com/planner/recommend/RecommendService.java#L53) `list`는 읽기만 합니다. 54줄에서 `preset_copies` 표에 "추천 목록을 받았다"는 표시가 있는지 보고 `ready`에 담습니다.
2. `ready`가 `false`면 78줄에서 `POST /api/recommend/start`를 보냅니다.
3. 서버의 [`RecommendService.java` 73줄](https://github.com/strawberrysusu/smart-planner/blob/280d3203bcafca72674cb4024881f7957e2858f6/src/main/java/com/planner/recommend/RecommendService.java#L73) `start`가 74줄에서 회원 줄을 잠그고, 78줄에서 표시가 이미 있으면 아무것도 하지 않고 끝냅니다. 없으면 84줄에서 121줄의 `copyPresets`가 내 상황의 견본을 순서대로 읽어 목록과 항목을 만들고, 마지막에 표시를 남깁니다.
4. 컨트롤러는 복사가 끝난 뒤의 내 목록 전부를 돌려주고, 화면은 그것을 그립니다.

표시를 따로 두는 까닭이 있습니다. "목록에 항목이 하나도 없으면 복사한다"로 하면, 사람이 항목을 일부러 다 지운 뒤 화면을 다시 열 때 기본 항목이 되살아납니다. 표시가 있으면 다 지워도 되살아나지 않습니다. 항목을 다 지워도 목록 자체(예: "저녁 메뉴")는 남아서 다시 더할 수 있습니다.

반대로 견본 표가 비어 있어서 복사할 것이 하나도 없었으면 표시를 남기지 않습니다(84줄). 아래 "견본 항목은 누가 넣나"처럼 견본을 다시 채우려고 표를 비우고 서버를 다시 켜는 사이에 누가 처음 열어도, 견본이 다시 채워진 뒤에 열면 받을 수 있게 하려는 것입니다. 그동안 화면에는 "추천 목록이 아직 준비되지 않았어요."가 보입니다.

탭 두 개를 동시에 열면 `start`가 거의 같은 순간에 두 번 옵니다. 74줄의 회원 줄 잠금 때문에 두 번째는 첫 번째가 끝날 때까지 기다렸다가 78줄에서 표시를 보고 그냥 끝납니다. 진짜 MySQL에서 같은 회원의 `start`를 동시에 6번 보내도 목록 2개, 항목 20개, 표시 1줄만 생겼습니다.

설문을 아직 안 한 회원은 상황을 모르니 400("설문을 먼저 마쳐 주세요.")을 받습니다. 화면에서는 설문을 마쳐야 메뉴가 보이므로 실제로는 생기지 않는 경우입니다.

## 견본 항목은 누가 넣나

`PresetRecommendSeeder.java`가 서버가 켜질 때 한 번 돌고, 25줄에서 표에 줄이 이미 있으면 그냥 끝납니다(`PresetLabelSeeder`와 같은 방식). 32~62줄이 상황마다 목록 두 개씩, 목록마다 항목 10개를 적은 곳입니다. 72줄의 `add`가 순서 번호를 이어서 매깁니다.

목록을 고친 뒤 반영하려면 Workbench 에서 `preset_recommend_items` 표를 비우고 서버를 다시 켭니다. 이미 추천 화면을 연 회원은 그때 복사한 자기 목록을 그대로 씁니다.

설정에서 상황을 바꿔도 이미 받은 추천 목록은 그대로입니다(라벨과 달리 "새 상황의 목록 더하기"는 아직 없습니다). 필요하면 화면에서 항목을 직접 더하고 지웁니다.

## 따라가 보기: 돌리기

1. 목록 고르기([`RecommendPage.tsx` 251줄](https://github.com/strawberrysusu/smart-planner/blob/f83b21f177b98d3c0404b56ec1ad80583e1eeb64/frontend/src/RecommendPage.tsx#L251))에서 목록을 고르고 "돌리기"(285줄)를 누르면 136줄의 `startSpin`이 돕니다.
2. 141줄: [`roulette.ts` 25줄](https://github.com/strawberrysusu/smart-planner/blob/f83b21f177b98d3c0404b56ec1ad80583e1eeb64/frontend/src/roulette.ts#L25)의 `pickItem`으로 결과를 먼저 정합니다(안에서 6줄의 `pickIndex`가 번호를 고릅니다). 서버에 묻지 않고 화면이 고릅니다. 방금 나온 것은 빼고 고르게 해서, 같은 것이 두 번 연달아 나와 "안 돌아간 것 같은" 일이 없게 했습니다. 고를 것이 하나뿐이면 언제나 그 하나입니다.

   "방금 나온 것"은 목록 안의 자리(몇 번째)가 아니라 항목 번호(`id`)로 기억합니다(142줄 `lastPickedId`). 예전에는 자리로 기억해서, 4번째의 "마라탕"이 나온 뒤 맨 앞 항목을 지우면 마라탕이 3번째로 당겨지고 엉뚱한 4번째 항목을 빼고 고르는 바람에 마라탕이 또 나올 수 있었습니다(Codex 3차 검토, 브라우저에서 재현). 다른 탭에서 앞쪽 항목을 지워 목록을 다시 받아 와도 마찬가지로 번호로 찾아서 뺍니다.
3. 157줄: 결과를 정한 다음 "도는 동안 잠깐씩 보여 줄 글자" 12개를 만듭니다([`roulette.ts` 32줄](https://github.com/strawberrysusu/smart-planner/blob/f83b21f177b98d3c0404b56ec1ad80583e1eeb64/frontend/src/roulette.ts#L32) `spinFrames`, 마지막 글자가 결과).
4. 100줄의 `useEffect`가 70밀리초마다 글자를 하나씩 바꿔 보여 주다가 마지막 글자에서 멈춥니다(0.84초쯤). 글자가 바뀔 때마다 [`App.css` 1096줄](https://github.com/strawberrysusu/smart-planner/blob/f83b21f177b98d3c0404b56ec1ad80583e1eeb64/frontend/src/App.css#L1096)의 움직임(위에서 살짝 내려옴)이, 멈출 때 1101줄의 움직임(커졌다가 제자리)이 한 번씩 돕니다.
5. 도는 동안 다른 메뉴로 가면 이 화면이 사라지면서 116줄이 타이머를 멈춥니다. 다시 와 보면 처음 상태입니다.

움직임을 싫어하거나 어지러움을 느끼는 사람은 운영체제에서 "동작 줄이기"를 켜 둡니다. 그런 사람에게는 151줄에서 돌지 않고 바로 결과를 보여 주고, CSS 쪽([`App.css` 1131줄](https://github.com/strawberrysusu/smart-planner/blob/f83b21f177b98d3c0404b56ec1ad80583e1eeb64/frontend/src/App.css#L1131))에서도 움직임을 끕니다.

화면 읽기 프로그램(시각 장애인이 쓰는 프로그램)이 도는 동안의 글자 12개를 다 읽으면 시끄럽습니다. 그래서 룰렛 창은 도는 동안 읽지 않게 하고(268줄 `aria-hidden`), 멈춘 결과만 279줄의 숨은 안내로 한 번 읽게 했습니다.

## 따라가 보기: 오늘 일정에 넣기

결과가 나오면 아래에 "오늘 일정에 넣기" 칸이 생깁니다(293줄).

1. 시작·끝 시각의 처음 값은 다음 정각부터 한 시간입니다(145줄, [`koreaTime.ts` 36줄](https://github.com/strawberrysusu/smart-planner/blob/f83b21f177b98d3c0404b56ec1ad80583e1eeb64/frontend/src/koreaTime.ts#L36) `nextHourRange`). 오후 2시 20분이면 15:00 ~ 16:00 입니다. 밤 11시가 넘으면 다음 정각이 내일이라서, 오늘 23:00 ~ 00:00(다음 날 0시에 끝남)으로 둡니다. 시각은 마음대로 바꿀 수 있고 끝은 비워도 됩니다.
2. 누르면 161줄의 `addToToday`가 179줄에서 `POST /api/schedules`로 보냅니다. 제목은 고른 글자 그대로, 날짜는 누른 순간의 한국 날짜(171줄)입니다. "나만 보기"도 내 캘린더의 일정 추가처럼 고를 수 있습니다.
3. 성공하면 "12월 9일 수요일 15:00 ~ 16:00에 "고구마와 우유" 일정을 넣었어요."처럼 실제로 저장된 날짜와 시간을 보여 줍니다. 서버가 거절하면(예: 시작과 끝이 같음) 그 문장을 보여 줍니다.

"오늘"을 한국 시간으로 계산하는 까닭: 서버는 알림 시각 등을 언제나 한국 시간으로 다룹니다(`config/TimeConfig.java`). 화면이 컴퓨터의 시간대를 쓰면 외국에 있는 컴퓨터로 열었을 때 "오늘"이 서버와 하루 어긋날 수 있습니다. `koreaTime.ts`는 한국에 서머타임이 없다는 점을 써서 "세계 표준시 + 9시간"으로 계산합니다.

## 항목 더하기와 지우기

화면 아래쪽의 목록에서 "지우기"(228줄 `removeItem`)를 누르거나 새 항목을 적고 "더하기"(216줄 `addItem`)를 누릅니다. 둘 다 191줄의 `change`를 거치고, 서버는 성공하면 바뀐 뒤의 내 목록 전부를 돌려줍니다. 화면은 그 목록으로 다시 그립니다.

| 규칙 | 어디서 |
|---|---|
| 항목 이름 1~30자 (사람이 보는 글자로 셈, 이모지도 한 글자) | [`RecommendController.java` 94줄](https://github.com/strawberrysusu/smart-planner/blob/c359df864855a8c4d85076bba733f16f9cee8ef0/src/main/java/com/planner/recommend/RecommendController.java#L94), 숫자는 [`RecommendItem.java` 26줄](https://github.com/strawberrysusu/smart-planner/blob/c359df864855a8c4d85076bba733f16f9cee8ef0/src/main/java/com/planner/recommend/RecommendItem.java#L26) |
| 글자나 숫자가 하나 이상 ("!!!"나 빈칸처럼 보이는 글자만으로는 안 됨) | [`RecommendController.java` 97줄](https://github.com/strawberrysusu/smart-planner/blob/c359df864855a8c4d85076bba733f16f9cee8ef0/src/main/java/com/planner/recommend/RecommendController.java#L97) |
| 앞뒤 빈칸은 뗌 (전각 빈칸 포함) | [`RecommendController.java` 92줄](https://github.com/strawberrysusu/smart-planner/blob/c359df864855a8c4d85076bba733f16f9cee8ef0/src/main/java/com/planner/recommend/RecommendController.java#L92) `strip()` |
| 한 목록에 30개까지 | [`RecommendService.java` 97줄](https://github.com/strawberrysusu/smart-planner/blob/280d3203bcafca72674cb4024881f7957e2858f6/src/main/java/com/planner/recommend/RecommendService.java#L97), 숫자는 [`RecommendItem.java` 23줄](https://github.com/strawberrysusu/smart-planner/blob/280d3203bcafca72674cb4024881f7957e2858f6/src/main/java/com/planner/recommend/RecommendItem.java#L23) |
| 한 목록 안에서 같은 이름 금지 (대소문자 무시, 다른 목록에는 같은 이름 가능) | [`RecommendService.java` 103줄](https://github.com/strawberrysusu/smart-planner/blob/280d3203bcafca72674cb4024881f7957e2858f6/src/main/java/com/planner/recommend/RecommendService.java#L103), DB 약속은 [`RecommendItem.java` 18줄](https://github.com/strawberrysusu/smart-planner/blob/280d3203bcafca72674cb4024881f7957e2858f6/src/main/java/com/planner/recommend/RecommendItem.java#L18) |
| 남의 목록·항목 번호는 없는 것처럼 404 | [`RecommendService.java` 94줄](https://github.com/strawberrysusu/smart-planner/blob/280d3203bcafca72674cb4024881f7957e2858f6/src/main/java/com/planner/recommend/RecommendService.java#L94)(목록), 114줄(항목)의 `findByIdAndUserId` |

더하기·지우기·처음 쓰기는 전부 회원 줄을 먼저 잠급니다(`RecommendService.java` 74, 93, 113줄). 라벨 관리(06번 글)와 같은 방법이라서, 버튼을 빠르게 여러 번 누르거나 탭 두 개에서 동시에 보내도 "30개까지"와 "같은 이름 금지"를 둘 다 통과해 버리는 일이 없습니다. 만약을 위해 DB에도 "한 목록 안에 같은 이름은 하나만"이라는 약속을 걸어 두었고, 여기에 걸리면 컨트롤러 67줄에서 잡아 "이미 같은 항목이 있습니다."로 답합니다.

진짜 MySQL에서 확인한 숫자: 항목이 25개인 목록에 서로 다른 이름 12개를 동시에 보내면 5개만 201이고 7개는 409라서 정확히 30개에서 멈췄습니다. 같은 이름을 동시에 5번 보내면 하나만 들어갔습니다.

## 버튼 잠그기와 늦은 답

08번 글의 규칙을 그대로 따릅니다.

- 서버에 보내는 동안(`busy`)과 룰렛이 도는 동안에는 목록 고르기, 돌리기, 지우기, 더하기, 입력 칸이 모두 잠깁니다(122줄 `locked`). 답이 오기 전에 화면이 바뀌어 엇갈리는 일이 없습니다.
- 목록을 받아 오거나 바꾸는 요청마다 번호를 하나씩 매기고(73줄, 192줄), 답이 왔을 때 그 뒤에 보낸 요청이 있으면 늦은 답은 버립니다(80줄, 198줄).
- 다른 탭에서 이미 지운 항목을 지우면 404("추천 항목을 찾을 수 없습니다."), 다른 탭에서 먼저 더한 이름을 더하면 409("이미 같은 항목이 있습니다.")가 옵니다. 화면은 그 문장을 보여 주면서 내 목록을 다시 받아 옵니다(210줄).
- 답을 기다리는 사이 다른 메뉴로 가면 이 화면이 사라지므로 늦은 답은 아무 데도 그려지지 않습니다. "오늘 일정에 넣기"를 누르고 바로 떠나도 서버에는 저장되고, 내 캘린더를 다시 열면 보입니다.

## 휴대폰과 PC

메뉴 칸이 4개가 되어서 [`App.css` 238줄](https://github.com/strawberrysusu/smart-planner/blob/bcaf047bec58e1073b4dfe88723f0d306b49a74f/frontend/src/App.css#L238)의 아래 메뉴를 네 칸으로 나눴습니다. 375px 폭(작은 휴대폰)에서도 가로로 넘치는 곳이 없는 것을 확인했습니다. PC에서는 추천 화면이 너무 넓어지지 않게 720px 까지만 씁니다.

## 자동 테스트

| 테스트 | 확인하는 것 |
|---|---|
| `RecommendApiTests` (서버, 11개) | 상황마다 목록 2개·항목 20개가 규칙에 맞게 들어 있음, 시더를 다시 돌려도 늘지 않음, 처음 쓰기는 한 번만 복사(다시 불러도 그대로, 다 지워도 되살아나지 않음), 견본이 비어 있을 때 처음 열면 표시를 남기지 않고 채운 뒤 다시 열면 받음, 설문 전에는 400, 더하기·지우기, 이미 지운 것을 또 지우면 404, 잘못된 이름(빈칸, 31자, 기호만, 채움 문자) 400과 이모지 30자는 됨, 같은 이름 409, 30개 제한 409, 남의 목록·항목 404, 동시에 처음 쓰기 4번·서로 다른 이름 4개·같은 이름 2개, 로그인·헤더 |
| `roulette.test.ts` (화면) | 고를 것이 0개·1개일 때, 범위, 방금 나온 것 빼기, 4000번 골라도 고르게 나옴, 도는 글자의 길이와 마지막, 자리로 기억하던 예전 방식의 버그 재현, 항목 번호로 기억하면 앞·뒤 항목을 지우거나 더하거나 순서가 바뀌어도 방금 나온 것이 연달아 나오지 않음 |
| `koreaTime.test.ts` (화면) | 세계 표준시 15시는 한국 다음 날 0시, 다음 정각(밤 11시 넘으면 23시), 두 날짜 사이 날 수 |

잠금을 일부러 빼고 테스트를 돌려 보면 동시 요청 테스트가 실패합니다(처음 쓰기에서 같은 목록이 두 번 만들어지려다 DB 약속에 걸림, 더하기에서 32개가 됨). 테스트가 그 문제를 실제로 잡아낸다는 뜻입니다.

## 직접 해 보기

1. 메뉴의 "추천"을 누르면 내 상황의 목록이 보입니다. 다른 상황으로 가입한 계정으로 열면 다른 목록이 보입니다.
2. "돌리기"를 누르면 글자가 잠깐 바뀌다가 하나에서 멈춥니다. "다시 돌리기"를 누르면 방금 것과 다른 것이 나옵니다.
3. "오늘 일정에 넣기"를 누른 뒤 내 캘린더로 가면 오늘 날짜에 그 일정이 있습니다.
4. 아래 목록에서 항목을 더하고 지워 봅니다. 같은 이름을 두 번 넣으면 "이미 같은 항목이 있습니다."가 보입니다.
5. 같은 창에 탭 두 개를 열고, 탭 A에서 항목을 지운 뒤 탭 B에서 같은 항목을 지우면 "추천 항목을 찾을 수 없습니다."가 보이면서 탭 B의 목록이 새로 맞춰집니다.

## 아직 없는 것

목록 자체를 새로 만들거나 이름을 바꾸는 기능, 항목 순서 바꾸기, 상황을 바꿀 때 새 상황의 목록을 더하는 기능은 없습니다. 써 보고 필요하면 라벨 관리와 같은 방법으로 붙이면 됩니다.

</details>
