import { seoulToday } from './koreaTime.ts'
import { weekStartOffset, type WeekStartDay } from './weekStart.ts'
import { tr, weekdayLabel } from './i18n.ts'

function pad(n: number) {
  return String(n).padStart(2, '0')
}

function utcKey(date: Date) {
  return `${date.getUTCFullYear()}-${pad(date.getUTCMonth() + 1)}-${pad(date.getUTCDate())}`
}

function utcDate(year: number, month: number, day: number) {
  return new Date(Date.UTC(year, month, day))
}

export function todayKey(now: Date = new Date()) {
  return seoulToday(now)
}

export function monthKey(year: number, month: number) {
  return `${year}-${pad(month + 1)}`
}

export function addDays(key: string, days: number) {
  const [y, m, d] = key.split('-').map(Number)
  return utcKey(utcDate(y, m - 1, d + days))
}

export function koreanDate(key: string) {
  const [y, m, d] = key.split('-').map(Number)
  return tr('{0}월 {1}일 {2}요일', m, d, weekdayLabel(utcDate(y, m - 1, d).getUTCDay()))
}

export function shortDateTime(text: string) {
  const [date, time] = text.split(' ')
  const [, m, d] = date.split('-').map(Number)
  return tr('{0}월 {1}일 {2}', m, d, time)
}

export type Cell = {
  key: string
  day: number
  inMonth: boolean
}

export function buildMonthCells(year: number, month: number, weekStartsOn: WeekStartDay = 'sunday'): Cell[] {
  const startOffset = (utcDate(year, month, 1).getUTCDay() - weekStartOffset(weekStartsOn) + 7) % 7
  const daysInMonth = utcDate(year, month + 1, 0).getUTCDate()
  const total = Math.ceil((startOffset + daysInMonth) / 7) * 7

  const cells: Cell[] = []
  for (let i = 0; i < total; i++) {
    const date = utcDate(year, month, 1 - startOffset + i)
    cells.push({ key: utcKey(date), day: date.getUTCDate(), inMonth: date.getUTCMonth() === month })
  }
  return cells
}

export function sortByTime<T extends { date: string; startTime: string }>(list: T[]) {
  return [...list].sort((a, b) =>
    a.date === b.date ? a.startTime.localeCompare(b.startTime) : a.date.localeCompare(b.date),
  )
}
