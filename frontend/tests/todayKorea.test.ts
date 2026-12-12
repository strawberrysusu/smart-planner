// 이 파일 한눈에 보기: todayKorea.test.ts
// 여행 중 날짜가 다른 지역에서 열어도 '오늘'이 한국 달력의 날짜를 가리키는지 검사해요.
// 같은 순간에 하와이는 9일, 한국은 10일일 수 있어요. 먼저 모의 기기의 날짜가 9일인지, 그다음 todayKey가 10일인지 비교해요.
// assert.equal(실제, 기대) 두 갈래가 모두 통과해야 시간대 차이를 제대로 시험한 셈이에요.

// "오늘"이 기기의 시간대가 아니라 언제나 한국 날짜인지 확인한다 (Codex 3차 11번).
// 이 파일은 기기 시간대를 하와이(UTC-10, 서머타임 없음)로 바꾸고, 시계를 정해 둔 때로 멈춰서 돌린다.
// npm test 는 테스트 파일마다 따로 돌리므로 여기서 바꾼 시간대는 다른 파일에 번지지 않는다
import assert from 'node:assert/strict'
import { afterEach, mock, test } from 'node:test'
import { buildMonthCells, koreanDate, todayKey } from '../src/dates.ts'

// TZ는 이 테스트를 실행하는 Node 프로세스에서 사용할 시간대예요. 컴퓨터 전체의 시간대 설정을 바꾸지는 않아요.
process.env.TZ = 'Pacific/Honolulu'

// afterEach는 각 검사가 끝날 때 호출돼요. 가짜 시계를 해제해 앞에서 정한 순간이 다음 검사에 남지 않도록 해요.
afterEach(() => {
  mock.timers.reset()
})

// 시계를 이 때(UTC 글자)로 멈춘다 (한 테스트 안에서 여러 번 불러도 된다)
// mock은 실제 기능을 잠시 대신하는 테스트 도구예요. 여기서는 Date가 돌려주는 '지금'만 지정해 자정 직전과 직후를 바로 비교해요.
function freezeAt(utc: string) {
  mock.timers.reset()
  mock.timers.enable({ apis: ['Date'], now: new Date(utc) })
}

test('하와이 기기에서 오전 10시 30분: 한국은 이미 다음 날 새벽이라 오늘 = 한국 날짜', () => {
  // 2026-12-09 20:30 UTC = 하와이 12월 9일 10:30 = 한국 12월 10일 05:30
  freezeAt('2026-12-09T20:30:00Z')
  // 가짜 시간대가 걸렸는지 먼저 본다 (기기 날짜는 9일)
  assert.equal(new Date().getDate(), 9)
  assert.equal(new Date().getHours(), 10)
  assert.equal(todayKey(), '2026-12-10')
})

test('한국 자정 바로 앞뒤 (기기 시간대와 상관없이 한국 0시에 바뀐다)', () => {
  freezeAt('2026-12-09T14:59:59Z') // 한국 12-09 23:59:59, 하와이 12-09 04:59
  assert.equal(todayKey(), '2026-12-09')
  freezeAt('2026-12-09T15:00:00Z') // 한국 12-10 00:00:00, 하와이 12-09 05:00
  assert.equal(todayKey(), '2026-12-10')
})

test('달과 해가 바뀌는 밤 (하와이는 아직 전날 아침)', () => {
  freezeAt('2026-11-30T16:00:00Z') // 한국 12-01 01:00, 하와이 11-30 06:00
  assert.equal(new Date().getMonth(), 10) // 기기는 아직 11월
  assert.equal(todayKey(), '2026-12-01')
  freezeAt('2026-12-31T15:30:00Z') // 한국 2027-01-01 00:30, 하와이 2026-12-31 05:30
  assert.equal(new Date().getFullYear(), 2026)
  assert.equal(todayKey(), '2027-01-01')
})

// 반대로 현지가 한국보다 빠른 곳도 확인해요. try 안에서 실패하더라도 finally에서 이 파일의 기준 시간대인 하와이로 돌려놔요.
test('반대로 한국보다 앞선 기기(UTC+14)가 이미 다음 날이어도 오늘 = 한국 날짜', () => {
  process.env.TZ = 'Pacific/Kiritimati'
  try {
    freezeAt('2026-12-09T14:30:00Z') // 키리티마티 12-10 04:30, 한국 12-09 23:30
    assert.equal(new Date().getDate(), 10)
    assert.equal(todayKey(), '2026-12-09')
  } finally {
    process.env.TZ = 'Pacific/Honolulu'
  }
})

// 날짜 숫자만 맞아도 요일이 하루 밀릴 수 있어요. 달력 첫 세 칸의 날짜와 이번 달에 속한 칸의 개수까지 확인해요.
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
