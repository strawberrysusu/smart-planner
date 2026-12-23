import assert from 'node:assert/strict'
import { after, test } from 'node:test'
import { createServer } from 'vite'
import { buildMonthCells } from '../src/dates.ts'
import { weekdayLabels } from '../src/i18n.ts'
import { weekColumnWeekday, weekdayOrder } from '../src/weekStart.ts'

const vite = await createServer({ configFile: false, server: { middlewareMode: true, hmr: false, watch: null } })
const utils = await vite.ssrLoadModule('/src/ui/utils/calendarUtils.ts')

after(async () => {
  await vite.close()
})

test('요일 이름과 칸 위치가 고른 시작 요일을 따른다', () => {
  const weekdays = weekdayLabels()
  assert.deepEqual(weekdayOrder(weekdays, 'sunday'), ['일', '월', '화', '수', '목', '금', '토'])
  assert.deepEqual(weekdayOrder(weekdays, 'monday'), ['월', '화', '수', '목', '금', '토', '일'])
  assert.deepEqual(weekdayOrder(weekdays, 'saturday'), ['토', '일', '월', '화', '수', '목', '금'])
  assert.equal(weekColumnWeekday(0, 'monday'), 1)
  assert.equal(weekColumnWeekday(6, 'monday'), 0)
})

test('주간 날짜는 선택일을 포함한 주의 시작 요일부터 일곱 날이다', () => {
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
  const monday = utils.getMonthGridDates(2026, 11, 'monday')
  assert.equal(monday[0].iso, '2026-11-30')
  assert.equal(monday[1].iso, '2026-12-01')
  assert.equal(monday.length % 7, 0)

  const tuesday = utils.getMonthGridDates(2026, 11, 'tuesday')
  assert.equal(tuesday[0].iso, '2026-12-01')
  assert.equal(tuesday[0].inMonth, true)

  assert.deepEqual(utils.getWeekdayLabels('monday'), ['월', '화', '수', '목', '금', '토', '일'])
})

test('주 번호는 시작 요일과 관계없이 목요일이 든 ISO 주차를 쓴다', () => {
  const week = (date: string, start: string) => utils.isoWeekNumber(utils.getWeekDates(date, start))
  assert.equal(week('2026-12-31', 'monday'), 53)
  assert.equal(week('2026-12-31', 'sunday'), 53)
  assert.equal(week('2027-01-04', 'monday'), 1)
  assert.equal(week('2024-12-30', 'monday'), 1)
  assert.equal(week('2026-12-22', 'sunday'), 52)
})

test('기존 월 달력 칸 계산도 시작 요일을 받는다', () => {
  const cells = buildMonthCells(2026, 11, 'monday')
  assert.equal(cells[0].key, '2026-11-30')
  assert.equal(cells[1].key, '2026-12-01')
  assert.equal(cells.filter(cell => cell.inMonth).length, 31)
})

test('모바일 여섯째 주는 다음 달 날짜로 이어지고 이달 날짜가 있으면 그대로 유지한다', () => {
  assert.equal(utils.getMonthGridDates(2026, 11).length, 35)
  const december = utils.getMonthGridDates(2026, 11, 'sunday', 6)
  assert.equal(december.length, 42)
  assert.equal(december[35].iso, '2027-01-03')
  assert.equal(december[41].iso, '2027-01-09')
  assert.ok(december.slice(35).every((day: { inMonth: boolean }) => !day.inMonth))
  assert.equal(utils.getMonthGridDates(2026, 11, 'monday', 6)[35].iso, '2027-01-04')
  assert.deepEqual(utils.getMonthGridDates(2027, 0, 'sunday', 6), utils.getMonthGridDates(2027, 0))
})
