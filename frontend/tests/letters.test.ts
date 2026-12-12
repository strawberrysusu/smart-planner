// 이 파일 한눈에 보기: letters.test.ts
// 문자 수를 셀 때 이모지가 반으로 잘리거나, 가운데 글자를 붙여 넣다가 맨 끝 글자가 사라지는 실수를 찾아요.
// 먼저 countLetters로 글자 수를 검사하고 fitLetters로 잘라낸 결과, letterLimit으로 입력 도중의 상태까지 확인해요.
// assert.equal은 숫자나 글자를 비교하고 assert.deepEqual은 {text, caret}처럼 여러 칸의 값을 한꺼번에 비교해요.

// 글자 수 세기(src/letters.ts)를 확인한다. 서버의 Letters.count 와 같아야 한다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { countLetters, fitLetters, letterLimit } from '../src/letters.ts'

test('한글, 영문, 빈칸은 한 글자씩', () => {
  assert.equal(countLetters('안녕 hi'), 5)
  assert.equal(countLetters(''), 0)
})

// 자바스크립트의 length는 UTF-16이라는 저장 단위 수를 세요. 😀 한 개는 두 단위라서 length는 2, 여기서 세는 글자 수는 1이에요.
// 여러 코드 포인트가 합쳐진 모든 이모지를 한 글자로 처리하는지까지 이 예시가 보장하지는 않아요.
test('이모지와 드문 한자도 한 글자 (text.length 는 2로 센다)', () => {
  assert.equal('😀'.length, 2)
  assert.equal(countLetters('😀'), 1)
  assert.equal(countLetters('𠮷'), 1)
  assert.equal(countLetters('가'.repeat(1000) + '😀'.repeat(1000)), 2000)
})

// 한 글자씩 치는 것처럼 fitLetters 를 거쳐 칸의 값을 만든다
function typeOneByOne(chars: string[], max: number) {
  let value = ''
  // 반복할 때마다 직전 값과 새 글자를 붙인 값을 함께 넘겨요. 맨 마지막만 보면 중간에 늦게 잘리는 문제를 놓칠 수 있어요.
  for (const c of chars) {
    value = fitLetters(value, value + c, max).text
  }
  return value
}

test('Codex 3차 14번: 30자 칸에 𠮷 30개, 50자 칸에 이모지 50개가 다 들어간다 (maxLength 는 반에서 막았다)', () => {
  const thirty = typeOneByOne(Array(31).fill('𠮷'), 30)
  assert.equal(countLetters(thirty), 30)
  assert.equal(thirty.length, 60) // maxLength={30} 이었다면 15개에서 멈췄다
  const fifty = typeOneByOne(Array(55).fill('😀'), 50)
  assert.equal(countLetters(fifty), 50)
  // 한도 안이면 그대로 (커서도 건드리지 않는다)
  assert.deepEqual(fitLetters('가나', '가나다', 3), { text: '가나다', caret: null })
})

test('끝에서 넘치면 방금 친 글자만 빠진다', () => {
  const full = '가'.repeat(10)
  assert.deepEqual(fitLetters(full, full + '😀', 10), { text: full, caret: 10 })
})

// caret은 편집 커서 위치예요. 글자 한도를 지켰더라도 기존 '나'가 사라지거나 커서가 끝으로 튀면 이 검사가 실패해요.
test('가운데에 끼워 넣어도 있던 끝 글자는 지워지지 않는다', () => {
  // "가나다라마" 의 "나" 뒤에 X 를 넣음 (5자 칸, 이미 5자)
  assert.deepEqual(fitLetters('가나다라마', '가나X다라마', 5), { text: '가나다라마', caret: 2 })
  // 3자 남은 칸에 5자를 붙여 넣으면 앞의 3자만 들어가고 뒤의 글은 그대로
  assert.deepEqual(fitLetters('가나', '가ABCDE나', 5), { text: '가ABC나', caret: 4 })
})

test('고른 글을 바꿔 쓰면 고른 만큼 자리가 생긴다', () => {
  // "가나다라" 중 "나다" 를 골라 "XYZ" 로 (4자 칸) -> 2자 자리 -> "가XY라"
  assert.deepEqual(fitLetters('가나다라', '가XYZ라', 4), { text: '가XY라', caret: 3 })
})

