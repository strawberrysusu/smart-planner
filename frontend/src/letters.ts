// 글자 수를 세는 도구. 서버의 common/Letters.java 와 같은 방법으로 센다 (tests/letters.test.ts).
// 자바스크립트의 text.length 는 이모지나 아주 드문 한자(예: 𠮷)를 2로 센다.
// [...text] 는 글자 하나(코드 포인트)씩 나누므로 이모지도 1로 센다. 그래서 화면의 "123 / 2000자"가 서버의 검사와 같다
export function countLetters(text: string) {
  return [...text].length
}

// ---------- 입력 칸의 글자 수 제한 (HTML maxLength 대신, Codex 3차 14번) ----------
// HTML 의 maxLength 는 글자를 text.length 처럼 센다. 그래서 50자 칸에 𠮷 은 25개, 이모지 제목은 반쯤에서 막혔다
// (서버는 50자까지 받는데). 아래 도구는 maxLength 와 같은 일을 서버와 같은 셈(코드 포인트)으로 한다.
// 칸에 보이는 글자를 그대로 센다(앞뒤 빈칸 포함). 서버는 앞뒤 빈칸·보이지 않는 글자를 뺀 뒤 세므로, 이 칸을 통과한 글은 서버도 받는다

// 칸의 값이 before 에서 next 로 바뀌었는데 max 글자를 넘으면, 이번에 새로 들어온 부분만 뒤에서부터 덜어 낸다.
// - 있던 글은 지우지 않는다. 가운데에 끼워 넣어도 끝 글자가 사라지지 않는다 (maxLength 와 같다)
// - 이미 넘친 글(예: 다시 넣은 긴 초안)은 더 넣을 수 없고 지우기만 된다
// - 이모지·𠮷 을 반으로 자르지 않는다 (코드 포인트 단위로 자른다)
// "새로 들어온 부분" = before 와 next 의 앞쪽에서 같은 부분과 뒤쪽에서 같은 부분을 뺀 가운데.
// 돌려주는 값: text = 칸에 둘 글, caret = 덜어 냈을 때 커서를 둘 곳(넣은 글 바로 뒤, text.length 로 센 위치). 덜어 내지 않았으면 null
export function fitLetters(before: string, next: string, max: number): { text: string; caret: number | null } {
  const nextChars = [...next]
  if (nextChars.length <= max) {
    return { text: next, caret: null }
  }
  const beforeChars = [...before]
  // 앞에서부터 같은 글자 수
  let head = 0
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
  const room = Math.max(0, max - head - tail)
  const kept = nextChars.slice(0, head).concat(nextChars.slice(head, nextChars.length - tail).slice(0, room))
  const caret = kept.join('').length
  return { text: kept.concat(nextChars.slice(nextChars.length - tail)).join(''), caret }
}

// 입력 칸(input, textarea)에서 쓰는 부분만. 테스트는 Node 로 돌려서 브라우저의 HTMLInputElement 이름을 쓰지 않는다
type TextBox = {
  value: string
  setSelectionRange(start: number, end: number): void
}

// 한글을 조합하기 시작할 때의 칸 값 (조합이 끝나면 "이번에 새로 들어온 부분"을 찾는 데 쓴다)
const composeStart = new WeakMap<object, string>()

// 입력 칸에 붙이는 글자 수 제한. HTML 의 maxLength 대신 쓴다.
// 예: <input type="text" value={title} {...letterLimit(title, 50, setTitle)} />
// value = 지금 칸의 값 (state), onValue = 새 값을 받을 함수 (보통 setState)
// - 한글을 조합하는 동안(ㅎ → 하 → 한)은 자르지 않는다. 조합 중에 칸의 값을 바꾸면 글자가 겹치거나 빠지기 때문이다.
//   조합이 끝나면(onCompositionEnd) 넘친 만큼 덜어 낸다. 브라우저의 maxLength 도 조합이 끝날 때 자른다
// - 덜어 냈을 때는 칸의 값을 직접 바꾸고 커서를 넣은 글 바로 뒤에 둔 다음, 같은 값을 state 에 넣는다
//   (React 가 칸을 다시 쓰면서 커서를 맨 끝으로 보내지 않게)
export function letterLimit(value: string, max: number, onValue: (text: string) => void) {
  function fit(box: TextBox, before: string) {
    const fitted = fitLetters(before, box.value, max)
    if (fitted.caret !== null) {
      box.value = fitted.text
      box.setSelectionRange(fitted.caret, fitted.caret)
    }
    onValue(fitted.text)
  }
  return {
    onCompositionStart: (event: { currentTarget: TextBox }) => {
      composeStart.set(event.currentTarget, value)
    },
    onChange: (event: { currentTarget: TextBox; nativeEvent: object }) => {
      const box = event.currentTarget
      const native = event.nativeEvent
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
      const before = composeStart.get(box) ?? value
      composeStart.delete(box)
      fit(box, before)
    },
  }
}
