import assert from 'node:assert/strict'
import { test } from 'node:test'
import { lunarDisplay, lunarDateFor, lunarLabel, resetLunarCacheForTest } from '../src/lunarCalendar.ts'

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

test('명절·초하루·보름과 일반일을 구분하고 언어를 바꿔도 원본 캐시는 유지한다', () => {
  for (const date of ['2026-02-17', '2026-05-24', '2026-09-25']) assert.equal(lunarDisplay(date, 'ko')?.mark, 'festival')
  assert.equal(lunarDisplay('2026-05-25', 'ko')?.mark, null)
  assert.equal(lunarDisplay('2026-12-09', 'ko')?.mark, 'new')
  assert.equal(lunarDisplay('2026-12-23', 'ko')?.mark, 'full')
  assert.equal(lunarDisplay('2026-12-16', 'en')?.fullLabel, 'Lunar month 11, day 8')
  assert.equal(lunarDisplay('2026-12-16', 'ja')?.fullLabel, '旧暦11月8日')
  assert.equal(lunarDisplay('2026-12-16', 'ko')?.fullLabel, '음력 11월 8일')
  assert.equal(lunarDisplay('2025-07-25', 'ja')?.label, '閏6.1')
  assert.equal(lunarDisplay('2025-07-25', 'en')?.fullLabel, 'Lunar leap month 6, day 1')
  assert.equal(lunarDisplay('2026-02-30', 'ko'), null)
})
