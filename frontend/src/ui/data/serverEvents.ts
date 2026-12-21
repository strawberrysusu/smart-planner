// 이 파일 한눈에 보기: serverEvents.ts
// 서버 응답 한 건이 달력에 보이는 일정으로 바뀌는 곳이에요. 여기서는 서버에 새 요청을 보내지 않아요.
// PlannerApp.tsx와 TeamPage.tsx가 받아 둔 날짜·라벨·일정 정보를 넣어 줘요.
// 예를 들어 12일에 '수업'이라는 파란 라벨을 달았다고 해 볼게요.
// ① labelOn이 12일에 연결한 라벨 번호로 '수업'을 찾아요.
// ② makeEvent가 그 라벨과 일정 한 건을 받아 달력용 값(CalendarEvent)을 돌려줘요.
// ③ MonthView.tsx와 WeekTimeGrid.tsx 등에서 그 결과로 제목과 색을 그려요.
//
// 중괄호로 묶은 이름과 값의 모음을 객체라고 해요. schedule.title은 일정 객체 안의 제목을 읽어요.
// import type은 값의 모양만 빌려오고, import로 가져온 함수는 아래에서 실제로 실행해요.

import { isAllDaySchedule } from '../../allDay'
import { OTHER_ID } from '../../dayLabelChoices'
import { trPreset } from '../../i18n'
import { categoryFromLabel, estimateSpoons, labelColorKey, labelIcon, labelLayer } from './calendarConfig'
import type { CalendarCategoryConfig, CalendarEvent } from '../types/calendar'
import type { DayLabel, Label, MemberMonth, OccurrenceLabel, ScheduleDetails } from '../../types'
import { minutesToTime, safeMeetingUrl, timeToMinutes } from '../utils/calendarUtils'

// 서버가 준 일정·라벨을 heart-calendar 모양(CalendarEvent)으로 옮기는 도구.
// 내 캘린더(PlannerApp)와 팀 달력(TeamPage)이 같은 규칙으로 색·아이콘·스푼을 고르도록 한 곳에 둔다.

// 서버 일정과 팀 일정이 같이 쓸 수 있는 최소 모양
// &는 양쪽의 조건을 모두 만족한다는 뜻이에요. ScheduleDetails의 메모·장소 등도 가져올 수 있어요.
// 예를 들어 id?는 이 칸을 빼도 된다는 뜻이고 number | null은 숫자 또는 값 없음이에요.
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
  completed?: boolean
  spoonReward?: number
}

const OTHER_LABEL: Label = { id: OTHER_ID, name: '기타', color: 'gray' }

