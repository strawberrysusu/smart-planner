// 이 파일 한눈에 보기: letters.ts
// ==========================================================================
// [글자 수가 꽉 찬 입력 칸에서 한글을 고치면?]
// 목표 제목, 면접 답, 라벨 이름을 입력하는 동안 불러요. React 화면에서 letterLimit이
// 입력 변화를 받고 fitLetters가 남길 글과 커서 위치를 계산해요. countLetters는 화면에
// 보여 줄 글자 수를 세요. 예를 들어 '가😀'는 이 규칙으로 두 글자예요.
//
// 서버와 맞추는 기준은 유니코드 코드 포인트예요. 화면에 한 덩어리처럼 보이는 가족 이모지처럼
// 여러 코드 포인트가 합쳐진 글은 여기서도 여러 개로 세요. 입력 길이 외의 저장 규칙은 서버가 따로 봐요.
// ==========================================================================

// 글자 수를 세는 도구. 서버의 common/Letters.java 와 같은 방법으로 센다 (tests/letters.test.ts).
// 자바스크립트의 text.length 는 이모지나 아주 드문 한자(예: 𠮷)를 2로 센다.
// [...text] 는 글자 하나(코드 포인트)씩 나누므로 이모지도 1로 센다. 그래서 화면의 "123 / 2000자"가 서버의 검사와 같다
export function countLetters(text: string) {
  // ...으로 문자열을 펼치면 코드 포인트 단위로 나뉘어요. 그 결과를 배열에 담아 칸 수를 세요.
  return [...text].length
}

// ---------- 입력 칸의 글자 수 제한 (HTML maxLength 대신, Codex 3차 14번) ----------
// HTML 의 maxLength 는 글자를 text.length 처럼 센다. 그래서 50자 칸에 𠮷 은 25개, 이모지 제목은 반쯤에서 막혔다
// (서버는 50자까지 받는데). 아래 도구는 maxLength 와 같은 일을 서버와 같은 셈(코드 포인트)으로 한다.
// 입력 칸은 양끝 빈칸도 세요. 서버에서는 항목별로 공백 정리나 필수 입력 같은 검사도 따로 해요.

// 칸의 값이 before 에서 next 로 바뀌었는데 max 글자를 넘으면, 이번에 새로 들어온 부분만 뒤에서부터 덜어 낸다.
// - 있던 글은 지우지 않는다. 가운데에 끼워 넣어도 끝 글자가 사라지지 않는다 (maxLength 와 같다)
// - 이미 넘친 글(예: 다시 넣은 긴 초안)은 더 넣을 수 없고 지우기만 된다
// - 이모지·𠮷 을 반으로 자르지 않는다 (코드 포인트 단위로 자른다)
// "새로 들어온 부분" = before 와 next 의 앞쪽에서 같은 부분과 뒤쪽에서 같은 부분을 뺀 가운데.
// 돌려주는 값: text = 칸에 둘 글, caret = 덜어 냈을 때 커서를 둘 곳(넣은 글 바로 뒤, text.length 로 센 위치). 덜어 내지 않았으면 null
// 예를 들어 기존 값이 '가라', 새 값이 '가나다라', 최대 3자면 앞 '가'와 뒤 '라'는 남겨요.
// 가운데 들어온 '나다' 중 '나'만 받아 '가나라'를 만들고 커서는 '나' 바로 뒤에 둬요.
export function fitLetters(before: string, next: string, max: number): { text: string; caret: number | null } {
  const nextChars = [...next]
  // 최대 글자 수 이하면 그대로 돌려줘요. caret이 null이면 커서도 건드릴 필요가 없어요.
  if (nextChars.length <= max) {
    return { text: next, caret: null }
  }
  const beforeChars = [...before]
  // 앞에서부터 같은 글자 수
  let head = 0
  // while은 조건이 맞는 동안 반복해요. 두 배열에 아직 글자가 남았고(&&) 같은 자리의 글자가
  // 같을 때만 head를 하나 늘려요. 위 예시에서는 앞의 '가' 한 글자예요.
  while (head < beforeChars.length && head < nextChars.length && beforeChars[head] === nextChars[head]) {
    head++
  }
  // 뒤에서부터 같은 글자 수 (앞에서 센 부분과 겹치지 않게)
  let tail = 0
  while (
    tail < beforeChars.length - head &&
    tail < nextChars.length - head &&
    beforeChars[beforeChars.length - 1 - tail] === nextChars[nextChars.length - 1 - tail]
  ) {
    tail++
  }
  // 앞뒤를 빼고 남은 여유가 room이에요. 예시에서는 3 - 1 - 1 = 1이라 새 글자 하나를 받을 수 있어요.
  const room = Math.max(0, max - head - tail)
  // slice는 필요한 부분을 자르고 concat은 배열을 연결해요. 여기까지 kept에는 앞부분과 새 글자만 있어요.
  const kept = nextChars.slice(0, head).concat(nextChars.slice(head, nextChars.length - tail).slice(0, room))
  // 커서는 브라우저가 쓰는 UTF-16 단위의 위치를 줘야 해요. 그래서 이 자리에서는 문자열의
  // .length를 써요. 끝에 원래 있던 글자는 그 뒤에 붙여서 커서 위치에 포함되지 않게 해요.
  const caret = kept.join('').length
  return { text: kept.concat(nextChars.slice(nextChars.length - tail)).join(''), caret }
}

