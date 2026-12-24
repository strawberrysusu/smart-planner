import { isAllDaySchedule } from '../../allDay'
import { OTHER_ID } from '../../dayLabelChoices'
import { inAllLanguages, trPreset } from '../../i18n'
import { categoryFromLabel, estimateSpoons, labelColorKey, labelIcon, labelLayer } from './calendarConfig'
import type { CalendarCategoryConfig, CalendarEvent } from '../types/calendar'
import type { DayLabel, Label, MemberMonth, OccurrenceLabel, ScheduleDetails } from '../../types'
import { minutesToTime, safeMeetingUrl, timeToMinutes } from '../utils/calendarUtils'

export type EventSource = ScheduleDetails & {
  suggestedWalk?: boolean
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
  completed?: boolean
  spoonReward?: number
  teamIds?: number[]
}

const OTHER_LABEL: Label = { id: OTHER_ID, name: '기타', color: 'gray' }

export function isWalkSlot(event: Pick<EventSource, 'title' | 'startTime' | 'endTime'>) {
  return event.startTime === '15:30' && event.endTime === '15:50' &&
    inAllLanguages('20분 리프레시 산책').includes(event.title)
}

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
  if (scope === 'team') return labelForTeam({ labels, dayLabels }, { date })
  const day = dayLabels.find((d) => d.date === date)
  if (!day) return undefined
  const base = labels.find((l) => l.id === day.labelId) ?? (day.labelId === OTHER_ID ? OTHER_LABEL : undefined)
  return base && (customDayLabel(day, base) ?? base)
}

export function labelForTeam(member: Pick<MemberMonth, 'labels' | 'dayLabels'>, day: { date: string; labelId?: number }) {
  const find = (id?: number) => id === OTHER_ID ? OTHER_LABEL : member.labels.find(l => l.id === id)
  return (day.labelId && find(day.labelId)) || find(member.dayLabels.find(d => d.date === day.date)?.labelId)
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
  const isAllDay = isAllDaySchedule(schedule)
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
  // 제안으로 추가한 산책만 고정 회복량을 쓴다. 사용자가 다른 일정으로 고치면 일반 계산을 따른다.
  const walk = personal && schedule.suggestedWalk && !occurrenceLabel && !isAllDay &&
    (!schedule.endDate || schedule.endDate === schedule.date) && isWalkSlot(schedule)
  const themeLayer = walk ? 'recovery' : labelLayer(dayColor)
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
    spoons: walk ? -1.5 : estimateSpoons(themeLayer, schedule.startTime, schedule.endTime ?? '', isAllDay, schedule.date, schedule.endDate),
    icon: label ? labelIcon(dayColor) : 'event',
    notes: hidden ? '' : schedule.memo ?? '',
    legacyLocalNote: typeof local === 'string' ? local : undefined,
    memoShared: !hidden && Boolean(schedule.memoShared),
    address: hidden ? '' : schedule.address ?? '',
    meetingUrl: hidden ? '' : safeMeetingUrl(schedule.meetingUrl),
    ...(personal && schedule.important && { important: true }),
    eventColor,
    privateToMe: schedule.privateToMe,
    remindMinutes: schedule.remindMinutes ?? null,
    ...(personal && { completed: schedule.completed, spoonReward: schedule.spoonReward }),
    ...(personal && schedule.teamIds && { teamIds: schedule.teamIds }),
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
    const shared = new Set(member.dayLabels.map(day => day.labelId))
    for (const label of member.labels) {
      if (!shared.has(label.id)) continue
      const id = teamCategoryId(label)
      if (seen.has(id)) continue
      seen.add(id)
      list.push({ ...categoryFromLabel(label), id })
    }
  }
  return list
}

export function teamEvents(members: MemberMonth[]) {
  const list: CalendarEvent[] = []
  for (const member of members) {
    for (const [position, schedule] of member.schedules.entries()) {
      // "나만 보기" 일정은 팀 달력에 표시하지 않는다. 서버도 보내지 않지만 예전 응답도 막는다.
      if (schedule.privateToMe) continue
      const key = schedule.id === null ? `hidden-${schedule.date}-${schedule.startTime}-${position}` : String(schedule.id)
      list.push(makeEvent(schedule, undefined, String(member.userId), {}, `t-${member.userId}-${key}`))
    }
  }
  return list
}
