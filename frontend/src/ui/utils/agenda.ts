import { buildMonthCells } from '../../dates.ts'
import type { CalendarEvent } from '../types/calendar.ts'
import { originalEndTime, slicesForDay, type EventDaySlice } from './eventDay.ts'

// 긴 일정도 지금 보는 달만 펼쳐요. 날짜별 행은 여러 개여도 상단 건수는 원본 한 건이에요.
export function monthAgenda(events: readonly CalendarEvent[], month: string) {
  const [year, number] = month.split('-').map(Number)
  const ids = new Set<string>()
  const days: { iso: string; slices: EventDaySlice[] }[] = []
  for (const cell of buildMonthCells(year, number - 1)) {
    if (!cell.inMonth) continue
    const slices = slicesForDay(events, cell.key)
    if (!slices.length) continue
    for (const { event } of slices) ids.add(event.id)
    days.push({ iso: cell.key, slices })
  }
  return { days, count: ids.size }
}

// 오늘은 아직 시작하지 않은 시간 약속을 찾아요. 다른 날짜를 골랐다면 그날 첫 일정부터 봐요.
export function nextAgendaSlice(days: ReturnType<typeof monthAgenda>['days'], selected: string, today: string, minute: number) {
  for (const { iso, slices } of days) {
    if (iso < selected) continue
    if (selected !== today) return slices[0]
    // 이미 시작한 기간 일정을 내일 0시에 새로 시작하는 약속으로 다시 추천하지 않아요.
    const next = slices.find(slice => slice.event.date === iso &&
      (iso > today || (!slice.event.isAllDay && slice.startMinute > minute)))
    if (next) return next
  }
}

// 종료 미정의 한 시간짜리 임시 구간을 실제 진행 시간으로 안내하지 않아요.
export function agendaInProgress(slice: EventDaySlice, today: string, minute: number) {
  return slice.date === today && !slice.event.isAllDay && !!originalEndTime(slice.event)
    && slice.startMinute <= minute && minute < slice.endMinute
}
