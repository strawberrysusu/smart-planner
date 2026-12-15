// 한 주 시작 요일 설정이 주간·월간 달력 계산에 반영되는지 확인해요.
import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { createServer } from 'vite'
import { buildMonthCells, WEEKDAYS } from '../src/dates.ts'
import { weekColumnWeekday, weekdayOrder } from '../src/weekStart.ts'

const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const utils = await vite.ssrLoadModule('/src/ui/utils/calendarUtils.ts')

after(async () => {
  await vite.close()
})

test('요일 이름과 칸 위치가 고른 시작 요일을 따른다', () => {
  assert.deepEqual(weekdayOrder(WEEKDAYS, 'sunday'), ['일', '월', '화', '수', '목', '금', '토'])
  assert.deepEqual(weekdayOrder(WEEKDAYS, 'monday'), ['월', '화', '수', '목', '금', '토', '일'])
  assert.deepEqual(weekdayOrder(WEEKDAYS, 'saturday'), ['토', '일', '월', '화', '수', '목', '금'])
  assert.equal(weekColumnWeekday(0, 'monday'), 1)
  assert.equal(weekColumnWeekday(6, 'monday'), 0)
})

test('주간 날짜는 선택일을 포함한 주의 시작 요일부터 일곱 날이다', () => {
  // 2026-12-09는 수요일이에요.
  assert.deepEqual(utils.getWeekDates('2026-12-09', 'sunday'), [
    '2026-12-06', '2026-12-07', '2026-12-08', '2026-12-09', '2026-12-10', '2026-12-11', '2026-12-12',
  ])
  assert.deepEqual(utils.getWeekDates('2026-12-09', 'monday'), [
    '2026-12-07', '2026-12-08', '2026-12-09', '2026-12-10', '2026-12-11', '2026-12-12', '2026-12-13',
  ])
  assert.deepEqual(utils.getWeekDates('2026-12-09', 'wednesday'), [
    '2026-12-09', '2026-12-10', '2026-12-11', '2026-12-12', '2026-12-13', '2026-12-14', '2026-12-15',
  ])
  assert.deepEqual(utils.getWeekDates('2026-12-09', 'saturday'), [
    '2026-12-05', '2026-12-06', '2026-12-07', '2026-12-08', '2026-12-09', '2026-12-10', '2026-12-11',
  ])
})

test('월간 격자 첫 칸과 요일 머리글도 고른 시작 요일부터 시작한다', () => {
  // 2026년 12월 1일은 화요일이에요.
  const monday = utils.getMonthGridDates(2026, 11, 'monday')
  assert.equal(monday[0].iso, '2026-11-30')
  assert.equal(monday[1].iso, '2026-12-01')
  assert.equal(monday.length % 7, 0)

  const tuesday = utils.getMonthGridDates(2026, 11, 'tuesday')
  assert.equal(tuesday[0].iso, '2026-12-01')
  assert.equal(tuesday[0].inMonth, true)

  assert.deepEqual(utils.getWeekdayLabels('monday'), ['월', '화', '수', '목', '금', '토', '일'])
})

test('기존 월 달력 칸 계산도 시작 요일을 받는다', () => {
  const cells = buildMonthCells(2026, 11, 'monday')
  assert.equal(cells[0].key, '2026-11-30')
  assert.equal(cells[1].key, '2026-12-01')
  assert.equal(cells.filter(cell => cell.inMonth).length, 31)
})
