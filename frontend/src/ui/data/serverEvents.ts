import { OTHER_ID } from '../../dayLabelChoices'
import { trPreset } from '../../i18n'
import { categoryFromLabel, estimateSpoons, labelColorKey, labelIcon, labelLayer } from './calendarConfig'
import type { CalendarCategoryConfig, CalendarEvent } from '../types/calendar'
import type { DayLabel, Label, MemberMonth, OccurrenceLabel, ScheduleDetails } from '../../types'
import { minutesToTime, safeMeetingUrl, timeToMinutes } from '../utils/calendarUtils'

export type EventSource = ScheduleDetails & {
  occurrenceLabel?: OccurrenceLabel | null
  id?: number | null
  date: string
  endDate?: string | null
  startTime: string
  endTime: string | null
  title: string
  privateToMe: boolean
  remindMinutes?: number | null
}

const OTHER_LABEL: Label = { id: OTHER_ID, name: '기타', color: 'gray' }

function customDayLabel(day: DayLabel, base?: Label) {
  const name = day.customName?.trim()
  const color = day.customColor?.trim()
  if (!name && !color) return undefined
  return {
    id: day.labelId,
    name: name || trPreset(base?.name || OTHER_LABEL.name),
    color: color || base?.color || OTHER_LABEL.color,
    isCustom: true,
  }
}

export function labelOn(
  labels: Label[],
  dayLabels: DayLabel[],
  date: string,
  scope: 'personal' | 'team' = 'personal'
): (Label & { isCustom?: boolean }) | undefined {
  const day = dayLabels.find((d) => d.date === date)
  if (!day) return undefined
  const base = labels.find((l) => l.id === day.labelId) ?? (day.labelId === OTHER_ID ? OTHER_LABEL : undefined)
  if (scope === 'team') return day.labelId === OTHER_ID ? OTHER_LABEL : base
  return base && (customDayLabel(day, base) ?? base)
}

export function customLabelsByDate(events: CalendarEvent[], dayLabels?: DayLabel[]) {
  const badges = new Map<string, Pick<Label, 'name' | 'color'>>()
  if (dayLabels) {
    for (const day of dayLabels) {
      const custom = customDayLabel(day)
      if (custom) badges.set(day.date, custom)
    }
  } else {
    for (const ev of events) {
      if (!ev.occurrenceLabel && ev.customLabelName) badges.set(ev.date, { name: ev.customLabelName, color: ev.customLabelColor ?? 'gray' })
    }
  }
  return badges
}

export function makeEvent(
  schedule: EventSource,
  label: { id: number; color: string; name?: string; isCustom?: boolean } | undefined,
  memberId: string,
  notes: Record<string, string>,
  eventId: string,
  normalizeLabelId?: (id: number) => number
): CalendarEvent {
  const isAllDay = schedule.startTime === '00:00' && schedule.endTime === '23:59'
  const endTime = schedule.endTime ?? minutesToTime(timeToMinutes(schedule.startTime) + 60)
  const hidden = schedule.id === null || schedule.id === undefined
  const personal = !hidden && eventId === 's-' + schedule.id
  const sourceLabel = personal ? schedule.occurrenceLabel : undefined
  const occurrenceLabel = sourceLabel && normalizeLabelId
    ? { ...sourceLabel, labelId: normalizeLabelId(sourceLabel.labelId) }
    : sourceLabel
  if (occurrenceLabel) {
    const { labelId, customName, customColor } = occurrenceLabel
    label = { id: labelId, name: customName, color: customColor, isCustom: true }
  }
  if (!personal && (label?.isCustom || label?.id === OTHER_ID)) {
    label = label.id === OTHER_ID ? OTHER_LABEL : undefined
  }
  const dayColor = label?.color ?? 'gray'
  const eventColor = hidden ? undefined : schedule.eventColor || undefined
  const local = personal ? notes['personal:' + schedule.id] : undefined
  const themeLayer = labelLayer(dayColor)
  return {
    id: eventId,
    ...(occurrenceLabel !== undefined && { occurrenceLabel }),
    title: hidden ? trPreset(schedule.title) : schedule.title,
    date: schedule.date,
    endDate: schedule.endDate ?? null,
    sourceEndTime: schedule.endTime,
    startTime: schedule.startTime,
    endTime,
    isAllDay,
    layer: themeLayer,
    calendarId: label ? String(label.id) : 'none',
    ...(label?.isCustom && { customLabelName: label.name, customLabelColor: dayColor }),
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

// 팀 달력에서는 회원마다 복사된 라벨을 이름으로 묶어 같은 라벨로 보고 켜고 끈다.
// id는 회원마다 다르므로 이름 기준의 별도 키를 쓴다.
export function teamCategoryId(label: Pick<Label, 'name'>) {
  return `team:${label.name.trim().toLowerCase()}`
}

export function teamCategories(members: MemberMonth[]) {
  const seen = new Set<string>()
  const list: CalendarCategoryConfig[] = []
  for (const member of members) {
    for (const label of member.labels) {
      const id = teamCategoryId(label)
      if (seen.has(id)) continue
      seen.add(id)
      list.push({ ...categoryFromLabel(label), id })
    }
  }
  return list
}

export function teamEvents(members: MemberMonth[]) {
  const canonical = new Map<string, Label>()
  for (const member of members) {
    for (const label of member.labels) {
      const id = teamCategoryId(label)
      if (!canonical.has(id)) canonical.set(id, label)
    }
  }
  const list: CalendarEvent[] = []
  for (const member of members) {
    for (const [position, schedule] of member.schedules.entries()) {
      const own = labelOn(member.labels, member.dayLabels, schedule.date, 'team')
      const label = own ? canonical.get(teamCategoryId(own)) ?? own : undefined
      const key = schedule.id === null ? `hidden-${schedule.date}-${schedule.startTime}-${position}` : String(schedule.id)
      const event = makeEvent(schedule, label, String(member.userId), {}, `t-${member.userId}-${key}`)
      if (label) event.calendarId = teamCategoryId(label)
      list.push(event)
    }
  }
  return list
}
