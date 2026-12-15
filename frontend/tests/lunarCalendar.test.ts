import assert from 'node:assert/strict'
import { test } from 'node:test'
import { lunarDateFor, lunarLabel, resetLunarCacheForTest } from '../src/lunarCalendar.ts'

test('양력 날짜를 음력 월·일로 바꾼다', () => {
  resetLunarCacheForTest()
  assert.deepEqual(lunarDateFor('2026-12-15'), {
    month: 11,
    day: 7,
    leap: false,
    label: '11.7',
    fullLabel: '음력 11월 7일',
  })
  assert.equal(lunarDateFor('2026-02-17')?.fullLabel, '음력 1월 1일')
  assert.equal(lunarLabel('2026-12-15'), '음 11.7')
})

test('윤달은 윤자를 붙이고 잘못된 날짜는 null 이다', () => {
  const leap = lunarDateFor('2025-07-25')
  assert.equal(leap?.leap, true)
  assert.equal(leap?.label, '윤6.1')
  assert.equal(leap?.fullLabel, '음력 윤6월 1일')
  assert.equal(lunarDateFor('2026-02-30'), null)
  assert.equal(lunarDateFor('nope'), null)
})
