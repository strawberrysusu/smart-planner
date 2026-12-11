import { estimateSpoons, labelColorKey, labelIcon, labelLayer } from './calendarConfig'
import type { CalendarEvent } from '../types/calendar'
import type { ScheduleDetails } from '../../types'
import { minutesToTime, safeMeetingUrl, timeToMinutes } from '../utils/calendarUtils'

// 서버가 준 일정·라벨을 heart-calendar 모양(CalendarEvent)으로 옮기는 도구.
// 내 캘린더(PlannerApp)와 팀 달력(TeamPage)이 같은 규칙으로 색·아이콘·스푼을 고르도록 한 곳에 둔다.

// 서버 일정과 팀 일정이 같이 쓸 수 있는 최소 모양
export type EventSource = ScheduleDetails & {
  id?: number | null
  date: string
  endDate?: string | null
  startTime: string
  endTime: string | null
  title: string
  privateToMe: boolean
  remindMinutes?: number | null
}

// 날짜 하나에 붙은 라벨 (없으면 undefined)
export function labelOn(
  labels: { id: number; name: string; color: string }[],
  dayLabels: { date: string; labelId: number }[],
  date: string
) {
  const dayLabel = dayLabels.find((d) => d.date === date)
  return dayLabel ? labels.find((l) => l.id === dayLabel.labelId) : undefined
}

// 일정 하나를 화면 모양으로. endTime 이 없으면 시작 + 1시간으로 채운다.
// 예전 브라우저 메모는 계정 메모와 분리해, 개인 보기에서만 명시적으로 가져올 수 있다.
export function makeEvent(
  schedule: EventSource,
  label: { id: number; color: string } | undefined,
  memberId: string,
  notes: Record<string, string>,
  eventId: string
): CalendarEvent {
  const isAllDay = schedule.startTime === '00:00' && schedule.endTime === '23:59'
  const endTime = schedule.endTime ?? minutesToTime(timeToMinutes(schedule.startTime) + 60)
  const hidden = schedule.id === null || schedule.id === undefined
  const dayColor = label?.color ?? 'gray'
  const eventColor = hidden ? undefined : schedule.eventColor || undefined
  const local = !hidden && eventId === 's-' + schedule.id ? notes['personal:' + schedule.id] : undefined
  const themeLayer = labelLayer(dayColor)
  return {
    id: eventId,
    title: schedule.title,
    date: schedule.date,
    endDate: schedule.endDate ?? null,
    sourceEndTime: schedule.endTime,
    startTime: schedule.startTime,
    endTime,
    isAllDay,
    layer: themeLayer,
    calendarId: label ? String(label.id) : 'none',
    colorLabel: labelColorKey(eventColor ?? dayColor),
    members: [memberId],
    spoons: estimateSpoons(themeLayer, schedule.startTime, schedule.endTime ?? '', isAllDay, schedule.date, schedule.endDate),
    icon: label ? labelIcon(dayColor) : 'event',
    notes: hidden ? '' : schedule.memo ?? '',
    legacyLocalNote: typeof local === 'string' ? local : undefined,
    memoShared: !hidden && Boolean(schedule.memoShared),
    address: hidden ? '' : schedule.address ?? '',
    meetingUrl: hidden ? '' : safeMeetingUrl(schedule.meetingUrl),
    eventColor,
    privateToMe: schedule.privateToMe,
    remindMinutes: schedule.remindMinutes ?? null,
  }
}
