import { OTHER_ID } from '../../dayLabelChoices'
import { trPreset } from '../../i18n'
import { categoryFromLabel, estimateSpoons, labelColorKey, labelIcon, labelLayer } from './calendarConfig'
import type { CalendarCategoryConfig, CalendarEvent } from '../types/calendar'
import type { DayLabel, Label, MemberMonth, OccurrenceLabel, ScheduleDetails, TeamSchedule } from '../../types'
import { minutesToTime, safeMeetingUrl, timeToMinutes } from '../utils/calendarUtils'

export type EventSource = ScheduleDetails & {
  occurrenceLabel?: OccurrenceLabel | null
  recurring?: boolean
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

// 팀 달력의 일정 라벨. 일정에 따로 정한 라벨이 먼저이고, 없거나 지워졌으면 시작 날짜의 라벨을 따라가요.
export function labelForTeam(member: Pick<MemberMonth, 'labels' | 'dayLabels'>, schedule: Pick<TeamSchedule, 'date' | 'labelId'>) {
  if (schedule.labelId === OTHER_ID) return OTHER_LABEL
  return member.labels.find((l) => l.id === schedule.labelId) ?? labelOn(member.labels, member.dayLabels, schedule.date, 'team')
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
  normalizeLabelId?: (id: number) => number,
  labels?: Label[]
): CalendarEvent {
  const isAllDay = schedule.startTime === '00:00' && schedule.endTime === '23:59'
  const endTime = schedule.endTime ?? minutesToTime(timeToMinutes(schedule.startTime) + 60)
  const hidden = schedule.id === null || schedule.id === undefined
  const personal = !hidden && eventId === 's-' + schedule.id
  const sourceLabel = personal ? schedule.occurrenceLabel : undefined
  let occurrenceLabel = sourceLabel && normalizeLabelId
    ? { ...sourceLabel, labelId: normalizeLabelId(sourceLabel.labelId) }
    : sourceLabel
  // 반복하지 않는 일정은 내 라벨 목록의 지금 이름과 색을 써요. 라벨을 지웠다면 다시 시작 날짜의 라벨을 따라가요.
  // 반복 회차는 저장할 때의 이름과 색을 그대로 써요.
  if (occurrenceLabel && labels && !schedule.recurring && occurrenceLabel.labelId !== OTHER_ID) {
    const id = occurrenceLabel.labelId
    const live = labels.find((l) => l.id === id)
    occurrenceLabel = live ? { labelId: id, customName: trPreset(live.name), customColor: live.color } : null
    if (live) label = live
  } else if (occurrenceLabel) {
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

export function teamCategories(members: MemberMonth[]) {
  const seen = new Set<number>()
  const list: CalendarCategoryConfig[] = []
  for (const member of members) {
    for (const label of member.labels) {
      if (seen.has(label.id)) continue
      seen.add(label.id)
      list.push(categoryFromLabel(label))
    }
  }
  return list
}

export function teamEvents(members: MemberMonth[]) {
  const list: CalendarEvent[] = []
  for (const member of members) {
    for (const [position, schedule] of member.schedules.entries()) {
      const label = labelForTeam(member, schedule)
      const key = schedule.id === null ? `hidden-${schedule.date}-${schedule.startTime}-${position}` : String(schedule.id)
      list.push(makeEvent(schedule, label, String(member.userId), {}, `t-${member.userId}-${key}`))
    }
  }
  return list
}
