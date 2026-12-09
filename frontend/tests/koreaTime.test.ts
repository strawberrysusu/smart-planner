// 한국 시간 도구(src/koreaTime.ts)를 확인한다. 컴퓨터의 시간대와 상관없이 같은 답이 나와야 한다
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { daysBetween, msUntilSeoulMidnight, nextHourRange, seoulParts, seoulToday } from '../src/koreaTime.ts'

test('UTC 15:00 은 한국 다음 날 0시다', () => {
  // 2026-12-09 15:00 UTC = 2026-12-10 00:00 한국
  assert.deepEqual(seoulParts(new Date('2026-12-09T15:00:00Z')), { date: '2026-12-10', hour: 0, minute: 0 })
  assert.equal(seoulToday(new Date('2026-12-09T14:59:59Z')), '2026-12-09')
  // 한 해의 마지막 날 밤
  assert.equal(seoulToday(new Date('2026-12-31T15:30:00Z')), '2027-01-01')
})

test('오늘 일정에 넣기의 처음 시간은 다음 정각부터 한 시간', () => {
  // 한국 14:20 -> 15:00 ~ 16:00
  assert.deepEqual(nextHourRange(new Date('2026-12-09T05:20:00Z')), { startTime: '15:00', endTime: '16:00' })
  // 정각이면 그다음 정각
  assert.deepEqual(nextHourRange(new Date('2026-12-09T05:00:00Z')), { startTime: '15:00', endTime: '16:00' })
  // 한국 22:10 -> 23:00 ~ 00:00
  assert.deepEqual(nextHourRange(new Date('2026-12-09T13:10:00Z')), { startTime: '23:00', endTime: '00:00' })
  // 한국 23:40 -> 다음 정각이 내일이라 오늘 23:00 ~ 00:00
  assert.deepEqual(nextHourRange(new Date('2026-12-09T14:40:00Z')), { startTime: '23:00', endTime: '00:00' })
  // 한국 0:05 -> 01:00 ~ 02:00
  assert.deepEqual(nextHourRange(new Date('2026-12-09T15:05:00Z')), { startTime: '01:00', endTime: '02:00' })
})

test('다음 한국 자정까지 남은 시간 (자정이 지나면 캘린더의 오늘을 다시 그린다)', () => {
  // 한국 23:59:50 -> 10초
  assert.equal(msUntilSeoulMidnight(new Date('2026-12-09T14:59:50Z')), 10_000)
  // 한국 0시 정각 -> 다음 자정까지 하루
  assert.equal(msUntilSeoulMidnight(new Date('2026-12-09T15:00:00Z')), 24 * 60 * 60 * 1000)
  // 한국 0시 0.001초 -> 하루에서 1밀리초 모자람
  assert.equal(msUntilSeoulMidnight(new Date('2026-12-09T15:00:00.001Z')), 24 * 60 * 60 * 1000 - 1)
  // 한국 낮 12시 -> 12시간
  assert.equal(msUntilSeoulMidnight(new Date('2026-12-09T03:00:00Z')), 12 * 60 * 60 * 1000)
})

test('두 날짜 사이의 날 수', () => {
  assert.equal(daysBetween('2026-12-09', '2026-12-21'), 12)
  assert.equal(daysBetween('2026-12-09', '2026-12-09'), 0)
  assert.equal(daysBetween('2026-12-09', '2026-12-06'), -3)
  // 달과 해를 넘어도 맞다 (2028년은 2월 29일이 있다)
  assert.equal(daysBetween('2026-12-31', '2027-01-01'), 1)
  assert.equal(daysBetween('2028-02-28', '2028-03-01'), 2)
  assert.equal(daysBetween('2026-01-01', '2027-01-01'), 365)
})
