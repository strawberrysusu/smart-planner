// 이 파일 한눈에 보기: koreaTime.test.ts
// 목표와 일정이 사용하는 한국 날짜 계산을 확인해요. 세계 표준시(UTC) 12월 9일 15시는 한국에서 이미 10일 자정이에요.
// 테스트 입력 끝의 Z는 UTC라는 표시예요. 지금 시간을 직접 읽는 대신 정해 둔 순간을 주므로 실행하는 날에 따라 기대값이 바뀌지 않아요.
// assert.equal은 날짜나 숫자를, deepEqual은 연월일·시·분처럼 묶인 값의 각 항목까지 확인해요.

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

// 기본 제안 시각을 검사해요. 14시 정각에도 다음 15시를 고르고 늦은 밤에는 '오늘'의 마지막 시간대를 유지해요.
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

// 시각이 딱 자정인 경우와 1밀리초가 지난 경우를 따로 봐요. 10_000은 읽기 쉽게 자릿수 사이에 표시를 넣은 숫자 10000이에요.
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

// 시작일에서 목표일까지 남은 날 수예요. 같은 날이면 0, 이미 지났다면 음수예요. 윤년의 2월 29일도 하루로 세야 해요.
test('두 날짜 사이의 날 수', () => {
  assert.equal(daysBetween('2026-12-09', '2026-12-21'), 12)
  assert.equal(daysBetween('2026-12-09', '2026-12-09'), 0)
  assert.equal(daysBetween('2026-12-09', '2026-12-06'), -3)
  // 달과 해를 넘어도 맞다 (2028년은 2월 29일이 있다)
  assert.equal(daysBetween('2026-12-31', '2027-01-01'), 1)
  assert.equal(daysBetween('2028-02-28', '2028-03-01'), 2)
  assert.equal(daysBetween('2026-01-01', '2027-01-01'), 365)
})