// 입력 칸(input, textarea)에서 쓰는 부분만. 테스트는 Node 로 돌려서 브라우저의 HTMLInputElement 이름을 쓰지 않는다
type TextBox = {
  value: string
  setSelectionRange(start: number, end: number): void
}

// 한글을 조합하기 시작할 때의 칸 값 (조합이 끝나면 "이번에 새로 들어온 부분"을 찾는 데 쓴다)
// 입력 칸마다 시작 전 글이 달라요. WeakMap은 각 칸 자체를 열쇠로 써서 구별해요.
// 화면에서 사라진 칸을 이 기록 때문에 계속 메모리에 붙잡아 두지 않아요.
const composeStart = new WeakMap<object, string>()

// 입력 칸에 붙이는 글자 수 제한. HTML 의 maxLength 대신 쓴다.
// 예: <input type="text" value={title} {...letterLimit(title, 50, setTitle)} />
// value = 지금 칸의 값 (state), onValue = 새 값을 받을 함수 (보통 setState)
// - 한글을 조합하는 동안(ㅎ → 하 → 한)은 자르지 않는다. 조합 중에 칸의 값을 바꾸면 글자가 겹치거나 빠지기 때문이다.
//   조합이 끝나면(onCompositionEnd) 넘친 만큼 덜어 낸다. 브라우저의 maxLength 도 조합이 끝날 때 자른다
// - 덜어 냈을 때는 칸의 값을 직접 바꾸고 커서를 넣은 글 바로 뒤에 둔 다음, 같은 값을 state 에 넣는다
//   (React 가 칸을 다시 쓰면서 커서를 맨 끝으로 보내지 않게)
// onValue는 바뀐 글을 화면 쪽에 넘겨주는 함수예요. { ...letterLimit(...) }로 이 함수가
// 만든 여러 이벤트 처리 함수를 입력 칸에 한 번에 붙여요.
export function letterLimit(value: string, max: number, onValue: (text: string) => void) {
  function fit(box: TextBox, before: string) {
    const fitted = fitLetters(before, box.value, max)
    if (fitted.caret !== null) {
      box.value = fitted.text
      // 시작과 끝을 똑같이 지정하면 선택한 글자 없이 그 자리에 커서만 놓여요.
      box.setSelectionRange(fitted.caret, fitted.caret)
    }
    onValue(fitted.text)
  }
  return {
    // event는 방금 일어난 입력에 대한 정보예요. currentTarget은 이 함수를 붙인 실제 입력 칸이에요.
    onCompositionStart: (event: { currentTarget: TextBox }) => {
      composeStart.set(event.currentTarget, value)
    },
    onChange: (event: { currentTarget: TextBox; nativeEvent: object }) => {
      const box = event.currentTarget
      const native = event.nativeEvent
      // 브라우저가 아직 한글을 만들고 있는지 봐요. in으로 그 표시가 있는지 먼저 확인해요.
      if ('isComposing' in native && native.isComposing === true) {
        // 조합 중: 그대로 받아 둔다 (자르는 것은 조합이 끝날 때)
        onValue(box.value)
        return
      }
      composeStart.delete(box)
      fit(box, value)
    },
    onCompositionEnd: (event: { currentTarget: TextBox }) => {
      const box = event.currentTarget
      // 처음 글이 있으면 쓰고, 없다면 ?? 오른쪽의 현재 값을 써요. 빈 문자열도 정상적인 시작값이에요.
      const before = composeStart.get(box) ?? value
      composeStart.delete(box)
      fit(box, before)
    },
  }
}