test('이미 넘친 글은 더 넣을 수 없고, 지우기는 된다', () => {
  const over = '가'.repeat(12) // 10자 칸에 다시 넣은 초안 등
  assert.deepEqual(fitLetters(over, over + '나', 10), { text: over, caret: 12 })
  const deleted = '가'.repeat(11)
  assert.deepEqual(fitLetters(over, deleted, 10), { text: deleted, caret: 11 })
})

// 한글 49개와 😀 한 개는 제한상 50자지만 입력 칸에는 51단위예요. 표시할 글자 수와 커서 위치는 따로 계산해요.
test('이모지·𠮷 을 반으로 자르지 않는다 (커서 위치는 text.length 로 센다)', () => {
  const before = '가'.repeat(49)
  const fitted = fitLetters(before, before + '😀😀', 50)
  assert.equal(fitted.text, before + '😀')
  assert.equal(fitted.caret, 51)
  // 잘린 반쪽 글자(외톨이 서로게이트)가 없다
  assert.equal(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/.test(fitted.text), false)
})

// 브라우저의 입력 칸 대신 쓰는 가짜 칸
// 가짜 칸은 커서를 바꿔 달라는 호출을 selection에 기록해요. 실제 한글 키보드를 조작하지 않고 입력 순서를 직접 만들어 확인해요.
function fakeBox(value: string) {
  return {
    value,
    selection: null as [number, number] | null,
    setSelectionRange(start: number, end: number) {
      this.selection = [start, end]
    },
  }
}

test('한글 조합 중에는 자르지 않고, 조합이 끝나면 넘친 만큼만 덜어 낸다', () => {
  let state = '가'.repeat(9) // 10자 칸, 한 자 남음
  const box = fakeBox(state)
  // limit은 매번 최근 state를 읽어요. 마지막 인수는 실제 입력 처리 함수가 바뀐 글자를 돌려주면 그 값을 state에 기록해요.
  const limit = () => letterLimit(state, 10, (text) => (state = text))
  // "한" 을 조합: ㅎ -> 하 -> 한 (조합 중인 input 이벤트는 isComposing = true)
  limit().onCompositionStart({ currentTarget: box })
  for (const step of ['ㅎ', '하', '한']) {
    box.value = '가'.repeat(9) + step
    limit().onChange({ currentTarget: box, nativeEvent: { isComposing: true } })
  }
  limit().onCompositionEnd({ currentTarget: box })
  assert.equal(state, '가'.repeat(9) + '한')
  assert.equal(box.selection, null) // 자르지 않았으니 칸과 커서를 건드리지 않았다

  // 이제 꽉 찼다. 한 글자 더 조합: 조합 중에는 11자가 잠깐 보이지만(브라우저 maxLength 와 같다), 끝나면 빠진다
  limit().onCompositionStart({ currentTarget: box })
  box.value = state + 'ㄱ'
  limit().onChange({ currentTarget: box, nativeEvent: { isComposing: true } })
  assert.equal(countLetters(state), 11)
  box.value = state.slice(0, -1) + '각'
  limit().onChange({ currentTarget: box, nativeEvent: { isComposing: true } })
  limit().onCompositionEnd({ currentTarget: box })
  assert.equal(state, '가'.repeat(9) + '한')
  assert.equal(box.value, state)
  assert.deepEqual(box.selection, [10, 10])
})

test('조합이 아닌 입력(붙여 넣기 등)은 바로 덜어 내고 커서를 넣은 글 바로 뒤에 둔다', () => {
  let state = '가나'
  const box = fakeBox('가😀😀😀😀나') // 3자 칸에 이모지 4개를 "가" 뒤에 붙여 넣음
  letterLimit(state, 3, (text) => (state = text)).onChange({ currentTarget: box, nativeEvent: { isComposing: false } })
  assert.equal(state, '가😀나')
  assert.equal(box.value, '가😀나')
  assert.deepEqual(box.selection, [3, 3]) // "가😀" 뒤 (text.length 로 3)
  // isComposing 이 없는 이벤트(오래된 브라우저, 자동 입력)도 조합이 아닌 것으로 본다
  const box2 = fakeBox('가나다라')
  letterLimit('가나다', 3, (text) => (state = text)).onChange({ currentTarget: box2, nativeEvent: {} })
  assert.equal(state, '가나다')
})
