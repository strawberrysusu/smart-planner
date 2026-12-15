import { buildMonthCells } from '../../dates.ts'
import type { CalendarEvent } from '../types/calendar.ts'
import { originalEndTime, slicesForDay, type EventDaySlice } from './eventDay.ts'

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

export function nextAgendaSlice(days: ReturnType<typeof monthAgenda>['days'], selected: string, today: string, minute: number) {
  for (const { iso, slices } of days) {
    if (iso < selected) continue
    if (selected !== today) return slices[0]
    const next = slices.find(slice => slice.event.date === iso &&
      (iso > today || (!slice.event.isAllDay && slice.startMinute > minute)))
    if (next) return next
  }
}

export function agendaInProgress(slice: EventDaySlice, today: string, minute: number) {
  return slice.date === today && !slice.event.isAllDay && !!originalEndTime(slice.event)
    && slice.startMinute <= minute && minute < slice.endMinute
}
