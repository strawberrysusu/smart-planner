import { useEffect, useState } from 'react'
import { api, getCurrentUserId } from '../api'
import { addDays } from '../dates'
import type { MonthData } from '../types'
import type { TimeZoneId } from '../settingsPreferences'
import { calendarLabels } from '../dayLabelChoices'
import { labelOn, makeEvent } from '../ui/data/serverEvents'
import { displayEventInZone } from '../ui/utils/calendarTimeZone'
import { displayEdge, withPersonalEdge } from '../ui/utils/weekEdge'
import { calculateDaySpoons } from '../ui/utils/calendarUtils'
import type { TaskItem } from '../ui/types/calendar'
import type { Garden } from './garden'
import type { Command } from './useGardenAccount'

async function readMonth(month: string) {
  const result = await api<MonthData>('GET', '/api/calendar?month=' + month, undefined, { background: true })
  if (!result.ok || result.data?.month !== month) throw Error()
  return result.data
}

export function useGardenSettlement(
  garden: Garden,
  send: (command: Extract<Command, { kind: 'settle' }>) => void,
  today: string,
  user: number,
  limit: number,
  zone: TimeZoneId,
  tasks: TaskItem[],
  ready: boolean,
  onlineRetryKey: number,
) {
  const [failure, setFailure] = useState('')
  const [retry, setRetry] = useState(0)
  const { next } = garden
  useEffect(() => {
    if (!ready || next >= today) return
    let active = true
    const valid = () => active && getCurrentUserId() === user
    async function load() {
      const month = next.slice(0, 7)
      let data = await readMonth(month)
      if (!valid()) return
      const edge = displayEdge(null, month, zone !== 'Asia/Seoul' && zone !== 'Asia/Tokyo')
      if (edge && edge.month <= today.slice(0, 7)) data = withPersonalEdge(data, await readMonth(edge.month), edge)
      if (!valid()) return
      const choices = calendarLabels(data)
      const events = data.schedules.map((s) => {
        const label = labelOn(choices.labels, choices.dayLabels, s.date)
        return displayEventInZone(
          makeEvent(s, label, String(user), {}, 's-' + s.id, choices.normalizeLabelId, choices.labels),
          zone,
        )
      })
      const loads: number[] = []
      for (let date = next; date < today && date.startsWith(month); date = addDays(date, 1)) {
        loads.push(calculateDaySpoons(events, date, limit, tasks).netLoad)
      }
      send({ kind: 'settle', from: next, loads })
    }
    void load().catch(() => {
      if (valid()) setFailure(next)
    })
    return () => {
      active = false
    }
  }, [next, today, user, limit, zone, tasks, ready, onlineRetryKey, retry, send])
  return failure === next
    ? () => {
        setFailure('')
        setRetry((n) => n + 1)
      }
    : undefined
}
