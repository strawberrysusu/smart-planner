import { useEffect, useRef, useState } from 'react'
import { todayKey } from './dates'
import { ensureHolidayYear, useHolidayRevision } from './holidayStore'
import type { LocalPlanner } from './plannerStorage'
import { updatePreference, useResolvedAppearance, useSettingsPreferences } from './settingsPreferences'

export function usePlannerPreferences(initial: LocalPlanner, selectedDate: string) {
  const isDark = useResolvedAppearance() === 'dark'
  const { preferences } = useSettingsPreferences()
  const weekStartsOn = preferences.weekStartsOn
  const toggleTheme = () => {
    updatePreference('appearance', isDark ? 'light' : 'dark')
  }
  const [dailyCapacity, setDailyCapacity] = useState(initial.dailyCapacity)
  const [showHolidays, setShowHolidays] = useState(initial.showHolidays)
  useHolidayRevision()
  const holidayYear = Number(selectedDate.slice(0, 4))
  const holidayLoadedOnce = useRef(false)
  useEffect(() => {
    if (!showHolidays) return
    const force = !holidayLoadedOnce.current
    holidayLoadedOnce.current = true
    void ensureHolidayYear(holidayYear, force)
  }, [holidayYear, showHolidays])
  const [hideDDay, setHideDDay] = useState<boolean>(() => Boolean(initial.hideDDay))
  const [hideCalendarList, setHideCalendarList] = useState(() => Boolean(initial.hideCalendarList))
  const [pinnedMemo, setPinnedMemo] = useState(initial.pinnedMemo)
  const [todayIso, setTodayIso] = useState<string>(() => todayKey())
  useEffect(() => {
    const timer = window.setInterval(() => setTodayIso(todayKey()), 60_000)
    return () => window.clearInterval(timer)
  }, [])

  return {
    isDark, preferences, weekStartsOn, toggleTheme,
    dailyCapacity, setDailyCapacity,
    showHolidays, setShowHolidays,
    hideDDay, setHideDDay,
    hideCalendarList, setHideCalendarList,
    pinnedMemo, setPinnedMemo,
    todayIso,
    walkAdded: initial.walkAdded,
  }
}
