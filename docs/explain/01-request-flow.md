# 01. 버튼을 누르면 서버 답이 화면에 뜨기까지

## ‘일정 추가’를 눌렀는데 누가 저장할까요?

브라우저에서 **새 일정**을 열고 제목에 공백만 넣어 보세요. 다른 칸은 그대로 두고 ‘치과 예약’으로 바꿔 보세요. 버튼이 눌릴 수 있게 바뀌었다면 화면에서 하는 첫 검사를 발견한 거예요. 여기까지는 서버에 새 일정을 만들어 달라고 요청하지 않았어요.

프론트엔드는 입력과 결과를 보여 주는 쪽이고, 백엔드는 요청을 받아 규칙을 확인하고 저장하는 쪽이에요. **버튼을 눌렀다**, **서버에서 저장했다**, **달력에 보인다**를 각각 다른 사건으로 구별하면 어디서 문제가 생겼는지도 찾을 수 있어요.

### 파일 다섯 곳에 같은 제목을 따라가요

| 열어 볼 파일 | 파일 안에서 찾을 글자 | 무슨 일이 일어날까요? |
| --- | --- | --- |
| [EventModal.tsx](../../frontend/src/ui/components/EventModal.tsx) | `!title.trim()`, `handleSubmit` | 앞뒤 빈칸을 없애고 내용이 있는지 봐요. 제출하면 `onSave`에 제목과 날짜 등을 넘겨요. |
| [PlannerApp.tsx](../../frontend/src/PlannerApp.tsx) | `onSave={handleSaveEvent}`, `const payload` | 어느 함수가 받을지를 연결한 곳이에요. 서버에 보낼 값 여러 개를 하나로 묶어요. |
| [api.ts](../../frontend/src/api.ts) | `async function send` | `fetch`가 브라우저에 실제 전송을 부탁해요. 새 일정의 주소는 `POST /api/schedules/range`예요. |
| [CalendarController.java](../../src/main/java/com/planner/calendar/CalendarController.java) | `createSchedule` → `validate` | 서버에서 제목·시각·날짜를 다시 검사하고 어떤 회원이 보내는지 확인해요. |
| [CalendarService.java](../../src/main/java/com/planner/calendar/CalendarService.java) | `createSchedule` → `scheduleRepository.save(fresh)` | 기간, 중복 요청, 알림 시각, 개수 제한을 확인하고 통과한 일정을 저장해요. |

`onSave`라는 코드를 보는 순간에 저장되는 걸까요? `onSave={handleSaveEvent}`는 “나중에 저장할 때 이 함수를 써 줘”라는 연결이에요. 실제로는 `handleSubmit`이 `onSave(…)`를 호출할 때 일이 시작돼요.

### 요청 하나를 글자로 읽어 봐요

```json
{
  "date": "2026-12-14",
  "endDate": "2026-12-14",
  "startTime": "14:00",
  "endTime": "15:00",
  "title": "치과 예약",
  "privateToMe": true
}
```

위는 실제 요청에서 일부 항목만 고른 예시예요. 이 형식을 **JSON**이라고 불러요. 각 줄에서 왼쪽은 이름, 오른쪽은 값이에요. 따옴표로 감싼 `"14:00"`은 글자이고 따옴표가 없는 `true`는 참을 뜻해요. 실제 화면은 같은 추가 요청을 구분하기 위한 `requestId`도 실어 보내요.

자바에서는 `@RequestBody ScheduleRequest request`가 이 묶음을 받아요. `request.title()`을 호출하면 ‘치과 예약’을 읽을 수 있어요. 그다음 흐름은 검사 결과에 따라 갈라져요.

- 제목이 ‘가’ 51개라면 `validate`가 안내 문장을 반환해요. 컨트롤러는 `400`과 문장을 돌려줘요. 저장소까지 내려가지 않아요.
- 새 일정이 만들어지면 서버는 `201`과 일정 번호 등을 돌려줘요. 이미 저장한 같은 요청을 다시 보냈다면 기존 일정을 찾아 `200`으로 답할 수 있어요.
- `PlannerApp`은 성공한 일정 번호를 기억하고 `reloadAfterChange`로 달력을 다시 읽어요. 시작일 라벨까지 골랐다면 라벨 저장은 별도 요청이에요. 라벨만 실패했을 때는 기존 일정을 먼저 확인해요.

