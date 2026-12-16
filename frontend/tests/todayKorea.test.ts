import assert from 'node:assert/strict'
import { afterEach, mock, test } from 'node:test'
import { buildMonthCells, koreanDate, todayKey } from '../src/dates.ts'

process.env.TZ = 'Pacific/Honolulu'

afterEach(() => {
  mock.timers.reset()
})

function freezeAt(utc: string) {
  mock.timers.reset()
  mock.timers.enable({ apis: ['Date'], now: new Date(utc) })
}

test('하와이 기기에서 오전 10시 30분: 한국은 이미 다음 날 새벽이라 오늘 = 한국 날짜', () => {
  freezeAt('2026-12-09T20:30:00Z')
  assert.equal(new Date().getDate(), 9)
  assert.equal(new Date().getHours(), 10)
  assert.equal(todayKey(), '2026-12-10')
})

test('한국 자정 바로 앞뒤 (기기 시간대와 상관없이 한국 0시에 바뀐다)', () => {
  freezeAt('2026-12-09T14:59:59Z')
  assert.equal(todayKey(), '2026-12-09')
  freezeAt('2026-12-09T15:00:00Z')
  assert.equal(todayKey(), '2026-12-10')
})

test('달과 해가 바뀌는 밤 (하와이는 아직 전날 아침)', () => {
  freezeAt('2026-11-30T16:00:00Z')
  assert.equal(new Date().getMonth(), 10)
  assert.equal(todayKey(), '2026-12-01')
  freezeAt('2026-12-31T15:30:00Z')
  assert.equal(new Date().getFullYear(), 2026)
  assert.equal(todayKey(), '2027-01-01')
})

test('반대로 한국보다 앞선 기기(UTC+14)가 이미 다음 날이어도 오늘 = 한국 날짜', () => {
  process.env.TZ = 'Pacific/Kiritimati'
  try {
    freezeAt('2026-12-09T14:30:00Z')
    assert.equal(new Date().getDate(), 10)
    assert.equal(todayKey(), '2026-12-09')
  } finally {
    process.env.TZ = 'Pacific/Honolulu'
  }
})

test('달력 칸과 요일도 기기 시간대와 상관없다', () => {
  freezeAt('2026-12-09T20:30:00Z')
  assert.equal(koreanDate('2026-12-10'), '12월 10일 목요일')
  assert.equal(koreanDate('2027-01-01'), '1월 1일 금요일')
  const cells = buildMonthCells(2026, 11)
  assert.equal(cells.length, 35)
  assert.deepEqual(
    cells.slice(0, 3).map((cell) => cell.key),
    ['2026-11-29', '2026-11-30', '2026-12-01'],
  )
  assert.equal(cells.filter((cell) => cell.inMonth).length, 31)
})
