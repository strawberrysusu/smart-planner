import assert from 'node:assert/strict'
import { test } from 'node:test'
import { countLetters, fitLetters, letterLimit } from '../src/letters.ts'

test('한글, 영문, 빈칸은 한 글자씩', () => {
  assert.equal(countLetters('안녕 hi'), 5)
  assert.equal(countLetters(''), 0)
})

test('이모지와 드문 한자도 한 글자 (text.length 는 2로 센다)', () => {
  assert.equal('😀'.length, 2)
  assert.equal(countLetters('😀'), 1)
  assert.equal(countLetters('𠮷'), 1)
  assert.equal(countLetters('가'.repeat(1000) + '😀'.repeat(1000)), 2000)
})

function typeOneByOne(chars: string[], max: number) {
  let value = ''
  for (const c of chars) {
    value = fitLetters(value, value + c, max).text
  }
  return value
}

test('Codex 3차 14번: 30자 칸에 𠮷 30개, 50자 칸에 이모지 50개가 다 들어간다 (maxLength 는 반에서 막았다)', () => {
  const thirty = typeOneByOne(Array(31).fill('𠮷'), 30)
  assert.equal(countLetters(thirty), 30)
  assert.equal(thirty.length, 60)
  const fifty = typeOneByOne(Array(55).fill('😀'), 50)
  assert.equal(countLetters(fifty), 50)
  assert.deepEqual(fitLetters('가나', '가나다', 3), { text: '가나다', caret: null })
})

test('끝에서 넘치면 방금 친 글자만 빠진다', () => {
  const full = '가'.repeat(10)
  assert.deepEqual(fitLetters(full, full + '😀', 10), { text: full, caret: 10 })
})

test('가운데에 끼워 넣어도 있던 끝 글자는 지워지지 않는다', () => {
  assert.deepEqual(fitLetters('가나다라마', '가나X다라마', 5), { text: '가나다라마', caret: 2 })
  assert.deepEqual(fitLetters('가나', '가ABCDE나', 5), { text: '가ABC나', caret: 4 })
})

test('고른 글을 바꿔 쓰면 고른 만큼 자리가 생긴다', () => {
  assert.deepEqual(fitLetters('가나다라', '가XYZ라', 4), { text: '가XY라', caret: 3 })
})

test('이미 넘친 글은 더 넣을 수 없고, 지우기는 된다', () => {
  const over = '가'.repeat(12)
  assert.deepEqual(fitLetters(over, over + '나', 10), { text: over, caret: 12 })
  const deleted = '가'.repeat(11)
  assert.deepEqual(fitLetters(over, deleted, 10), { text: deleted, caret: 11 })
})

test('이모지·𠮷 을 반으로 자르지 않는다 (커서 위치는 text.length 로 센다)', () => {
  const before = '가'.repeat(49)
  const fitted = fitLetters(before, before + '😀😀', 50)
  assert.equal(fitted.text, before + '😀')
  assert.equal(fitted.caret, 51)
  assert.equal(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/.test(fitted.text), false)
})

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
  let state = '가'.repeat(9)
  const box = fakeBox(state)
  const limit = () => letterLimit(state, 10, (text) => (state = text))
  limit().onCompositionStart({ currentTarget: box })
  for (const step of ['ㅎ', '하', '한']) {
    box.value = '가'.repeat(9) + step
    limit().onChange({ currentTarget: box, nativeEvent: { isComposing: true } })
  }
  limit().onCompositionEnd({ currentTarget: box })
  assert.equal(state, '가'.repeat(9) + '한')
  assert.equal(box.selection, null)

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
  const box = fakeBox('가😀😀😀😀나')
  letterLimit(state, 3, (text) => (state = text)).onChange({ currentTarget: box, nativeEvent: { isComposing: false } })
  assert.equal(state, '가😀나')
  assert.equal(box.value, '가😀나')
  assert.deepEqual(box.selection, [3, 3])
  const box2 = fakeBox('가나다라')
  letterLimit('가나다', 3, (text) => (state = text)).onChange({ currentTarget: box2, nativeEvent: {} })
  assert.equal(state, '가나다')
})