### 직접 눈으로 확인해요

내 PC의 연습 계정으로 로그인하고 달력에서 **새 일정**을 열어요. Chrome 메뉴에서 **도구 더보기 → 개발자 도구**를 열고 **Network**(네트워크)를 선택해요. 여기에는 브라우저가 보내고 받은 내역이 한 줄씩 보여요. 필터 칸에 `range`를 적으면 새 일정을 저장하는 요청을 찾기 쉬워요.

다른 칸은 그대로 두고 아래 순서로 제목만 바꿔 보세요. ‘가가가가가가가가가가’를 복사해 **다섯 번** 붙여 넣으면 50자예요. 여기에 ‘가’를 하나 더 붙이면 51자예요.

| 창 안에서 한 일 | Network에서 보이는 것 | 어디까지 갔나요? |
| --- | --- | --- |
| 공백 세 칸을 입력해요 | 새 줄이 안 생겨요 | 창 아래 **일정 추가**가 꺼져 있어요. 화면에서 멈췄어요. |
| ‘가’ 51개를 넣고 **일정 추가**를 눌러요 | `POST` 요청 한 줄에 `400`이 찍혀요 | 서버가 받았지만 거절했어요. `Response`(답)에 ‘일정 제목은 50자 이하여야 합니다.’가 들어 있어요. |
| 끝 글자 하나를 지우고 다시 눌러요 | 새 요청에 `201`이 찍혀요 | 서버가 일정을 만들었어요. `Payload`(보낸 값)에서 `title`을, `Response`에서 `id`를 찾아요. `id`는 이 일정을 다시 찾을 때 쓰는 번호예요. |

저장한 날짜로 돌아가 새로고침해요. 달력에서 그 날짜를 눌러 제목을 확인해요. 두 번 눌렀는데 일정이 한 개예요. 51자일 때 보낸 첫 요청은 거절됐고, 50자로 고친 두 번째 요청만 저장됐거든요. 연습을 마치면 방금 만든 일정만 지워도 돼요. 다른 사람과 함께 쓰는 달력에서는 개인 연습용 일정을 만들지 마세요. 로그인 요청이나 쿠키는 캡처해 공유하지 마세요.

서버를 켜기 어렵다면 [CalendarApiTests.java](../../src/test/java/com/planner/calendar/CalendarApiTests.java)의 `edgesOfTheDayAndLongTitlesCountedByLetters`를 열어 보세요. 테스트는 같은 컨트롤러의 짧은 주소 `/api/schedules`로 요청해요. 한글 26개와 😀 25개를 보냈을 때 `isBadRequest()`가 왜 성공이 되는지 말해 보세요. **거절해야 할 입력을 실제로 거절한 경우**라서 테스트에 통과해요.

[자바 기호 다시 보기](../java-first.md) · [다음 수업에서 로그인 따라가기](02-auth.md)

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

> 먼저 읽어 주세요: 이 글은 프로젝트의 **첫 버전**(커밋 `fd706e5`)을 설명합니다. 지금 앱과는 세 가지가 다릅니다.
>
> - 지금 화면에는 "서버에 인사하기" 버튼이 없습니다. 첫 화면은 로그인 화면입니다.
> - 지금은 로그인하지 않고 `/api/hello`를 부르면 401("로그인이 필요합니다.")이 옵니다. 02번 글의 문지기가 로그인하지 않은 요청을 막기 때문입니다. 브라우저 주소창에 `http://localhost:8080/api/hello`를 쳐도 같습니다.
> - 지금 화면 코드는 `fetch`를 바로 부르지 않고, 모든 요청이 `frontend/src/api.ts`의 `api()` 함수를 거칩니다(02번 글).
>
> 요청이 화면 → 화면 서버(프록시) → 컨트롤러 → 화면으로 오가는 길은 지금도 똑같습니다. 이 글로 그 길을 익히고, 지금 앱으로 직접 따라가 보려면 로그인한 뒤 02번 글부터 보면 됩니다. 이 글의 코드를 그대로 보고 싶으면 깃허브에서 커밋 `fd706e5`를 엽니다.

