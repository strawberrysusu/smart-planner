import { useMemo } from 'react'
import type { User } from './api'
import { calendarLabels } from './dayLabelChoices'
import { inAllLanguages, trPreset } from './i18n'
import type { SettingsLanguage, TimeZoneId } from './settingsPreferences'
import type { MonthData, Team, TeamMonth } from './types'
import { calendarFilters, categoryFromLabel, memberFromUser } from './ui/data/calendarConfig'
import { labelOn, makeEvent } from './ui/data/serverEvents'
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
  calculateWeekSpoons,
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
  weekDates: string[]
  dailyCapacity: number
  tasks: TaskItem[]
}

export function useCalendarView({
  me, scope, month, selectedDate, language, timeZone, personal, sharedMonth, team, teamMonth,
  visibleLayers, calendarChoices, memberChoices, showHolidays, showMyEvents, showTeamEvents,
  rightPanelOpen, fromSearch, selectedEventId, weekDates, dailyCapacity, tasks,
}: Options) {
  const personalCategories = useMemo<CalendarCategoryConfig[]>(
    () => calendarLabels(personal).labels.map(categoryFromLabel),
    // oxlint-disable-next-line react-hooks/exhaustive-deps
    [personal, language]
  )

  const choices = useMemo(() => calendarLabels(personal), [personal])
  const categories = useMemo<CalendarCategoryConfig[]>(() => {
    if (scope === 'team') {
      if (!teamMonth) return []
      const seen = new Set<number>()
      const list: CalendarCategoryConfig[] = []
      for (const member of teamMonth.members) {
        for (const label of member.labels) {
          if (seen.has(label.id)) continue
          seen.add(label.id)
          list.push(categoryFromLabel(label))
        }
      }
      return calendarFilters(list)
    }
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

  const activeCalendars = useMemo(() => Object.fromEntries(
    categories.map(({ id }) => [id, calendarChoices[id] ?? true]),
  ), [categories, calendarChoices])
  const visibleDayLabels = useMemo(() => scope === 'personal'
    ? choices.dayLabels.filter(d => activeCalendars[String(d.labelId)]) : [], [scope, choices, activeCalendars])
  const activeMembers = useMemo(() => Object.fromEntries(
    members.map(({ id }) => [id, memberChoices[id] ?? true]),
  ), [members, memberChoices])

  setCalendarConfig(categories, members)

  const storedEvents = useMemo<CalendarEvent[]>(() => {
    if (scope === 'team') {
      if (!teamMonth) return []
      const list: CalendarEvent[] = []
      for (const member of teamMonth.members) {
        for (const [position, schedule] of member.schedules.entries()) {
          const label = labelOn(member.labels, member.dayLabels, schedule.date, 'team')
          const key = schedule.id === null ? `hidden-${schedule.date}-${schedule.startTime}-${position}` : String(schedule.id)
          list.push(makeEvent(schedule, label, String(member.userId), {}, `t-${member.userId}-${key}`))
        }
      }
      return list
    }
    if (!personal) return []
    return personal.schedules.map((schedule) => {
      const label = labelOn(choices.labels, choices.dayLabels, schedule.date)
      return makeEvent(schedule, label, String(me.id), {}, `s-${schedule.id}`, choices.normalizeLabelId)
    })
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

  const weeklyStats = useMemo(
    () => calculateWeekSpoons(filteredEvents, weekDates, dailyCapacity, tasks),
    [filteredEvents, weekDates, dailyCapacity, tasks]
  )
  const selectedDaySummary = useMemo(
    () => calculateDaySpoons(filteredEvents, selectedDate, dailyCapacity, tasks),
    [filteredEvents, selectedDate, dailyCapacity, tasks]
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
      .filter((member) => (member.userId === me.id ? showMyEvents : showTeamEvents))
      .map((member) => {
        const label = labelOn(member.labels, member.dayLabels, selectedDate, 'team')
        const category = label ? categories.find((c) => c.id === String(label.id)) : undefined
        const config = members.find((m) => m.id === String(member.userId))
        return {
          userId: member.userId,
          name: member.nickname,
          label: label ? trPreset(label.name) : null,
          swatchClass: category?.swatchClass ?? '',
          avatarText: config?.avatarText,
          badgeClass: config?.badgeClass ?? '',
        }
      })
  }, [scope, teamMonth, selectedDate, categories, members, me.id, showMyEvents, showTeamEvents])

  const walkDate = storageDateForWalk(selectedDate, timeZone)
  const hasWalk = scope === 'personal' && storedEvents.some(event => event.date === walkDate &&
    inAllLanguages('20분 리프레시 산책').includes(event.title) && event.startTime === '15:30' && event.endTime === '15:50')

  return {
    personalCategories, choices, categories, members,
    activeCalendars, visibleDayLabels, activeMembers,
    storedEvents, events, myEventCount, teamEventCount,
    filteredEvents, weeklyStats, selectedDaySummary, selectedDayEvents, selectedEvent,
    dayLabelId, teamDayLabels, walkDate, hasWalk,
  }
}
