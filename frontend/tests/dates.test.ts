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
  koreanDate,
  monthKey,
  shortDateTime,
  sortByTime,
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
