// 글자 수 세기(src/letters.ts)를 확인한다. 서버의 Letters.count 와 같아야 한다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { countLetters } from '../src/letters.ts'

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
