import { useMemo } from 'react'
import type { User } from './api'
import { calendarLabels } from './dayLabelChoices'
import { tr, trPreset } from './i18n'
import type { SettingsLanguage, TimeZoneId } from './settingsPreferences'
import type { MonthData, Team, TeamMonth } from './types'
import { calendarFilters, categoryFromLabel, memberFromUser } from './ui/data/calendarConfig'
import { isWalkSlot, labelOn, makeEvent, teamCategories, teamCategoryId, teamEvents } from './ui/data/serverEvents'
import type {
  CalendarCategoryConfig,
  CalendarEvent,
  EnergyLayer,
  MemberConfig,
  TaskItem,
} from './ui/types/calendar'
import { displayEventInZone, storageDateForWalk } from './ui/utils/calendarTimeZone'
import {
  calculateDaySpoons,
  eventsForDay,
  eventSliceOnDay,
  filterCalendarEvents,
  setCalendarConfig,
} from './ui/utils/calendarUtils'

type CalendarScope = 'personal' | 'team'

type Options = {
  me: User
  scope: CalendarScope
  month: string
  selectedDate: string
  language: SettingsLanguage
  timeZone: TimeZoneId
  personal: MonthData | null
  sharedMonth: TeamMonth | null
  team: Team | null | undefined
  teamMonth: TeamMonth | null
  visibleLayers: Record<EnergyLayer, boolean>
  calendarChoices: Record<string, boolean>
  memberChoices: Record<string, boolean>
  showHolidays: boolean
  showMyEvents: boolean
  showTeamEvents: boolean
  rightPanelOpen: boolean
  fromSearch: boolean
  selectedEventId: string | null
  dailyCapacity: number
  tasks: TaskItem[]
}

