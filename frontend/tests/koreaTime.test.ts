import assert from 'node:assert/strict'
import { test } from 'node:test'
import { daysBetween, msUntilSeoulMidnight, seoulParts, seoulToday } from '../src/koreaTime.ts'

test('UTC 15:00 은 한국 다음 날 0시다', () => {
  assert.deepEqual(seoulParts(new Date('2026-12-09T15:00:00Z')), { date: '2026-12-10', hour: 0, minute: 0 })
  assert.equal(seoulToday(new Date('2026-12-09T14:59:59Z')), '2026-12-09')
  assert.equal(seoulToday(new Date('2026-12-31T15:30:00Z')), '2027-01-01')
})

test('다음 한국 자정까지 남은 시간 (자정이 지나면 캘린더의 오늘을 다시 그린다)', () => {
  assert.equal(msUntilSeoulMidnight(new Date('2026-12-09T14:59:50Z')), 10_000)
  assert.equal(msUntilSeoulMidnight(new Date('2026-12-09T15:00:00Z')), 24 * 60 * 60 * 1000)
  assert.equal(msUntilSeoulMidnight(new Date('2026-12-09T15:00:00.001Z')), 24 * 60 * 60 * 1000 - 1)
  assert.equal(msUntilSeoulMidnight(new Date('2026-12-09T03:00:00Z')), 12 * 60 * 60 * 1000)
})

test('두 날짜 사이의 날 수', () => {
  assert.equal(daysBetween('2026-12-09', '2026-12-21'), 12)
  assert.equal(daysBetween('2026-12-09', '2026-12-09'), 0)
  assert.equal(daysBetween('2026-12-09', '2026-12-06'), -3)
  assert.equal(daysBetween('2026-12-31', '2027-01-01'), 1)
  assert.equal(daysBetween('2028-02-28', '2028-03-01'), 2)
  assert.equal(daysBetween('2026-01-01', '2027-01-01'), 365)
})
