// 이 파일 한눈에 보기: dates.test.ts
// 한 달을 날짜 칸으로 만들고 야간 일정을 올바른 날짜에 놓는 도구를 검사해요. 예를 들어 11월 30일 밤 근무는
// 12월 1일에도 보일 수 있어요. 단, 정확히 자정에 끝났다면 다음 날에는 한 분도 남지 않아요.
// test 하나가 상황 하나예요. assert.equal은 결과와 기대값을, deepEqual은 목록 속 값과 순서까지 비교해요.

// 화면의 날짜 도구(src/dates.ts)를 확인한다. 실행: frontend 폴더에서 npm test
import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  addDays,
  buildMonthCells,
  continuedRange,
  endsNextDay,
  inMonthView,
  koreanDate,
  monthKey,
  schedulesOn,
  shortDateTime,
  showsOn,
  sortByTime,
  timeRange,
} from '../src/dates.ts'

// Date에서 1월은 0번, 12월은 11번이에요. 이 숫자와 서버에 보내는 두 자리 월 글자를 혼동하지 않는지 봐요.
test('달 글자는 0부터 세는 달에 1을 더해 두 자리로 쓴다', () => {
  assert.equal(monthKey(2026, 11), '2026-12')
  assert.equal(monthKey(2027, 0), '2027-01')
})

test('날짜를 한국어로', () => {
  assert.equal(koreanDate('2026-12-09'), '12월 9일 수요일')
  assert.equal(shortDateTime('2026-12-09 13:50'), '12월 9일 13:50')
})

// 달력에서 틀리기 쉬운 지점은 달과 해가 바뀔 때예요. 2월 마지막 날도 윤년 여부에 따라 다르니 두 가지 모두 넣어요.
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
  // slice(0, 3)은 맨 앞 세 칸, map은 칸마다 날짜와 이달 여부만 골라 만든 새 배열이에요.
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

// 일부러 섞인 순서로 입력해요. 시간만 보고 10일 오전을 9일 오후보다 앞에 두면 아래 비교에서 실패해요.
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

test('독립 리뷰 E6: 밤을 넘기는 일정은 다음 날에도 "(전날부터)"로 먼저 보인다 (0시에 끝나면 넘어가지 않는다)', () => {
  const list = [
    { id: 1, date: '2026-11-30', startTime: '22:00', endTime: '07:00' },
    { id: 2, date: '2026-12-01', startTime: '09:00', endTime: '10:00' },
    { id: 3, date: '2026-12-01', startTime: '06:30', endTime: null },
    { id: 4, date: '2026-12-01', startTime: '23:00', endTime: '00:00' },
    { id: 5, date: '2026-11-30', startTime: '10:00', endTime: '12:00' },
    { id: 6, date: '2026-11-29', startTime: '23:00', endTime: '05:00' },
  ]
  // 각 날짜에 해당하는 원본 번호와 전날에서 이어지는지 여부만 뽑는 작은 함수예요. true는 이어지는 구간이에요.
  const ids = (day: string) => schedulesOn(list, day).map((entry) => [entry.schedule.id, entry.continued])
  // 12월 1일: 11월 30일 밤 근무가 먼저(이어지는 중), 그다음 1일에 시작하는 일정을 시작 시각 순서로
  assert.deepEqual(ids('2026-12-01'), [
    [1, true],
    [3, false],
    [2, false],
    [4, false],
  ])
  // 12월 2일: 1일 23:00 ~ 00:00 은 0시 정각에 끝나서 2일로 넘어가지 않는다
  assert.deepEqual(ids('2026-12-02'), [])
  // 11월 30일: 29일 밤(23:00 ~ 05:00)이 이어지고, 30일 것 두 개
  assert.deepEqual(ids('2026-11-30'), [
    [6, true],
    [5, false],
    [1, false],
  ])
  assert.equal(continuedRange(list[0]), '(전날부터) ~ 07:00')
  assert.equal(endsNextDay({ startTime: '23:00', endTime: '00:00' }), false)
  assert.equal(endsNextDay({ startTime: '22:00', endTime: null }), false)
  assert.equal(endsNextDay({ startTime: '09:00', endTime: '10:00' }), false)
  assert.equal(endsNextDay({ startTime: '00:30', endTime: '00:10' }), true)
})

// ...night로 원본 값을 복사한 뒤 끝 시각만 바꿔요. 같은 날짜에도 종료 시각 하나로 1월 표시 여부가 달라지는지 확인해요.
test('독립 리뷰 E6: 해가 바뀌는 밤, 그리고 고친 일정을 받아 둔 달 화면에 둘지', () => {
  const night = { date: '2026-12-31', startTime: '22:00', endTime: '07:00' }
  assert.deepEqual(
    schedulesOn([night], '2027-01-01').map((entry) => entry.continued),
    [true],
  )
  assert.equal(showsOn(night, '2026-12-31'), true)
  assert.equal(showsOn(night, '2027-01-01'), true)
  assert.equal(showsOn(night, '2027-01-02'), false)
  // 1월 화면: 12월 31일 밤에 시작해 1월 1일로 이어지므로 둔다. 자정 전에 끝나도록 고치면 뺀다
  assert.equal(inMonthView(night, '2027-01'), true)
  assert.equal(inMonthView({ ...night, endTime: '23:30' }, '2027-01'), false)
  assert.equal(inMonthView(night, '2026-12'), true)
  assert.equal(inMonthView(night, '2027-02'), false)
  assert.equal(inMonthView({ date: '2026-12-30', startTime: '22:00', endTime: '07:00' }, '2027-01'), false)
  // "2026-1" 처럼 앞부분만 같은 달로 잘못 보지 않는다
  assert.equal(inMonthView({ date: '2026-11-05', startTime: '09:00', endTime: null }, '2026-1'), false)
})
