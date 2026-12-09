// 화면의 날짜 도구(src/dates.ts)를 확인한다. 실행: frontend 폴더에서 npm test
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { addDays, buildMonthCells, koreanDate, monthKey, shortDateTime, sortByTime, timeRange } from '../src/dates.ts'

test('달 글자는 0부터 세는 달에 1을 더해 두 자리로 쓴다', () => {
  assert.equal(monthKey(2026, 11), '2026-12')
  assert.equal(monthKey(2027, 0), '2027-01')
})

test('날짜를 한국어로', () => {
  assert.equal(koreanDate('2026-12-09'), '12월 9일 수요일')
  assert.equal(shortDateTime('2026-12-09 13:50'), '12월 9일 13:50')
})

test('날짜에 며칠 더하기: 달·해·윤년을 넘어도 맞다', () => {
  assert.equal(addDays('2026-12-09', 1), '2026-12-10')
  assert.equal(addDays('2026-12-01', -1), '2026-11-30')
  assert.equal(addDays('2027-01-01', -1), '2026-12-31')
  assert.equal(addDays('2028-02-28', 1), '2028-02-29')
  assert.equal(addDays('2027-03-01', -1), '2027-02-28')
})

test('2026년 12월 달력은 일요일부터 5주(35칸), 앞에 11월 29·30일', () => {
  const cells = buildMonthCells(2026, 11)
  assert.equal(cells.length, 35)
  assert.deepEqual(
    cells.slice(0, 3).map((cell) => [cell.key, cell.inMonth]),
    [
      ['2026-11-29', false],
      ['2026-11-30', false],
      ['2026-12-01', true],
    ],
  )
  assert.equal(cells.filter((cell) => cell.inMonth).length, 31)
})

test('끝나는 시각이 시작보다 이르면 다음 날', () => {
  assert.equal(timeRange({ startTime: '22:00', endTime: '07:00' }), '22:00 ~ 07:00 (다음 날)')
  assert.equal(timeRange({ startTime: '14:00', endTime: '15:30' }), '14:00 ~ 15:30')
  assert.equal(timeRange({ startTime: '09:00', endTime: null }), '09:00')
})

test('일정은 날짜, 시작 시각 순서', () => {
  const sorted = sortByTime([
    { date: '2026-12-10', startTime: '09:00' },
    { date: '2026-12-09', startTime: '14:00' },
    { date: '2026-12-09', startTime: '08:30' },
  ])
  assert.deepEqual(
    sorted.map((s) => `${s.date} ${s.startTime}`),
    ['2026-12-09 08:30', '2026-12-09 14:00', '2026-12-10 09:00'],
  )
})