export function useCalendarView({
  me, scope, month, selectedDate, language, timeZone, personal, sharedMonth, team, teamMonth,
  visibleLayers, calendarChoices, memberChoices, showHolidays, showMyEvents, showTeamEvents,
  rightPanelOpen, fromSearch, selectedEventId, dailyCapacity, tasks,
}: Options) {
  const personalCategories = useMemo<CalendarCategoryConfig[]>(
    () => calendarLabels(personal).labels.map(categoryFromLabel),
    // oxlint-disable-next-line react-hooks/exhaustive-deps
    [personal, language]
  )

  const choices = useMemo(() => calendarLabels(personal), [personal])
  const categories = useMemo<CalendarCategoryConfig[]>(() => {
    if (scope === 'team') return teamMonth ? calendarFilters(teamCategories(teamMonth.members)) : []
    return calendarFilters(choices.labels.map(categoryFromLabel))
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [scope, choices, teamMonth, language])

  const members = useMemo<MemberConfig[]>(() => {
    if (scope === 'team' && team) {
      return team.members.map((member, index) => memberFromUser(member, index, member.id === me.id))
    }
    return [memberFromUser(me, 0, true)]
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [scope, team, me, language])

  // 팀 일정에는 개인 라벨이 붙지 않아 모두 '라벨 없음'이다. 내 달력에서 이 표시를 껐어도 팀 일정을 숨기지 않는다.
  const activeCalendars = useMemo(() => Object.fromEntries(
    categories.map(({ id }) => [id, (scope === 'team' && id === 'none') || (calendarChoices[id] ?? true)]),
  ), [categories, calendarChoices, scope])
  const visibleDayLabels = useMemo(() => scope === 'personal'
    ? choices.dayLabels.filter(d => activeCalendars[String(d.labelId)]) : [], [scope, choices, activeCalendars])
  const activeMembers = useMemo(() => Object.fromEntries(
    members.map(({ id }) => [id, scope === 'personal' || memberChoices[id] !== false]),
  ), [members, memberChoices, scope])

  setCalendarConfig(categories, members)

  const storedEvents = useMemo<CalendarEvent[]>(() => {
    if (scope === 'team') return teamEvents(teamMonth?.members ?? [])
    if (!personal) return []
    const mine = personal.schedules.map((schedule) => {
      const label = labelOn(choices.labels, choices.dayLabels, schedule.date)
      return makeEvent(schedule, label, String(me.id), {}, `s-${schedule.id}`, choices.normalizeLabelId, choices.labels)
    })
    // 't-' 로 시작하는 일정은 화면에서 고치거나 지울 수 없다. 부담 스푼에는 더하지 않는다.
    const meetings = (personal.meetings ?? []).map((meeting) => ({
      ...makeEvent({
        id: null, date: meeting.date, endDate: meeting.endDate, startTime: meeting.start.slice(0, 5),
        endTime: meeting.end?.slice(0, 5) ?? null, allDay: meeting.allDay, title: '', privateToMe: false,
      }, undefined, String(me.id), {}, `t-meeting-${meeting.id}`),
      title: tr('{0}님의 모임', meeting.host),
      spoons: 0,
    }))
    return [...mine, ...meetings]
  // oxlint-disable-next-line react-hooks/exhaustive-deps
  }, [scope, teamMonth, personal, choices, me.id, language])

  const events = useMemo(() => storedEvents.map(ev => displayEventInZone(ev, timeZone)), [storedEvents, timeZone])

  const scopedEvents = useMemo(() => {
    if (scope !== 'team') return events
    return events.filter((ev) => {
      const isMine = ev.members?.includes(String(me.id)) ?? false
      return isMine ? showMyEvents : showTeamEvents
    })
  }, [events, scope, showMyEvents, showTeamEvents, me.id])

  const { myEventCount, teamEventCount } = useMemo(() => {
    const counts = { myEventCount: 0, teamEventCount: 0 }
    if (scope !== 'team' || sharedMonth?.month !== month || sharedMonth.teamId !== team?.id) return counts
    for (const member of sharedMonth.members) {
      const ids = new Set<number>()
      for (const { id } of member.schedules) {
        if (id !== null && ids.has(id)) continue
        if (id !== null) ids.add(id)
        if (member.userId === me.id) counts.myEventCount++
        else counts.teamEventCount++
      }
    }
    return counts
  }, [scope, sharedMonth, month, team?.id, me.id])

  const filteredEvents = useMemo(() => {
    const visible = filterCalendarEvents(scopedEvents, {
      visibleLayers, activeCalendars, activeMembers, showHolidays,
    })
    if (!rightPanelOpen || !fromSearch || !selectedEventId) return visible
    const match = events.find(ev => (ev.id === selectedEventId ||
      (selectedEventId.endsWith('-') && ev.id.startsWith(selectedEventId))) && eventSliceOnDay(ev, selectedDate))
    return match && !visible.includes(match) ? [...visible, match] : visible
  }, [scopedEvents, visibleLayers, activeCalendars, activeMembers, showHolidays,
    rightPanelOpen, fromSearch, selectedEventId, events, selectedDate])

  const selectedDaySummary = useMemo(
    // 팀 화면은 내 할 일을 표시하지 않으므로 하루 부담에도 더하지 않는다.
    () => calculateDaySpoons(filteredEvents, selectedDate, dailyCapacity, scope === 'team' ? [] : tasks),
    [filteredEvents, selectedDate, dailyCapacity, scope, tasks]
  )
  const selectedDayEvents = useMemo(
    () => eventsForDay(filteredEvents, selectedDate),
    [filteredEvents, selectedDate]
  )
  const selectedEvent = useMemo(
    () => filteredEvents.find((ev) => ev.id === selectedEventId) ?? null,
    [filteredEvents, selectedEventId]
  )

  const dayLabelId = useMemo(() => {
    if (scope !== 'personal' || !personal) return null
    const found = choices.dayLabels.find((d) => d.date === selectedDate)
    return found ? String(found.labelId) : null
  }, [scope, personal, choices, selectedDate])

  const teamDayLabels = useMemo(() => {
    if (scope !== 'team' || !teamMonth) return []
    return teamMonth.members
      .filter((member) => (member.userId === me.id ? showMyEvents : showTeamEvents)
        && activeMembers[String(member.userId)] !== false)
      .filter((member) => {
        const label = labelOn(member.labels, member.dayLabels, selectedDate, 'team')
        return !label || activeCalendars[teamCategoryId(label)] !== false
      })
      .map((member) => {
        const label = labelOn(member.labels, member.dayLabels, selectedDate, 'team')
        const category = label ? categories.find((c) => c.id === teamCategoryId(label)) : undefined
        const config = members.find((m) => m.id === String(member.userId))
        return {
          userId: member.userId,
          name: member.nickname,
          label: label ? (category?.label ?? trPreset(label.name)) : null,
          swatchClass: category?.swatchClass ?? '',
          avatarText: config?.avatarText,
          badgeClass: config?.badgeClass ?? '',
        }
      })
  }, [scope, teamMonth, selectedDate, categories, activeCalendars, activeMembers, members, me.id, showMyEvents, showTeamEvents])

  const walkDate = storageDateForWalk(selectedDate, timeZone)
  const hasWalk = scope === 'personal' && storedEvents.some(event => event.date === walkDate && isWalkSlot(event))

  return {
    personalCategories, choices, categories, members,
    activeCalendars, visibleDayLabels, activeMembers,
    storedEvents, events, myEventCount, teamEventCount,
    filteredEvents, selectedDaySummary, selectedDayEvents, selectedEvent,
    dayLabelId, teamDayLabels, walkDate, hasWalk,
  }
}