우리 프로젝트의 첫 코드입니다. 화면에 버튼이 하나 있고, 누르면 서버가 보낸 인사말이 그 아래에 뜹니다. 기능이라고 부르기엔 작지만 앞으로 만들 로그인, 캘린더, 팀 기능이 전부 이 길을 똑같이 지나갑니다. 그래서 이 한 장을 먼저 읽어 두면 뒤에 나오는 코드를 따라가기가 쉽습니다.

줄 번호는 이 글을 쓴 시점의 코드(커밋 `fd706e5`) 기준입니다. 그 뒤로 `App.tsx`는 로그인과 캘린더 화면으로 바뀌어서, 지금 파일에서는 이 글의 줄을 찾을 수 없습니다. 깃허브에서 [커밋 `fd706e5`](https://github.com/strawberrysusu/smart-planner/tree/fd706e56068f7391e72d20bf5611c86dc259e7fd)를 열면 이 글과 똑같은 코드를 볼 수 있습니다. 요청이 화면 → 프록시 → 컨트롤러 → 화면으로 가는 길 자체는 지금도 같습니다.

## 프로그램이 두 개 돌아간다

우리 프로젝트는 프로그램 두 개가 같이 켜져 있어야 움직입니다.

| 이름 | 하는 일 | 폴더 | 켜는 법 | 번호 |
|---|---|---|---|---|
| 화면 서버 | 브라우저에 화면을 보내 준다 (React) | `frontend/` | 터미널에서 `frontend` 폴더로 들어가 `npm run dev` | 5173 |
| 스프링 서버 | 요청을 받아서 답을 만든다 (Spring Boot) | `src/` | IntelliJ에서 `SmartPlannerApplication`을 열고 main 왼쪽의 초록색 세모 버튼 | 8080 |

5173, 8080 같은 번호는 포트라고 부릅니다. 컴퓨터 한 대에서 프로그램 여러 개가 동시에 손님을 받으려면 문이 따로 있어야 하는데, 그 문에 붙은 번호입니다. `localhost`는 "지금 이 컴퓨터"라는 뜻이라서 `localhost:5173`은 "내 컴퓨터의 5173번 문"이 됩니다.

둘 다 켠 다음 브라우저에서 `http://localhost:5173`을 열면 버튼이 보입니다.

## 전체 길

```
브라우저 (localhost:5173 화면)
  |  1. 버튼을 누른다                        frontend/src/App.tsx 32줄
  |  2. 화면 코드가 /api/hello 를 요청한다     frontend/src/App.tsx 12줄
  v
화면 서버 (5173)
  |  3. /api 로 시작하니까 8080으로 넘긴다     frontend/vite.config.ts 10줄
  v
스프링 서버 (8080)
  |  4. /api/hello 담당 메서드가 실행된다      src/main/java/com/planner/HelloController.java 13~16줄
  |  5. 답을 JSON 으로 돌려보낸다
  v
왔던 길을 거꾸로 (스프링 서버 -> 화면 서버 -> 브라우저)
  |
  v
브라우저
     6. 화면의 글자가 바뀐다                   frontend/src/App.tsx 21~22줄, 35줄
```

아래는 이 여섯 단계를 하나씩 풀어 쓴 것입니다.

## 1. 버튼을 누른다

[`frontend/src/App.tsx` 32~34줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/frontend/src/App.tsx#L32-L34)

```tsx
<button type="button" onClick={askServer}>
  서버에 인사하기
</button>
```

`onClick={askServer}`는 "이 버튼이 눌리면 askServer를 실행해라"라는 뜻입니다. `askServer`는 같은 파일 9줄에서 시작하는 함수의 이름입니다. 함수는 이름을 붙여 둔 일 묶음이라고 생각하면 됩니다.

## 2. 화면 코드가 서버에 요청을 보낸다

[`frontend/src/App.tsx` 12줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/frontend/src/App.tsx#L12)

```tsx
const response = await fetch('/api/hello')
```

한 줄에 세 가지가 들어 있습니다.

- `fetch('주소')`는 그 주소로 요청을 보냅니다.
- `await`는 답이 올 때까지 다음 줄로 넘어가지 않고 기다립니다.
- `const response =`는 도착한 답을 response라는 이름으로 담아 둡니다.

주소를 보면 `/api/hello`가 전부입니다. 앞에 `http://localhost:8080` 같은 것이 없습니다. 이렇게 쓰면 브라우저는 지금 열려 있는 주소를 앞에 붙여서 `http://localhost:5173/api/hello`로 보냅니다. 그러니까 이 요청은 스프링 서버가 아니라 화면 서버(5173)에 먼저 도착합니다.

## 3. 프록시가 요청을 스프링 서버로 넘긴다

[`frontend/vite.config.ts` 7~12줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/frontend/vite.config.ts#L7-L12)

```ts
server: {
  proxy: {
    '/api': 'http://localhost:8080',
  },
},
```

화면 서버에게 주는 규칙입니다. "주소가 `/api`로 시작하는 요청이 오면 직접 처리하지 말고 `http://localhost:8080`으로 대신 보내라." 이렇게 중간에서 대신 전달해 주는 것을 프록시라고 합니다. 식당 카운터에 주문하면 직원이 주방에 전달하고 음식도 받아다 주는 것과 같은 모양입니다. 손님(브라우저)은 카운터(5173)하고만 이야기합니다.

굳이 한 번 거쳐 가는 이유가 있습니다. 화면 코드에서 `fetch('http://localhost:8080/api/hello')`처럼 8080으로 바로 보내면 브라우저가 막습니다. 브라우저는 5173에서 받은 화면이 다른 주소(8080)의 답을 읽으려 할 때, 그쪽 서버가 허락해 두지 않았으면 막도록 되어 있습니다. 이 규칙의 이름이 CORS입니다. 막히면 개발자 도구(F12) 콘솔에 `blocked by CORS policy`라는 빨간 줄이 뜹니다. 프록시를 쓰면 브라우저 입장에서는 계속 5173하고만 주고받는 것이라 이 문제가 생기지 않습니다.

이 프록시는 `npm run dev`로 켠 개발용 화면 서버에서만 동작합니다.

## 4. 컨트롤러가 요청을 받는다

[`src/main/java/com/planner/HelloController.java` 9~17줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/src/main/java/com/planner/HelloController.java#L9-L17) (설명 주석은 빼고 옮겼습니다)

```java
@RestController
public class HelloController {

    @GetMapping("/api/hello")
    public Map<String, String> hello() {
        return Map.of("message", "안녕하세요, 스마트 플래너 서버입니다");
    }

}
```

스프링 서버에서 요청을 받는 창구 역할을 하는 클래스를 컨트롤러라고 부릅니다.

- 9줄 `@RestController`는 "이 클래스는 요청을 받아서 데이터를 돌려주는 창구다"라고 스프링에게 알리는 표시입니다. `@`로 시작하는 표시를 어노테이션이라고 합니다. 스프링은 서버가 켜질 때 이 표시가 붙은 클래스를 찾아서 창구로 등록해 둡니다.
- 13줄 `@GetMapping("/api/hello")`는 "주소가 `/api/hello`인 GET 요청이 오면 바로 아래 메서드를 실행해라"입니다. GET은 무언가를 달라고 하는 종류의 요청입니다. 2번의 `fetch`는 따로 정하지 않으면 GET으로 보냅니다.
- 14줄 `public Map<String, String> hello()`에서 메서드 이름은 hello이고, 돌려주는 것은 Map입니다. Map은 이름표와 값을 짝지어 담는 상자입니다. `<String, String>`은 이름표도 글자, 값도 글자라는 뜻입니다.
- 16줄 `return Map.of("message", "안녕하세요, ...")`는 이름표 `message`에 인사말을 짝지어 담아서 돌려줍니다.

## 5. 답이 JSON으로 돌아간다

메서드가 돌려준 Map을 스프링이 아래 글자로 바꿔서 보냅니다. 이 변환은 스프링이 알아서 해 주기 때문에 우리가 쓴 코드는 없습니다.

```json
{"message":"안녕하세요, 스마트 플래너 서버입니다"}
```

이 모양을 JSON이라고 합니다. 중괄호 안에 `"이름표":"값"`을 적는 약속이고, 화면과 서버가 데이터를 주고받을 때 거의 항상 이 모양을 씁니다. 스프링 서버를 켠 상태에서 브라우저 주소창에 `http://localhost:8080/api/hello`를 직접 치면 이 글자를 그대로 볼 수 있습니다.

답은 왔던 길을 거꾸로 돌아갑니다. 스프링 서버가 화면 서버에게 주고, 화면 서버가 브라우저에게 줍니다.

## 6. 화면의 글자가 바뀐다

[`frontend/src/App.tsx` 21~22줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/frontend/src/App.tsx#L21-L22)

```tsx
const data = await response.json()
setMessage(data.message)
```

- 21줄 `response.json()`은 글자로 온 답을 다시 이름표와 값 묶음으로 풀어서 data에 담습니다.
- 22줄 `data.message`는 그 묶음에서 이름표가 message인 값, 그러니까 "안녕하세요, 스마트 플래너 서버입니다"를 꺼냅니다.
- 22줄 `setMessage(...)`는 꺼낸 글자를 message 칸에 넣습니다.

message 칸은 같은 파일 6줄에서 만들었습니다.

```tsx
const [message, setMessage] = useState('아직 서버에 물어보지 않았습니다.')
```

`useState`는 React에서 화면이 기억하는 값을 만드는 방법입니다. 한 번에 두 가지가 나옵니다. `message`는 지금 들어 있는 값이고 `setMessage`는 그 값을 바꾸는 도구입니다. 괄호 안의 문장은 처음 값입니다.

그리고 35줄이 이 값을 화면에 그립니다.

```tsx
<p className="answer">{message}</p>
```

중괄호 `{message}` 자리에 message 칸의 값이 들어갑니다. `setMessage`로 값이 바뀌면 React가 이 부분을 다시 그려 줍니다. 그래서 "글자를 지우고 새로 써라" 같은 코드를 따로 쓰지 않아도 화면이 바뀝니다.

값이 바뀌는 순서를 표로 보면 이렇습니다.

| 시점 | message 칸의 값 | 실행된 줄 |
|---|---|---|
| 화면을 처음 열었을 때 | 아직 서버에 물어보지 않았습니다. | 6줄 |
| 버튼을 누르고 답을 기다리는 동안 | 그대로 | 12줄에서 기다리는 중 |
| 답이 도착한 뒤 | 안녕하세요, 스마트 플래너 서버입니다 | 21줄, 22줄 |

## 잘 안 될 때

화면에 뜨는 문장을 보면 어디가 문제인지 알 수 있습니다.

"서버가 정상 답을 주지 않았습니다. (상태 코드 502)"가 뜨면 스프링 서버(8080)가 꺼져 있는 것입니다. 화면 서버는 요청을 받았는데 넘겨줄 곳이 없어서 502라는 번호로 전달 실패를 알려 준 것입니다. 이 문장은 [`App.tsx` 15~18줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/frontend/src/App.tsx#L15-L18)에서 만듭니다. `response.ok`는 답이 정상일 때만 참이고, 앞에 붙은 `!`는 "아니면"이라는 뜻입니다. IntelliJ에서 서버를 켜고 버튼을 다시 누르면 됩니다.

"서버에 연결하지 못했습니다."가 뜨면 요청이 화면 서버에도 닿지 못한 것입니다. `npm run dev`를 돌리던 터미널을 닫았을 때 이렇게 됩니다. 이 문장은 [`App.tsx` 23~26줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/frontend/src/App.tsx#L23-L26)의 `catch` 부분에서 만듭니다. `try { } catch { }`는 "일단 해 보고, 도중에 실패하면 catch 안으로 와라"는 구조입니다.

## 확인해 보기

주소는 세 파일에 한 번씩 나옵니다. [`App.tsx` 12줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/frontend/src/App.tsx#L12)의 `/api/hello`, [`vite.config.ts` 10줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/frontend/vite.config.ts#L10)의 `/api`, [`HelloController.java` 13줄](https://github.com/strawberrysusu/smart-planner/blob/fd706e56068f7391e72d20bf5611c86dc259e7fd/src/main/java/com/planner/HelloController.java#L13)의 `/api/hello`입니다. 화면 쪽 주소와 컨트롤러 쪽 주소의 글자가 한 자라도 다르면 연결이 끊깁니다. 새 기능을 만들 때도 이 두 군데를 맞추는 일이 반복되고, 프록시 설정은 주소가 `/api`로 시작하기만 하면 다시 손댈 일이 없습니다.

</details>
