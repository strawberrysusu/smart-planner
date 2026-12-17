import { useState } from 'react'
import type { EnergyLayer } from './ui/types/calendar'

export function useCalendarFilters() {
  const [visibleLayers, setVisibleLayers] = useState<Record<EnergyLayer, boolean>>({
    focus: true,
    collab: true,
    recovery: true,
  })
  const [calendarChoices, setActiveCalendars] = useState<Record<string, boolean>>({})
  const [memberChoices, setActiveMembers] = useState<Record<string, boolean>>({})
  const [showMyEvents, setShowMyEvents] = useState(true)
  const [showTeamEvents, setShowTeamEvents] = useState(true)

  const handleToggleCalendar = (id: string) => {
    setActiveCalendars((prev) => ({ ...prev, [id]: !(prev[id] ?? true) }))
  }
  const handleToggleMember = (id: string) => {
    setActiveMembers((prev) => ({ ...prev, [id]: !(prev[id] ?? true) }))
  }
  const handleResetMembers = () => setActiveMembers({})

  return {
    visibleLayers, setVisibleLayers,
    calendarChoices, setActiveCalendars,
    memberChoices, setActiveMembers,
    showMyEvents, setShowMyEvents,
    showTeamEvents, setShowTeamEvents,
    handleToggleCalendar, handleToggleMember, handleResetMembers,
  }
}