// '기타'(-1)는 목록에 없는 날에도 날짜 기록만으로 이름과 색을 정할 수 있어요.
function customDayLabel(day: DayLabel, base?: Label) {
  const name = day.customName?.trim()
  const color = day.customColor?.trim()
  if (!name && !color) return undefined
  return {
    id: day.labelId,
    // 직접 적은 이름은 그대로, 이름 없이 색만 바꿨다면 원래 라벨 이름을 고른 언어로 보여 줘요.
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

// 날짜 목록을 받으면 일정이 없는 날에도 배지를 보여 줘요. 빈 배열은 필터로 모두 숨긴 경우예요.
// 목록이 없을 때만 일정의 시작일로 보충해요. 여러 날에 걸쳐도 다음 날로 라벨을 복사하지 않아요.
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

// 일정 하나를 화면 모양으로. endTime 이 없으면 시작 + 1시간으로 채운다.
// 예전 메모를 넘기는 경우도 다루지만, 현재 화면은 작성자를 모르는 옛 자료를 읽지 않고 빈 표 {}를 넘겨요.
// notes는 'personal:17' 같은 글자로 옛 메모를 찾는 표예요. Record<string, string>은 표의 열쇠와 값이 모두 글자라는 뜻이에요.
// eventId는 달력에서 구별할 이름, memberId는 누구의 일정인지 필터에서 쓸 번호예요.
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
  // ?? 뒤의 계산은 앞이 null 또는 undefined일 때만 해요. 09:00에 시작하면 10:00 칸까지 그릴 수 있어요.
  // minutesToTime은 늦은 시각을 23:55까지로 제한해요. 그날에 차지하는 구간은 eventDay.ts가 따로 정해요.
  const endTime = schedule.endTime ?? minutesToTime(timeToMinutes(schedule.startTime) + 60)
  // 팀에서 구체적인 정보가 가려진 일정은 원래 번호를 알 수 없어요. 제목에는 서버가 공개한 문구를 그대로 써요.
  // ?.는 라벨이 없을 때 color를 읽다가 멈추지 않게 해요. 빈 일정 색은 || 뒤의 undefined로 처리해요.
  const hidden = schedule.id === null || schedule.id === undefined
  // 개인 라벨이 실수로 팀 카드에 넘어와도 이름, 색, 아이콘, 부담 계산에 남기지 않아요.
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
  // 본인 달력의 's-17'처럼 원본 번호가 맞아야 예전 메모를 찾아요. 같은 숫자가 들어간 팀 카드에 붙지 않게 해요.
  const local = personal ? notes['personal:' + schedule.id] : undefined
  const themeLayer = labelLayer(dayColor)
  // 새 객체를 만들어 돌려줘요. 예를 들어 아래의 endTime, 한 단어는 endTime: endTime, 과 같은 뜻이에요.
  return {
    id: eventId,
    ...(occurrenceLabel !== undefined && { occurrenceLabel }),
    // 팀원의 비공개 일정은 서버가 제목 대신 '비공개 일정'을 보내요.
    title: hidden ? trPreset(schedule.title) : schedule.title,
    date: schedule.date,
    endDate: schedule.endDate ?? null,
    // 원래 종료 미정이던 일정을 수정할 때 임의로 1시간짜리로 저장하지 않도록 원본도 따로 보관해요.
    sourceEndTime: schedule.endTime,
    startTime: schedule.startTime,
    endTime,
    isAllDay,
    // 부담 계산과 필터 분류에는 날짜 라벨을 쓰고, 카드 색은 개별 일정 색이 있으면 그쪽을 우선해요.
    layer: themeLayer,
    calendarId: label ? String(label.id) : 'none',
    ...(label?.isCustom && { customLabelName: label.name, customLabelColor: dayColor }),
    colorLabel: labelColorKey(eventColor ?? dayColor),
    members: [memberId],
    spoons: estimateSpoons(themeLayer, schedule.startTime, schedule.endTime ?? '', isAllDay, schedule.date, schedule.endDate),
    icon: label ? labelIcon(dayColor) : 'event',
    // 가려진 카드에는 메모·주소·회의 링크가 붙지 않아요. 회의 링크는 safeMeetingUrl이 형식도 확인해요.
    // 예전 메모는 별도 칸에 두어 계정 메모로 복사할지 EventModal에서 직접 고를 수 있어요.
    notes: hidden ? '' : schedule.memo ?? '',
    legacyLocalNote: typeof local === 'string' ? local : undefined,
    memoShared: !hidden && Boolean(schedule.memoShared),
    address: hidden ? '' : schedule.address ?? '',
    meetingUrl: hidden ? '' : safeMeetingUrl(schedule.meetingUrl),
    eventColor,
    privateToMe: schedule.privateToMe,
    remindMinutes: schedule.remindMinutes ?? null,
    ...(personal && { completed: schedule.completed, spoonReward: schedule.spoonReward }),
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
      const key = schedule.id === null ? `hidden-${schedule.date}-${schedule.startTime}-${position}` : String(schedule.id)
      list.push(makeEvent(schedule, undefined, String(member.userId), {}, `t-${member.userId}-${key}`))
    }
  }
  return list
}
